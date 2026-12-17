package net.developer.chromavisuals.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import java.util.Random;

/**
 * Светящиеся частицы в стиле Trails: квадрат с яркой рамкой и мягким ореолом.
 * Эффекты мода создают их вместо обычных частиц, когда включён Glow Effects.
 */
public final class GlowFx {

    public static final int SHAPE_SQUARE = 0;
    public static final int SHAPE_DIAMOND = 1;
    public static final int SHAPE_SOFT = 2;

    private static final int MAX = 4000;
    private static final float[] X = new float[MAX], Y = new float[MAX], Z = new float[MAX];
    private static final double[] BX = new double[MAX], BY = new double[MAX], BZ = new double[MAX];
    private static final float[] VX = new float[MAX], VY = new float[MAX], VZ = new float[MAX];
    private static final float[] AGE = new float[MAX], LIFE = new float[MAX], SIZE = new float[MAX];
    private static final float[] GRAV = new float[MAX], DRAG = new float[MAX], SPIN = new float[MAX];
    private static final int[] RGB = new int[MAX];
    private static int count;
    private static final Random RANDOM = new Random();
    private static long lastNanos;
    private static boolean registered;

    /** Настройки из модуля Glow Effects. */
    public static volatile boolean enabled;
    public static volatile int shape = SHAPE_SQUARE;
    public static volatile float sizeScale = 1f;
    public static volatile float brightness = 0.9f;

    private GlowFx() {
    }

    public static void init() {
        if (!registered) {
            registered = true;
            WorldDraw.add(GlowFx::render);
        }
    }

    public static void clear() {
        count = 0;
    }

    /** Добавляет светящуюся частицу. Скорость в блоках за тик, как у обычных частиц. */
    public static void spawn(double x, double y, double z, double vx, double vy, double vz, int rgb, float size, float lifeSec,
                             float gravity, float drag) {
        if (count >= MAX) {
            return;
        }
        int i = count++;
        BX[i] = x;
        BY[i] = y;
        BZ[i] = z;
        X[i] = 0;
        Y[i] = 0;
        Z[i] = 0;
        VX[i] = (float) vx * 20f;
        VY[i] = (float) vy * 20f;
        VZ[i] = (float) vz * 20f;
        AGE[i] = 0;
        LIFE[i] = lifeSec * (0.8f + RANDOM.nextFloat() * 0.4f);
        SIZE[i] = size;
        GRAV[i] = gravity;
        DRAG[i] = drag;
        SPIN[i] = (RANDOM.nextFloat() - 0.5f) * 3f;
        RGB[i] = rgb & 0xFFFFFF;
    }

    /**
     * Перевод обычной частицы в светящуюся. false: эту частицу оставляем как есть
     * (листья, снег, блоки и прочее, что должно выглядеть натурально).
     */
    public static boolean convert(ParticleOptions o, double x, double y, double z, double vx, double vy, double vz) {
        if (!enabled) {
            return false;
        }
        ParticleType<?> t = o.getType();
        float size = 0.07f;
        float life = 0.9f;
        float grav = 0f;
        float drag = 0.9f;
        int rgb;
        if (o instanceof DustParticleOptions d) {
            Vector3f c = d.getColor();
            rgb = (Math.round(c.x() * 255) << 16) | (Math.round(c.y() * 255) << 8) | Math.round(c.z() * 255);
            size = 0.05f + d.getScale() * 0.035f;
            life = 0.8f;
        } else if (t == ParticleTypes.FLAME || t == ParticleTypes.SMALL_FLAME) {
            rgb = 0xFF9A3C;
            grav = -0.3f;
            life = 0.6f;
        } else if (t == ParticleTypes.SOUL_FIRE_FLAME || t == ParticleTypes.SOUL) {
            rgb = 0x4FE3FF;
            grav = -0.3f;
            life = 0.8f;
        } else if (t == ParticleTypes.END_ROD) {
            rgb = 0xF4EEFF;
            life = 1.1f;
        } else if (t == ParticleTypes.ENCHANT || t == ParticleTypes.WITCH) {
            rgb = 0xB46BFF;
            life = 1f;
        } else if (t == ParticleTypes.HEART) {
            rgb = 0xFF4F7A;
            size = 0.1f;
            grav = -0.2f;
        } else if (t == ParticleTypes.TOTEM_OF_UNDYING) {
            rgb = RANDOM.nextBoolean() ? 0xFFE04F : 0x7CFF6B;
            grav = 0.4f;
            life = 1.2f;
        } else if (t == ParticleTypes.ELECTRIC_SPARK || t == ParticleTypes.ENCHANTED_HIT || t == ParticleTypes.CRIT) {
            rgb = 0x8FF4FF;
            size = 0.05f;
            life = 0.5f;
        } else if (t == ParticleTypes.LAVA) {
            rgb = 0xFF6A1C;
            grav = 1.6f;
            vy = Math.max(vy, 0.15);
        } else if (t == ParticleTypes.SPLASH || t == ParticleTypes.FALLING_WATER || t == ParticleTypes.BUBBLE
                || t == ParticleTypes.DRIPPING_WATER) {
            rgb = 0x6FC8FF;
            size = 0.05f;
            grav = t == ParticleTypes.BUBBLE ? -0.5f : 1.2f;
            life = 0.7f;
        } else if (t == ParticleTypes.CLOUD || t == ParticleTypes.POOF) {
            rgb = 0xEAF2FF;
            size = 0.11f;
            life = 0.9f;
        } else if (t == ParticleTypes.FIREFLY) {
            rgb = 0xE8FF6A;
            size = 0.05f;
            life = 2.5f;
            vx = (RANDOM.nextDouble() - 0.5) * 0.02;
            vy = (RANDOM.nextDouble() - 0.5) * 0.01;
            vz = (RANDOM.nextDouble() - 0.5) * 0.02;
        } else if (t == ParticleTypes.WHITE_ASH || t == ParticleTypes.ASH) {
            rgb = 0xD8DDE8;
            size = 0.03f;
            life = 3f;
            grav = 0.05f;
        } else if (t == ParticleTypes.WARPED_SPORE || t == ParticleTypes.CRIMSON_SPORE) {
            rgb = t == ParticleTypes.WARPED_SPORE ? 0x3CF2C8 : 0xFF4F6A;
            size = 0.05f;
            life = 2f;
        } else if (o instanceof ColorParticleOption) {
            return false;
        } else {
            return false;
        }
        spawn(x, y, z, vx, vy, vz, rgb, size, life, grav, drag);
        return true;
    }

    private static void render(WorldDraw.Frame f) {
        long nowNanos = System.nanoTime();
        float dt = lastNanos == 0 ? 0.016f : Math.min(0.1f, (nowNanos - lastNanos) / 1e9f);
        lastNanos = nowNanos;
        Minecraft mc = Minecraft.getInstance();
        if (count == 0 || mc.level == null) {
            if (mc.level == null) {
                count = 0;
            }
            return;
        }
        // движение и удаление отживших (последний элемент встаёт на место удалённого)
        float dragK = (float) Math.pow(0.9, dt * 20);
        for (int i = 0; i < count; i++) {
            AGE[i] += dt;
            if (AGE[i] >= LIFE[i]) {
                count--;
                copy(count, i);
                i--;
                continue;
            }
            VY[i] -= GRAV[i] * dt * 4f;
            float k = DRAG[i] < 1f ? dragK : 1f;
            VX[i] *= k;
            VY[i] *= GRAV[i] != 0 ? 1f : k;
            VZ[i] *= k;
            X[i] += VX[i] * dt;
            Y[i] += VY[i] * dt;
            Z[i] += VZ[i] * dt;
        }
        Camera camera = mc.gameRenderer.getMainCamera();
        Vector3fc up = camera.upVector();
        Vector3fc left = camera.leftVector();
        float ux = up.x(), uy = up.y(), uz = up.z();
        float rx = -left.x(), ry = -left.y(), rz = -left.z();
        PoseStack.Pose pose = f.pose;
        float bright = brightness;
        int sh = shape;
        float scale = sizeScale;
        double t = nowNanos / 1e9;
        for (int pass = 0; pass < 2; pass++) {
            VertexConsumer vc = pass == 0 ? f.quads() : f.glow();
            for (int i = 0; i < count; i++) {
                float lifeT = AGE[i] / LIFE[i];
                float alpha = Math.min(1f, Math.min(lifeT * 8f, (1f - lifeT) * 3f)) * bright;
                float cx = (float) (BX[i] + X[i] - f.cam.x);
                float cy = (float) (BY[i] + Y[i] - f.cam.y);
                float cz = (float) (BZ[i] + Z[i] - f.cam.z);
                float d2 = cx * cx + cy * cy + cz * cz;
                if (d2 < 0.36f) {
                    continue; // у самой камеры не рисуем
                }
                float s = SIZE[i] * scale * (1f - lifeT * 0.35f);
                float angle = sh == SHAPE_DIAMOND ? Mth.PI / 4f : (float) (SPIN[i] * t);
                int rgb = RGB[i];
                if (sh == SHAPE_SOFT) {
                    if (pass == 0) {
                        square(vc, pose, cx, cy, cz, s, angle, rgb, alpha * 0.45f, rx, ry, rz, ux, uy, uz);
                    } else {
                        square(vc, pose, cx, cy, cz, s * 2f, angle, rgb, alpha * 0.18f, rx, ry, rz, ux, uy, uz);
                        square(vc, pose, cx, cy, cz, s * 3.2f, angle, rgb, alpha * 0.08f, rx, ry, rz, ux, uy, uz);
                    }
                } else if (pass == 0) {
                    square(vc, pose, cx, cy, cz, s, angle, rgb, alpha * 0.25f, rx, ry, rz, ux, uy, uz);
                    frame(vc, pose, cx, cy, cz, s, s * 0.18f, angle, rgb, alpha * 0.95f, rx, ry, rz, ux, uy, uz);
                } else {
                    square(vc, pose, cx, cy, cz, s * 2.2f, angle, rgb, alpha * 0.1f, rx, ry, rz, ux, uy, uz);
                    square(vc, pose, cx, cy, cz, s * 1.5f, angle, rgb, alpha * 0.14f, rx, ry, rz, ux, uy, uz);
                }
            }
        }
    }

    private static void copy(int from, int to) {
        BX[to] = BX[from];
        BY[to] = BY[from];
        BZ[to] = BZ[from];
        X[to] = X[from];
        Y[to] = Y[from];
        Z[to] = Z[from];
        VX[to] = VX[from];
        VY[to] = VY[from];
        VZ[to] = VZ[from];
        AGE[to] = AGE[from];
        LIFE[to] = LIFE[from];
        SIZE[to] = SIZE[from];
        GRAV[to] = GRAV[from];
        DRAG[to] = DRAG[from];
        SPIN[to] = SPIN[from];
        RGB[to] = RGB[from];
    }

    /** Квадрат, повёрнутый к камере и на угол angle вокруг оси взгляда. */
    public static void square(VertexConsumer vc, PoseStack.Pose pose, float cx, float cy, float cz, float half, float angle,
                              int rgb, float alpha, float rx, float ry, float rz, float ux, float uy, float uz) {
        float c = Mth.cos(angle) * half;
        float sn = Mth.sin(angle) * half;
        float ax = rx * c + ux * sn, ay = ry * c + uy * sn, az = rz * c + uz * sn;
        float bx = -rx * sn + ux * c, by = -ry * sn + uy * c, bz = -rz * sn + uz * c;
        int col = (Math.max(0, Math.min(255, Math.round(alpha * 255))) << 24) | rgb;
        vc.addVertex(pose, cx - ax - bx, cy - ay - by, cz - az - bz).setColor(col);
        vc.addVertex(pose, cx + ax - bx, cy + ay - by, cz + az - bz).setColor(col);
        vc.addVertex(pose, cx + ax + bx, cy + ay + by, cz + az + bz).setColor(col);
        vc.addVertex(pose, cx - ax + bx, cy - ay + by, cz - az + bz).setColor(col);
    }

    /** Рамка квадрата из четырёх полос. */
    public static void frame(VertexConsumer vc, PoseStack.Pose pose, float cx, float cy, float cz, float half, float th, float angle,
                             int rgb, float alpha, float rx, float ry, float rz, float ux, float uy, float uz) {
        float c = Mth.cos(angle);
        float sn = Mth.sin(angle);
        float ax = rx * c + ux * sn, ay = ry * c + uy * sn, az = rz * c + uz * sn;
        float bx = -rx * sn + ux * c, by = -ry * sn + uy * c, bz = -rz * sn + uz * c;
        int col = (Math.max(0, Math.min(255, Math.round(alpha * 255))) << 24) | rgb;
        float[][] bars = {{-half, half - th, half, half}, {-half, -half, half, -half + th},
                {-half, -half + th, -half + th, half - th}, {half - th, -half + th, half, half - th}};
        for (float[] r : bars) {
            vc.addVertex(pose, cx + ax * r[0] + bx * r[1], cy + ay * r[0] + by * r[1], cz + az * r[0] + bz * r[1]).setColor(col);
            vc.addVertex(pose, cx + ax * r[2] + bx * r[1], cy + ay * r[2] + by * r[1], cz + az * r[2] + bz * r[1]).setColor(col);
            vc.addVertex(pose, cx + ax * r[2] + bx * r[3], cy + ay * r[2] + by * r[3], cz + az * r[2] + bz * r[3]).setColor(col);
            vc.addVertex(pose, cx + ax * r[0] + bx * r[3], cy + ay * r[0] + by * r[3], cz + az * r[0] + bz * r[3]).setColor(col);
        }
    }
}
