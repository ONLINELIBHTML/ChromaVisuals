package net.developer.chromavisuals.module.visuals;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import net.developer.chromavisuals.client.render.RenderSessionOwner;
import net.developer.chromavisuals.client.ChromaEngine;
import net.developer.chromavisuals.client.render.HandGlow;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ColorSetting;
import net.developer.chromavisuals.api.module.ModeSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;

/**
 * Шейдер рук: предмет в руке от первого лица всегда с переливающимся блеском (как у
 * зачарованных), и блеск красится в свой цвет: один, радуга, пульс или два цвета.
 * Цвет блеска меняется подменой текстуры блеска игры, поэтому он общий для всех
 * зачарованных предметов, пока функция включена. Вид Solid заливает всю текстуру блеска
 * цветом целиком, а блеск в игре складывается с цветом предмета, поэтому белый
 * даёт ровный белый силуэт.
 */
public final class HandShaderModule extends Module {

    public static HandShaderModule INSTANCE;
    private static final Identifier GLINT = Identifier.withDefaultNamespace("textures/misc/enchanted_glint_item.png");

    private final ModeSetting look = register(new ModeSetting("Look",
            "Shine: moving enchant-like shine. Solid: the item is filled with one flat color, like a silhouette (white works best)",
            new String[]{"Shine", "Solid"}, 0));
    private final ModeSetting mode = register(new ModeSetting("Color Mode",
            "Color: one color. Rainbow: colors flow. Pulse: the color breathes. Two Colors: switches smoothly between two colors",
            new String[]{"Color", "Rainbow", "Pulse", "Two Colors"}, 1));
    private final ColorSetting color = register(new ColorSetting("Color", "Glow color", 170, 90, 255, 255));
    private final ColorSetting color2 = register(new ColorSetting("Second Color", "Second color for Two Colors", 60, 200, 255, 255));
    private final NumberSetting strength = register(new NumberSetting("Strength", "How bright the shine is (100% is like a normal enchantment)", 20, 200, 10, 90, "%"));
    private final NumberSetting speed = register(new NumberSetting("Speed", "Speed of the color animation", 0.1f, 3f, 0.1f, 1f, "x"));
    private final BooleanSetting glow = register(new BooleanSetting("Glow",
            "Glowing outline in the shader color around the item in your hand", false));
    private final NumberSetting glowSize = register(new NumberSetting("Glow Size", "How wide the glow is", 2, 25, 1, 8, "%"));
    private final NumberSetting glowLayers = register(new NumberSetting("Glow Softness",
            "More layers give a softer glow (a bit more GPU work)", 1, 6, 1, 3, ""));
    private final BooleanSetting recolor = register(new BooleanSetting("Recolor Glint",
            "Paint the shine in your color. Enchanted items elsewhere get the same color while this is on", true));

    private static final Logger LOG = LoggerFactory.getLogger("ChromaVisuals/HandShader");
    // Only compact CPU luminance/alpha survive a load. The source NativeImage is closed immediately.
    private byte[] luminance, opacity;
    private int width, height;
    private final int[] tint = new int[256];
    private final float[] glowParams = new float[2];
    private DynamicTexture texture;
    private final RenderSessionOwner session = new RenderSessionOwner();
    private long lastUpdate, nextRetry, lastWarning, colorNanos;
    private int lastColor, lastStrength = -1;
    private boolean lastSolid;
    private double animatedSeconds;

    public HandShaderModule() {
        super("Hand Shader", "Shining colored glow on the item in your hand", Category.VISUALS, false);
        INSTANCE = this;
        ResourceLoader.get(PackType.CLIENT_RESOURCES).registerReloadListener(
                Identifier.fromNamespaceAndPath("chromavisuals", "hand_shader_glint"),
                (ResourceManagerReloadListener) manager -> {
                    restore();
                    nextRetry=0;
                    HandGlow.clearCache();
                });
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register(
                (handler, client) -> client.execute(() -> releaseDisconnected(handler)));
        // ModuleManager stops ticking at the title screen. Iris may finish a
        // hand render after the disconnect event; always retire its owned texture
        // on an ordinary client tick, even when module ticks are no longer running.
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(
                this::cleanupTick);
    }

    public static boolean active() {
        HandShaderModule m = INSTANCE;
        return m != null && m.isEnabled();
    }

    /** Свечение вокруг предмета: размер (доля), число слоёв; null, если выключено. */
    public static float[] glow() {
        HandShaderModule m = INSTANCE;
        if (m == null || !m.isEnabled() || !m.glow.get()
                || net.developer.chromavisuals.module.effects.OptimizationModule.skipHeavyPasses()) {
            return null;
        }
        m.glowParams[0]=m.glowSize.get()/100f;
        m.glowParams[1]=Math.round(m.glowLayers.get());
        return m.glowParams;
    }

    /** Текущий цвет свечения (тот же, что у шейдера, с анимацией). */
    public static int glowColor() {
        HandShaderModule m = INSTANCE;
        return m == null ? 0xFFFFFFFF : UiTheme.withAlpha(m.currentColor(), Math.min(1f, m.strength.get()/100f));
    }

    /** Solid uses a uniform colored glint, without submitting the base item twice. */
    public static boolean solid() {
        HandShaderModule m = INSTANCE;
        return m != null && m.isEnabled() && m.recolor.get() && m.look.index() == 1;
    }

    @Override
    protected void onDisable() {
        restore();
        nextRetry=0;
        colorNanos=0;
    }

    @Override
    public void onTick() {
        observeSession(Minecraft.getInstance());
        // Turning Recolor Glint off must restore the texture even when the hand is hidden.
        if (!recolor.get() && (texture!=null || luminance!=null)) restore();
    }

    @Override
    public void onClientStopping() {
        RenderSystem.assertOnRenderThread();
        session.clear();
        restore();
    }

    private void cleanupTick(Minecraft client) {
        if (session.active() || texture!=null || luminance!=null) observeSession(client);
    }

    private boolean observeSession(Minecraft client) {
        RenderSystem.assertOnRenderThread();
        boolean retire=session.observeConnected(client.getConnection(), client.player==null ? null : client.level);
        // A disconnected handler cannot become active again via a late render.
        // Also dispose any orphaned texture when no client-world owner remains.
        if (retire || (!session.active() && (texture!=null || luminance!=null))) {
            restore();
            nextRetry=0;
        }
        return session.active();
    }

    private void releaseDisconnected(Object handler) {
        RenderSystem.assertOnRenderThread();
        if (session.disconnect(handler)) {
            restore();
            nextRetry=0;
        }
    }

    private void restore() {
        DynamicTexture owned=texture;
        if (owned!=null) RenderSystem.assertOnRenderThread();
        texture=null;
        luminance=opacity=null;
        width=height=0;
        lastUpdate=0;
        lastStrength=-1;
        if (owned!=null) {
            try {
                var manager=Minecraft.getInstance().getTextureManager();
                // A resource reload or another renderer may have already replaced (and closed) ours.
                if (manager.getTexture(GLINT)==owned) manager.release(GLINT);
            } catch (RuntimeException e) {
                LOG.warn("Could not release Hand Shader's glint texture",e);
            }
        }
    }

    private int currentColor() {
        long now=System.nanoTime();
        if (colorNanos!=0) animatedSeconds+=Math.max(0.0,Math.min(0.15,(now-colorNanos)/1e9))*speed.get();
        colorNanos=now;
        double t=animatedSeconds;
        return switch (mode.index()) {
            case 1 -> 0xFF000000 | (java.awt.Color.HSBtoRGB((float)((t*0.25)%1.0),0.85f,1f)&0xFFFFFF);
            case 2 -> UiTheme.lerpColor(0xFF101010,color.argb(),0.55f+0.45f*(float)Math.sin(t*3)) | 0xFF000000;
            case 3 -> UiTheme.lerpColor(color.argb(),color2.argb(),0.5f+0.5f*(float)Math.sin(t*2)) | 0xFF000000;
            default -> color.argb() | 0xFF000000;
        };
    }

    private void readSource(Minecraft mc) throws IOException {
        var resource=mc.getResourceManager().getResource(GLINT);
        if (resource.isEmpty()) throw new IOException("Missing glint image: "+GLINT);
        try (InputStream input=resource.get().open(); NativeImage source=NativeImage.read(input)) {
            int sw=source.getWidth(),sh=source.getHeight();
            if (sw<=0 || sh<=0) throw new IOException("Empty glint image");
            // Very large resource-pack glints are expensive to repaint. Preserve UV aspect ratio.
            int max=ChromaEngine.lowMemory()?256:512;
            double ratio=Math.min(1.0,max/(double)Math.max(sw,sh));
            width=Math.max(1,(int)Math.round(sw*ratio));
            height=Math.max(1,(int)Math.round(sh*ratio));
            byte[] luma=new byte[width*height],alpha=new byte[luma.length];
            for (int y=0;y<height;y++) for (int x=0;x<width;x++) {
                int sx=Math.min(sw-1,(int)((x+0.5)*sw/width));
                int sy=Math.min(sh-1,(int)((y+0.5)*sh/height));
                int src=source.getPixel(sx,sy),i=y*width+x;
                luma[i]=(byte)Math.max((src>>16)&255,Math.max((src>>8)&255,src&255));
                alpha[i]=(byte)(src>>>24);
            }
            luminance=luma;
            opacity=alpha;
        }
    }

    private void paint(NativeImage target,int c,int strength,boolean solid) {
        float k=strength/100f;
        int r=(c>>16)&255,g=(c>>8)&255,b=c&255;
        if (solid) {
            // Strength is applied to the desired additive color before the square-root compensation.
            r=(int)Math.round(Math.sqrt(Math.min(1.0,r/255.0*k))*255);
            g=(int)Math.round(Math.sqrt(Math.min(1.0,g/255.0*k))*255);
            b=(int)Math.round(Math.sqrt(Math.min(1.0,b/255.0*k))*255);
            int flat=0xFF000000|(r<<16)|(g<<8)|b;
            for (int y=0;y<height;y++) for (int x=0;x<width;x++) target.setPixel(x,y,flat);
            return;
        }
        // Rebuild a 256-entry color table, not a per-pixel color calculation on every animation update.
        for (int i=0;i<256;i++) {
            float l=Math.min(1f,i/255f*k);
            tint[i]=(Math.round(r*l)<<16)|(Math.round(g*l)<<8)|Math.round(b*l);
        }
        for (int y=0,i=0;y<height;y++) for (int x=0;x<width;x++,i++) {
            target.setPixel(x,y,((opacity[i]&255)<<24)|tint[luminance[i]&255]);
        }
    }

    private void repaint(Minecraft mc,int c,int strength,boolean solid) throws IOException {
        if (luminance==null) readSource(mc);
        if (texture!=null) {
            NativeImage target=texture.getPixels();
            if (target==null || target.getWidth()!=width || target.getHeight()!=height) throw new IOException("Glint texture closed");
            paint(target,c,strength,solid);
            texture.upload();
            return;
        }

        NativeImage pixels=new NativeImage(width,height,true);
        DynamicTexture created=null;
        try {
            paint(pixels,c,strength,solid);
            created=new DynamicTexture(() -> "chromavisuals hand shader glint",pixels);
            pixels=null; // ownership transferred to the dynamic texture
            var manager=mc.getTextureManager();
            manager.register(GLINT,created);
            texture=created;
            created.upload();
        } finally {
            if (pixels!=null) pixels.close();
            if (created!=null && texture!=created) created.close();
        }
    }

    /** Render thread: repaint only on changes, with a lower upload rate when visual pressure rises. */
    public static void updateGlint() {
        HandShaderModule m=INSTANCE;
        if (m==null) return;
        Minecraft mc=Minecraft.getInstance();
        if (!m.observeSession(mc) || !m.isEnabled() || !m.recolor.get()) {
            if (m.texture!=null || m.luminance!=null) m.restore();
            return;
        }
        long now=System.nanoTime();
        if (m.nextRetry!=0 && now-m.nextRetry<0) return;
        int tier=NeonStudioModule.detailLevel();
        long interval=tier<=0?100_000_000L:tier==1?75_000_000L:50_000_000L;
        if (m.texture!=null && now-m.lastUpdate<interval) return;
        int c=m.currentColor(),strength=Math.round(m.strength.get());
        boolean solid=m.look.index()==1;
        try {
            if (m.texture!=null && mc.getTextureManager().getTexture(GLINT)!=m.texture) {
                m.restore();
                m.nextRetry=now+1_000_000_000L;
                return;
            }
            if (m.texture!=null && c==m.lastColor && strength==m.lastStrength && solid==m.lastSolid) return;
            m.repaint(mc,c,strength,solid);
            m.lastColor=c;m.lastStrength=strength;m.lastSolid=solid;m.lastUpdate=now;
        } catch (Exception e) {
            m.restore();
            m.nextRetry=now+1_000_000_000L;
            if (m.lastWarning==0 || now-m.lastWarning>10_000_000_000L) {
                m.lastWarning=now;
                LOG.warn("Hand Shader glint temporarily unavailable; will retry",e);
            }
        }
    }
}
