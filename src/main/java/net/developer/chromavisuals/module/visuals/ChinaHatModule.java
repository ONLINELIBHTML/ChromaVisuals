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

    // Geometry closes on exactly the same cached point; no separate 2π vertex or color.
    private static final int SEG = HatPattern.SEGMENTS;
    private static final int ROWS = HatPattern.RINGS;
    private static final float[] X = new float[SEG], Z = new float[SEG];
    private static final float NARROW_COS = (float) Math.cos(0.04), NARROW_SIN = (float) Math.sin(0.04);
    static {
        for (int i = 0; i < SEG; i++) {
            double angle = 2.0 * Math.PI * i / SEG;
            X[i] = (float) Math.cos(angle);
            Z[i] = (float) Math.sin(angle);
        }
    }
    private final int[] surface = new int[SEG * (ROWS + 1)];
    private final int[] rim = new int[SEG];

    public ChinaHatModule() {
        super("China Hat", "Cone hat over your head: rainbow, hacker and more", Category.VISUALS, false);
        WorldDraw.add(this::render);
    }

    /** Only the two patterned surfaces and the angular Rainbow need intermediate samples. */
    private int colorAt(int style, int col, int row, float v, double t, int a) {
        float u = col / (float) SEG;
        return switch (style) {
            case 1 -> WorldDraw.withAlpha(UiTheme.lerpColor(this.color.argb(), this.color2.argb(), v), a);
            case 2 -> WorldDraw.withAlpha(rainbowColor(u, t), a);
            case 3 -> {
                int kcol = row == 0 ? 0 : col;
                double drop = (t * 1.5 + HatPattern.hash(kcol) * 7.0) % 1.0;
                float glow = Math.max(0f, 1f - (float)Math.abs(v - drop) * 4f);
                float flicker = HatPattern.hash(kcol * 31 + (int)(t * 8.0)) > 0.85f ? 0.4f : 0f;
                float k = Math.min(1f, 0.12f + glow + flicker);
                int g = Math.round(60 + 195 * k);
                yield WorldDraw.withAlpha((Math.round(20 * k) << 16) | (g << 8) | Math.round(40 * k), Math.round(a * (0.45f + 0.55f * k)));
            }
            case 4 -> {
                int base = UiTheme.lerpColor(0xFF1A0838, 0xFF3A1A78, v);
                float twinkle = HatPattern.starlight(col, row, t);
                yield WorldDraw.withAlpha(twinkle == 0f ? base : UiTheme.lerpColor(base, 0xFFE0CAFF, twinkle * 0.22f), a);
            }
            case 5 -> WorldDraw.withAlpha(0xFF050508, a);
            case 6 -> WorldDraw.withAlpha(UiTheme.lerpColor(0xFFFFFFFF, this.color.argb(), 0.25f), Math.round(a * 0.5f));
            default -> WorldDraw.withAlpha(this.color.argb(), a);
        };
    }

    private static int rainbowColor(float u, double t) {
        return java.awt.Color.HSBtoRGB((float)((u + t * 0.15) % 1.0), 0.8f, 1f);
    }

    private int edgeColor(int style, int col, double t) {
        return switch (style) {
            case 2 -> WorldDraw.withAlpha(rainbowColor(col / (float) SEG, t), 255);
            case 3 -> 0xFF40FF70;
            case 4 -> 0xFFB080FF;
            case 5 -> WorldDraw.withAlpha(this.color2.argb(), 255);
            case 6 -> 0xFFFFFFFF;
            case 1 -> WorldDraw.withAlpha(this.color2.argb(), 255);
            default -> WorldDraw.withAlpha(UiTheme.lerpColor(this.color.argb(), 0xFFFFFFFF, 0.3f), 255);
        };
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

        // Advance with the displayed world, not a wrapping wall clock. Pausing freezes the hat.
        double t = (p.tickCount + (double) partial) * this.speed.get() / 20.0;
        if (this.spin.get()) m.rotateY(-(float)((t * 0.4) % (2.0 * Math.PI)));
        float r = this.radius.get(), h = this.height.get();
        int style = this.style.index(), rows = HatPattern.rows(style);
        int alpha = Math.round(255 * this.opacity.get() / 100f);
        int stride = rows + 1;
        for (int i = 0; i < SEG; i++) {
            for (int k = 0; k <= rows; k++) {
                surface[i * stride + k] = colorAt(style, i, k, k / (float)rows, t, alpha);
            }
        }
        VertexConsumer quads = f.quads();
        for (int i = 0; i < SEG; i++) {
            int j = HatPattern.next(i);
            for (int k = 0; k < rows; k++) {
                float v0 = k / (float) rows, v1 = (k + 1) / (float) rows;
                vert(quads, m, X[i], Z[i], v0, r, h, surface[i * stride + k]);
                vert(quads, m, X[i], Z[i], v1, r, h, surface[i * stride + k + 1]);
                vert(quads, m, X[j], Z[j], v1, r, h, surface[j * stride + k + 1]);
                vert(quads, m, X[j], Z[j], v0, r, h, surface[j * stride + k]);
            }
        }

        boolean neon = style == 5;
        if (this.outline.get() || neon) {
            VertexConsumer glow = f.glow();
            for (int i = 0; i < SEG; i++) rim[i] = edgeColor(style, i, t);
            for (int i = 0; i < SEG; i++) {
                int j = HatPattern.next(i);
                vert(glow, m, X[i], Z[i], 1f, r, h, rim[i]);
                vert(glow, m, X[j], Z[j], 1f, r, h, rim[j]);
                vertDown(glow, m, j, r, rim[j] & 0x00FFFFFF);
                vertDown(glow, m, i, r, rim[i] & 0x00FFFFFF);
            }
            if (neon) {
                for (int i = 0; i < SEG; i += SEG / 8) {
                    int c = rim[i];
                    float xl = X[i] * NARROW_COS + Z[i] * NARROW_SIN;
                    float zl = Z[i] * NARROW_COS - X[i] * NARROW_SIN;
                    float xr = X[i] * NARROW_COS - Z[i] * NARROW_SIN;
                    float zr = Z[i] * NARROW_COS + X[i] * NARROW_SIN;
                    vert(glow, m, xl, zl, 0f, r, h, c);
                    vert(glow, m, xl, zl, 1f, r, h, c & 0x00FFFFFF);
                    vert(glow, m, xr, zr, 1f, r, h, c & 0x00FFFFFF);
                    vert(glow, m, xr, zr, 0f, r, h, c);
                }
            }
        }
        if (style == 4) glints(f.glow(), m, r, h, t, alpha);
    }

    /** Two soft, crossing diamonds tangent to the same cone, not billboards or extra particles. */
    private static void glints(VertexConsumer vc, Matrix4f m, float r, float h, double t, int alpha) {
        float inv = (float)(1.0 / Math.hypot(r, h));
        for (HatPattern.Star star : HatPattern.STARS) {
            int col = star.col(), row = star.row();
            float x = X[col], z = Z[col];
            float v = Math.min(0.94f, row / (float)ROWS);
            // Surface normal offset (blocks) avoids coplanar flicker but retains normal world depth testing.
            float cx = x * (r * v + 0.003f * h * inv);
            float cy = h * (1f - v) + 0.003f * r * inv;
            float cz = z * (r * v + 0.003f * h * inv);
            float twist = star.tiltSin(), cs = star.tiltCos();
            float ux = -z * cs + x * r * inv * twist, uy = -h * inv * twist, uz = x * cs + z * r * inv * twist;
            float vx = z * twist + x * r * inv * cs, vy = -h * inv * cs, vz = -x * twist + z * r * inv * cs;
            float light = HatPattern.starlight(col, row, t);
            float length = star.size() * r * (0.82f + 0.18f * light);
            int core = WorldDraw.withAlpha(0xFFF3E2FF, Math.round(alpha * (0.30f + 0.70f * light)));
            diamond(vc,m,cx,cy,cz,ux,uy,uz,vx,vy,vz,length*0.81f,length*0.18f,core);
            diamond(vc,m,cx,cy,cz,vx,vy,vz,ux,uy,uz,length,length*0.17f,core);
        }
    }

    private static void diamond(VertexConsumer vc, Matrix4f m, float x,float y,float z,
                                float dx,float dy,float dz,float wx,float wy,float wz,float l,float w,int core) {
        int edge = core & 0xffffff;
        vc.addVertex(m,x-wx*w,y-wy*w,z-wz*w).setColor(core);
        vc.addVertex(m,x+dx*l,y+dy*l,z+dz*l).setColor(edge);
        vc.addVertex(m,x+wx*w,y+wy*w,z+wz*w).setColor(core);
        vc.addVertex(m,x-dx*l,y-dy*l,z-dz*l).setColor(edge);
    }

    private static void vert(VertexConsumer vc, Matrix4f m, float x, float z, float v, float r, float h, int argb) {
        float rr = r * v;
        vc.addVertex(m, x * rr, h * (1f - v), z * rr).setColor(argb);
    }

    private static void vertDown(VertexConsumer vc, Matrix4f m, int col, float r, int argb) {
        float rr = r * 1.02f;
        vc.addVertex(m, X[col] * rr, -0.04f, Z[col] * rr).setColor(argb);
    }
}
