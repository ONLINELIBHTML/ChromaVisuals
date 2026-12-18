package net.developer.chromavisuals.module.visuals;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ColorSetting;
import net.developer.chromavisuals.api.module.ModeSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.developer.chromavisuals.client.render.WorldDraw;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * China Hat: конусная шляпа над головой. Только геометрия, без текстур, поэтому почти не
 * тратит память. Шляпа наклоняется вместе с головой. Стили анимируются по времени.
 */
public final class ChinaHatModule extends Module {

    private static final String[] STYLES = {"Color", "Gradient", "Rainbow", "Hacker", "Galaxy", "Neon", "Glass"};

    private final ModeSetting style = register(new ModeSetting("Style",
            "Color: one color. Gradient: two colors from top to edge. Rainbow: flowing colors. Hacker: green falling code. "
                    + "Galaxy: twinkling space. Neon: dark hat with glowing lines. Glass: light see-through hat", STYLES, 2));
    private final ColorSetting color = register(new ColorSetting("Color", "Main color", 255, 70, 140, 255));
    private final ColorSetting color2 = register(new ColorSetting("Second Color", "Edge color for Gradient and lines for Neon", 80, 200, 255, 255));
    private final NumberSetting radius = register(new NumberSetting("Size", "How wide the hat is", 0.4f, 1.2f, 0.05f, 0.7f, " b"));
    private final NumberSetting height = register(new NumberSetting("Height", "How tall the hat is", 0.1f, 0.7f, 0.02f, 0.3f, " b"));
    private final NumberSetting opacity = register(new NumberSetting("Opacity", "How solid the hat is", 10, 100, 5, 60, "%"));
    private final NumberSetting speed = register(new NumberSetting("Speed", "Speed of the animation", 0.1f, 3f, 0.1f, 1f, "x"));
    private final BooleanSetting outline = register(new BooleanSetting("Glowing Edge", "Glowing line around the edge of the hat", true));
    private final BooleanSetting spin = register(new BooleanSetting("Spin", "The pattern slowly turns around", true));
    private final BooleanSetting firstPerson = register(new BooleanSetting("In First Person", "Also draw it in first person (only seen when looking up)", false));

    private static final int SEG = 32;
    private static final int ROWS = 6;

    public ChinaHatModule() {
        super("China Hat", "Cone hat over your head: rainbow, hacker and more", Category.VISUALS, false);
        WorldDraw.add(this::render);
    }

    /** Цвет точки шляпы: u - вокруг (0..1), v - от верхушки к краю (0..1). */
    private int colorAt(float u, float v, float t) {
        int a = Math.round(255 * this.opacity.get() / 100f);
        return switch (this.style.index()) {
            case 1 -> WorldDraw.withAlpha(UiTheme.lerpColor(this.color.argb(), this.color2.argb(), v), a);
            case 2 -> WorldDraw.withAlpha(java.awt.Color.HSBtoRGB((u + t * 0.15f) % 1f, 0.8f, 1f), a);
            case 3 -> {
                // столбики "кода" падают от верхушки к краю
                int col = (int) (u * SEG);
                float drop = (t * 1.5f + hash(col) * 7f) % 1f;
                float d = Math.abs(v - drop);
                float glow = Math.max(0f, 1f - d * 4f);
                float flicker = hash(col * 31 + (int) (t * 8f)) > 0.85f ? 0.4f : 0f;
                float k = Math.min(1f, 0.12f + glow + flicker);
                int g = Math.round(60 + 195 * k);
                yield WorldDraw.withAlpha((Math.round(20 * k) << 16) | (g << 8) | Math.round(40 * k), Math.round(a * (0.45f + 0.55f * k)));
            }
            case 4 -> {
                float tw = hash((int) (u * 40) * 13 + (int) (v * 8) * 7 + (int) (t * 3f));
                int base = UiTheme.lerpColor(0xFF1A0838, 0xFF3A1A78, v);
                yield WorldDraw.withAlpha(tw > 0.93f ? 0xFFFFFFFF : base, tw > 0.93f ? 255 : a);
            }
            case 5 -> WorldDraw.withAlpha(0xFF050508, Math.max(a, 200));
            case 6 -> WorldDraw.withAlpha(UiTheme.lerpColor(0xFFFFFFFF, this.color.argb(), 0.25f), Math.round(a * 0.5f));
            default -> WorldDraw.withAlpha(this.color.argb(), a);
        };
    }

    private int edgeColor(float u, float t) {
        return switch (this.style.index()) {
            case 2 -> WorldDraw.withAlpha(java.awt.Color.HSBtoRGB((u + t * 0.15f) % 1f, 0.8f, 1f), 255);
            case 3 -> 0xFF40FF70;
            case 4 -> 0xFFB080FF;
            case 5 -> WorldDraw.withAlpha(this.color2.argb(), 255);
            case 6 -> 0xFFFFFFFF;
            case 1 -> WorldDraw.withAlpha(this.color2.argb(), 255);
            default -> WorldDraw.withAlpha(UiTheme.lerpColor(this.color.argb(), 0xFFFFFFFF, 0.3f), 255);
        };
    }

    private static float hash(int n) {
        n = (n << 13) ^ n;
        return ((n * (n * n * 15731 + 789221) + 1376312589) & 0x7fffffff) / 2147483647f;
    }

    private void render(WorldDraw.Frame f) {
        if (!this.isEnabled()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || p.isInvisible() || p.isSpectator()) {
            return;
        }
        if (mc.options.getCameraType().isFirstPerson() && !this.firstPerson.get()) {
            return;
        }
        float partial = f.partial;
        double ex = Mth.lerp(partial, p.xo, p.getX()) - f.cam.x;
        double ey = Mth.lerp(partial, p.yo, p.getY()) - f.cam.y + p.getEyeHeight();
        double ez = Mth.lerp(partial, p.zo, p.getZ()) - f.cam.z;
        float yaw = Mth.rotLerp(partial, p.yHeadRotO, p.yHeadRot);
        float pitch = Mth.lerp(partial, p.xRotO, p.getXRot());

        Matrix4f m = new Matrix4f(f.pose.pose())
                .translate((float) ex, (float) ey, (float) ez)
                .rotateY((float) Math.toRadians(-yaw))
                .rotateX((float) Math.toRadians(pitch))
                .translate(0f, 0.3f, 0f);

        float t = (System.currentTimeMillis() % 1_000_000L) / 1000f * this.speed.get();
        float rot = this.spin.get() ? t * 0.4f : 0f;
        float r = this.radius.get();
        float h = this.height.get();
        VertexConsumer quads = f.quads();
        for (int i = 0; i < SEG; i++) {
            float u0 = i / (float) SEG;
            float u1 = (i + 1) / (float) SEG;
            float a0 = rot + u0 * (float) Math.PI * 2;
            float a1 = rot + u1 * (float) Math.PI * 2;
            for (int k = 0; k < ROWS; k++) {
                float v0 = k / (float) ROWS;
                float v1 = (k + 1) / (float) ROWS;
                int c00 = this.colorAt(u0, v0, t);
                int c01 = this.colorAt(u0, v1, t);
                int c11 = this.colorAt(u1, v1, t);
                int c10 = this.colorAt(u1, v0, t);
                this.vert(quads, m, a0, v0, r, h, c00);
                this.vert(quads, m, a0, v1, r, h, c01);
                this.vert(quads, m, a1, v1, r, h, c11);
                this.vert(quads, m, a1, v0, r, h, c10);
            }
        }

        boolean neon = this.style.index() == 5;
        if (this.outline.get() || neon) {
            VertexConsumer glow = f.glow();
            for (int i = 0; i < SEG; i++) {
                float u0 = i / (float) SEG;
                float a0 = rot + u0 * (float) Math.PI * 2;
                float a1 = rot + (i + 1) / (float) SEG * (float) Math.PI * 2;
                int c = this.edgeColor(u0, t);
                // светящийся край: тонкая лента чуть ниже края
                this.vert(glow, m, a0, 1f, r, h, c);
                this.vert(glow, m, a1, 1f, r, h, c);
                this.vertDown(glow, m, a1, r, h, c & 0x00FFFFFF);
                this.vertDown(glow, m, a0, r, h, c & 0x00FFFFFF);
            }
            if (neon) {
                // линии от верхушки к краю
                for (int i = 0; i < 8; i++) {
                    float a = rot + i / 8f * (float) Math.PI * 2;
                    int c = this.edgeColor(i / 8f, t);
                    float w = 0.04f;
                    this.vert(glow, m, a - w, 0f, r, h, c);
                    this.vert(glow, m, a - w, 1f, r, h, c & 0x00FFFFFF);
                    this.vert(glow, m, a + w, 1f, r, h, c & 0x00FFFFFF);
                    this.vert(glow, m, a + w, 0f, r, h, c);
                }
            }
        }
    }

    /** Точка на поверхности конуса: v = 0 верхушка, v = 1 край. */
    private void vert(VertexConsumer vc, Matrix4f m, float angle, float v, float r, float h, int argb) {
        float rr = r * v;
        vc.addVertex(m, (float) Math.cos(angle) * rr, h * (1f - v), (float) Math.sin(angle) * rr).setColor(argb);
    }

    private void vertDown(VertexConsumer vc, Matrix4f m, float angle, float r, float h, int argb) {
        float rr = r * 1.02f;
        vc.addVertex(m, (float) Math.cos(angle) * rr, -0.04f, (float) Math.sin(angle) * rr).setColor(argb);
    }
}
