package net.developer.chromavisuals.module.effects;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.developer.chromavisuals.client.render.LightMesh;
import net.developer.chromavisuals.module.visuals.NeonStudioModule;
import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ColorSetting;
import net.developer.chromavisuals.api.module.ModeSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.client.render.WorldDraw;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

/**
 * Светящаяся аура у ног: кольца, импульсы, рунный круг, мягкое свечение или языки пламени.
 * Рисуется геометрией (не частицами), поэтому её хорошо видно, если посмотреть вниз
 * от первого лица, и она почти ничего не стоит по производительности.
 */
public final class GroundAuraModule extends Module {

    private static final String[] STYLES = {"Ring", "Double Ring", "Pulse", "Rune Circle", "Soft Glow", "Flames", "Astrolabe"};

    private final ModeSetting style = register(new ModeSetting("Style",
            "Ring, Double Ring (two spinning rings), Pulse (waves going out), Rune Circle (ring with a star), "
                    + "Soft Glow (glowing spot), Flames (light rising around you)", STYLES, 0));
    private final ModeSetting colorMode = register(new ModeSetting("Color Mode", "One color, two-color gradient or rainbow",
            new String[]{"Color", "Gradient", "Rainbow", "Studio"}, 0));
    private final ColorSetting color = register(new ColorSetting("Color", "Main color", 170, 90, 255, 255));
    private final ColorSetting color2 = register(new ColorSetting("Second Color", "Second color for Gradient", 60, 200, 255, 255));
    private final NumberSetting radius = register(new NumberSetting("Radius", "Size of the aura", 0.4f, 2.5f, 0.05f, 0.9f, " b"));
    private final NumberSetting speed = register(new NumberSetting("Speed", "Animation speed", 0.1f, 3f, 0.1f, 1f, "x"));
    private final NumberSetting brightness = register(new NumberSetting("Brightness", "How bright the glow is", 10, 100, 5, 70, "%"));
    private final BooleanSetting firstPerson = register(new BooleanSetting("In First Person",
            "Show it in first person (look down to see it)", true));
    private final BooleanSetting thirdPerson = register(new BooleanSetting("In Third Person", "Show it in third person view", true));
    private final BooleanSetting hideSneak = register(new BooleanSetting("Hide While Sneaking", "Hide the aura while you sneak", false));

    public GroundAuraModule() {
        super("Ground Aura", "Glowing aura at your feet, visible in first person", Category.EFFECTS, false);
        WorldDraw.add(this::render);
    }

    private int colorAt(float t) {
        int a = Math.round(255 * this.brightness.get() / 100f);
        return switch (this.colorMode.index()) {
            case 1 -> WorldDraw.withAlpha(net.developer.chromavisuals.client.gui.components.UiTheme.lerpColor(
                    this.color.argb(), this.color2.argb(), 0.5f + 0.5f * (float) Math.sin(t * Math.PI * 2)), a);
            case 3 -> WorldDraw.withAlpha(NeonStudioModule.spectrum(0.5f + 0.5f * (float)Math.sin(t * Math.PI * 2)), a);
            case 2 -> WorldDraw.chroma(2f * this.speed.get(), t, a);
            default -> WorldDraw.withAlpha(this.color.argb(), a);
        };
    }

    private void render(WorldDraw.Frame f) {
        if (!this.isEnabled() || Minecraft.getInstance().options.hideGui) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || p.isSpectator() || p.isInvisible() || this.hideSneak.get() && p.isShiftKeyDown()) {
            return;
        }
        boolean fp = mc.options.getCameraType().isFirstPerson();
        if (fp ? !this.firstPerson.get() : !this.thirdPerson.get()) {
            return;
        }
        float x = (float) (net.minecraft.util.Mth.lerp(f.partial, p.xo, p.getX()) - f.cam.x);
        float y = (float) (net.minecraft.util.Mth.lerp(f.partial, p.yo, p.getY()) - f.cam.y) + 0.03f;
        float z = (float) (net.minecraft.util.Mth.lerp(f.partial, p.zo, p.getZ()) - f.cam.z);
        float time = (System.currentTimeMillis() % 1_000_000L) / 1000f * this.speed.get();
        float r = this.radius.get();
        VertexConsumer vc = f.glow();
        PoseStack.Pose pose = f.pose;
        switch (this.style.index()) {
            case 1 -> {
                this.dashes(vc, pose, x, y, z, r, 0.07f, time * 1.2f, 6);
                this.dashes(vc, pose, x, y + 0.01f, z, r * 0.75f, 0.05f, -time * 1.6f, 4);
            }
            case 2 -> {
                for (int i = 0; i < 3; i++) {
                    float t = ((time * 0.6f) + i / 3f) % 1f;
                    this.ring(vc, pose, x, y + i * 0.003f, z, r * t, 0.06f, 1f - t, time);
                }
            }
            case 3 -> {
                this.ring(vc, pose, x, y, z, r, 0.05f, 1f, time);
                this.ring(vc, pose, x, y, z, r * 0.88f, 0.025f, 0.8f, time);
                this.star(vc, pose, x, y + 0.005f, z, r * 0.86f, time * 0.5f);
            }
            case 4 -> this.disc(vc, pose, x, y, z, r, time);
            case 5 -> {
                this.ring(vc, pose, x, y, z, r, 0.04f, 0.8f, time);
                this.flames(vc, pose, x, y, z, r, time);
            }
            case 6 -> {
                int from = colorAt(0), to = colorAt(0.25f);
                LightMesh.arc(f,x,y,z,r,0.045f,time,6.283185f,0,1,from,to);
                for (int k = 0; k < 4; k++) {
                    float a = k*1.570796f - time;
                    LightMesh.arc(f,x,y+0.01f,z,r*0.8f,0.075f,a,1.22f,0,0.9f,to,from);
                    LightMesh.crystal(f,x+r*(float)Math.cos(a),y+0.08f,z+r*(float)Math.sin(a),0.046f,to);
                }
            }
            default -> this.ring(vc, pose, x, y, z, r, 0.07f, 1f, time);
        }
    }

    private void vertex(VertexConsumer vc, PoseStack.Pose pose, float x, float y, float z, int argb) {
        vc.addVertex(pose, x, y, z).setColor(argb);
    }

    /** Кольцо с мягкими краями: яркая середина, прозрачные края. */
    private void ring(VertexConsumer vc, PoseStack.Pose pose, float x, float y, float z, float r, float w, float alpha, float time) {
        if (r <= 0.01f || alpha <= 0.01f) {
            return;
        }
        // A pulse can start at a radius smaller than its fixed band width.
        w = Math.min(w, r * 0.8f);
        int seg = LightMesh.segments();
        for (int i = 0; i < seg; i++) {
            float a0 = (float) (i * Math.PI * 2 / seg);
            float a1 = (float) ((i + 1) * Math.PI * 2 / seg);
            int c0 = scaleAlpha(this.colorAt(i / (float) seg + time * 0.1f), alpha);
            int c1 = scaleAlpha(this.colorAt((i + 1) / (float) seg + time * 0.1f), alpha);
            int e0 = c0 & 0x00FFFFFF;
            int e1 = c1 & 0x00FFFFFF;
            // внутренняя половина
            this.band(vc, pose, x, y, z, r - w, r, a0, a1, e0, e1, c0, c1);
            // внешняя половина
            this.band(vc, pose, x, y, z, r, r + w, a0, a1, c0, c1, e0, e1);
        }
    }

    private void band(VertexConsumer vc, PoseStack.Pose pose, float x, float y, float z, float ri, float ro, float a0, float a1,
                      int in0, int in1, int out0, int out1) {
        float c0 = (float) Math.cos(a0);
        float s0 = (float) Math.sin(a0);
        float c1 = (float) Math.cos(a1);
        float s1 = (float) Math.sin(a1);
        this.vertex(vc, pose, x + c0 * ri, y, z + s0 * ri, in0);
        this.vertex(vc, pose, x + c0 * ro, y, z + s0 * ro, out0);
        this.vertex(vc, pose, x + c1 * ro, y, z + s1 * ro, out1);
        this.vertex(vc, pose, x + c1 * ri, y, z + s1 * ri, in1);
    }

    /** Кольцо из нескольких вращающихся дуг. */
    private void dashes(VertexConsumer vc, PoseStack.Pose pose, float x, float y, float z, float r, float w, float rot, int count) {
        int seg = LightMesh.segments() / 6;
        for (int d = 0; d < count; d++) {
            float start = rot + (float) (d * Math.PI * 2 / count);
            float len = (float) (Math.PI * 2 / count) * 0.6f;
            for (int i = 0; i < seg; i++) {
                float a0 = start + len * i / seg;
                float a1 = start + len * (i + 1) / seg;
                float fade = (float) Math.sin(Math.PI * (i + 0.5f) / seg);
                int c = scaleAlpha(this.colorAt(d / (float) count), fade);
                this.band(vc, pose, x, y, z, r - w, r, a0, a1, c & 0xFFFFFF, c & 0xFFFFFF, c, c);
                this.band(vc, pose, x, y, z, r, r + w, a0, a1, c, c, c & 0xFFFFFF, c & 0xFFFFFF);
            }
        }
    }

    /** Шестиконечная звезда из двух треугольников внутри круга. */
    private void star(VertexConsumer vc, PoseStack.Pose pose, float x, float y, float z, float r, float rot) {
        for (int tri = 0; tri < 2; tri++) {
            for (int i = 0; i < 3; i++) {
                float a0 = rot + (float) (tri * Math.PI / 3 + i * Math.PI * 2 / 3);
                float a1 = rot + (float) (tri * Math.PI / 3 + (i + 1) * Math.PI * 2 / 3);
                float x0 = x + (float) Math.cos(a0) * r;
                float z0 = z + (float) Math.sin(a0) * r;
                float x1 = x + (float) Math.cos(a1) * r;
                float z1 = z + (float) Math.sin(a1) * r;
                float dx = x1 - x0;
                float dz = z1 - z0;
                float len = (float) Math.sqrt(dx * dx + dz * dz);
                float nx = -dz / len * 0.02f;
                float nz = dx / len * 0.02f;
                int c = this.colorAt((tri * 3 + i) / 6f);
                this.vertex(vc, pose, x0 - nx, y, z0 - nz, c);
                this.vertex(vc, pose, x0 + nx, y, z0 + nz, c);
                this.vertex(vc, pose, x1 + nx, y, z1 + nz, c);
                this.vertex(vc, pose, x1 - nx, y, z1 - nz, c);
            }
        }
    }

    /** Мягкое пятно света, слегка "дышит". */
    private void disc(VertexConsumer vc, PoseStack.Pose pose, float x, float y, float z, float r, float time) {
        float breathe = 0.8f + 0.2f * (float) Math.sin(time * 2.5f);
        int seg = LightMesh.segments();
        for (int i = 0; i < seg; i++) {
            float a0 = (float) (i * Math.PI * 2 / seg);
            float a1 = (float) ((i + 1) * Math.PI * 2 / seg);
            int c = scaleAlpha(this.colorAt(i / (float) seg), 0.7f * breathe);
            this.band(vc, pose, x, y, z, 0f, r * breathe, a0, a1, c, c, c & 0xFFFFFF, c & 0xFFFFFF);
        }
    }

    /** Языки света, поднимающиеся вокруг. */
    private void flames(VertexConsumer vc, PoseStack.Pose pose, float x, float y, float z, float r, float time) {
        int count = LightMesh.segments() / 3;
        for (int i = 0; i < count; i++) {
            float a = (float) (i * Math.PI * 2 / count) + time * 0.3f;
            float phase = (time * 1.3f + i * 0.37f) % 1f;
            float h = 0.25f + 0.35f * (float) Math.sin(phase * Math.PI);
            float cx = x + (float) Math.cos(a) * r;
            float cz = z + (float) Math.sin(a) * r;
            float tx = -(float) Math.sin(a) * 0.05f;
            float tz = (float) Math.cos(a) * 0.05f;
            int c = this.colorAt(i / (float) count);
            int top = c & 0x00FFFFFF;
            this.vertex(vc, pose, cx - tx, y, cz - tz, c);
            this.vertex(vc, pose, cx + tx, y, cz + tz, c);
            this.vertex(vc, pose, cx, y + h, cz, top);
            this.vertex(vc, pose, cx, y + h, cz, top);
        }
    }

    private static int scaleAlpha(int argb, float k) {
        int a = Math.round(((argb >>> 24) & 0xFF) * Math.max(0f, Math.min(1f, k)));
        return (a << 24) | (argb & 0xFFFFFF);
    }
}
