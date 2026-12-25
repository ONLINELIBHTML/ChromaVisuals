package net.developer.chromavisuals.module.visuals;

import com.mojang.blaze3d.platform.NativeImage;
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

    private NativeImage original;
    private DynamicTexture texture;
    private long lastUpdate;
    private int lastColor;

    public HandShaderModule() {
        super("Hand Shader", "Shining colored glow on the item in your hand", Category.VISUALS, false);
        INSTANCE = this;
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
        return new float[]{m.glowSize.get() / 100f, Math.round(m.glowLayers.get())};
    }

    /** Текущий цвет свечения (тот же, что у шейдера, с анимацией). */
    public static int glowColor() {
        HandShaderModule m = INSTANCE;
        return m == null ? 0xFFFFFFFF : m.currentColor();
    }

    /** Вид Solid: предмет рисуется ещё раз, чтобы блеск сложился дважды и дошёл до сплошного цвета. */
    public static boolean solid() {
        HandShaderModule m = INSTANCE;
        return m != null && m.isEnabled() && m.recolor.get() && m.look.index() == 1;
    }

    @Override
    protected void onDisable() {
        this.restore();
    }

    private void restore() {
        if (this.texture != null) {
            // наша текстура убирается, игра снова загрузит свою
            Minecraft.getInstance().getTextureManager().release(GLINT);
            this.texture = null;
            this.lastColor = 0;
        }
    }

    private int currentColor() {
        float t = (System.currentTimeMillis() % 1_000_000L) / 1000f * this.speed.get();
        return switch (this.mode.index()) {
            case 1 -> 0xFF000000 | (java.awt.Color.HSBtoRGB((t * 0.25f) % 1f, 0.85f, 1f) & 0xFFFFFF);
            case 2 -> UiTheme.lerpColor(0xFF101010, this.color.argb(), 0.55f + 0.45f * (float) Math.sin(t * 3f)) | 0xFF000000;
            case 3 -> UiTheme.lerpColor(this.color.argb(), this.color2.argb(), 0.5f + 0.5f * (float) Math.sin(t * 2f)) | 0xFF000000;
            default -> this.color.argb() | 0xFF000000;
        };
    }

    /** Перекрашивает текстуру блеска (не чаще 20 раз в секунду). Вызывается при отрисовке руки. */
    public static void updateGlint() {
        HandShaderModule m = INSTANCE;
        if (m == null) {
            return;
        }
        if (!m.recolor.get()) {
            m.restore();
            return;
        }
        long now = System.currentTimeMillis();
        int c = m.currentColor();
        boolean solid = m.look.index() == 1;
        int key = c ^ Math.round(m.strength.get()) ^ (solid ? 0x5A5A5A5A : 0);
        if (m.texture != null && (now - m.lastUpdate < 50 || key == m.lastColor)) {
            return;
        }
        m.lastUpdate = now;
        m.lastColor = key;
        try {
            if (m.original == null) {
                var res = Minecraft.getInstance().getResourceManager().getResource(GLINT);
                if (res.isEmpty()) {
                    return;
                }
                try (InputStream in = res.get().open()) {
                    m.original = NativeImage.read(in);
                }
            }
            if (m.texture == null) {
                NativeImage copy = new NativeImage(m.original.getWidth(), m.original.getHeight(), true);
                copy.copyFrom(m.original);
                m.texture = new DynamicTexture(() -> "chromavisuals hand shader glint", copy);
                Minecraft.getInstance().getTextureManager().register(GLINT, m.texture);
            }
            NativeImage img = m.texture.getPixels();
            if (img == null) {
                return;
            }
            float k = m.strength.get() / 100f;
            int r = (c >> 16) & 0xFF;
            int g = (c >> 8) & 0xFF;
            int b = c & 0xFF;
            if (solid) {
                // блеск складывается как цвет в квадрате: корень даёт на экране выбранный цвет
                r = (int) Math.round(Math.sqrt(r / 255.0) * 255);
                g = (int) Math.round(Math.sqrt(g / 255.0) * 255);
                b = (int) Math.round(Math.sqrt(b / 255.0) * 255);
            }
            for (int y = 0; y < img.getHeight(); y++) {
                for (int x = 0; x < img.getWidth(); x++) {
                    int src = m.original.getPixel(x, y);
                    int lum = Math.max((src >> 16) & 0xFF, Math.max((src >> 8) & 0xFF, src & 0xFF));
                    float l = solid ? 1f : Math.min(1f, lum / 255f * k);
                    int a = solid ? 0xFF000000 : (src & 0xFF000000);
                    img.setPixel(x, y, a | (Math.round(r * l) << 16) | (Math.round(g * l) << 8) | Math.round(b * l));
                }
            }
            m.texture.upload();
        } catch (Exception e) {
            m.recolor.set(false);
        }
    }
}
