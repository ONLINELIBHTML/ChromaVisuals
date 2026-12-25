package net.developer.chromavisuals.module.visuals;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import java.util.Random;

/** A stable star atlas: small diamonds, a tilted galactic band and rare soft four-point flares. */
final class SkyStarField {
    private static final int MAX = 1024;
    private static final int[] LIMITS = {192, 512, MAX};
    private static final int PHASES = 16, SPEEDS = 4;
    private static final double TAU = Math.PI * 2;
    private static final float[] PHASE_COS = new float[PHASES], PHASE_SIN = new float[PHASES];
    static {
        for (int i = 0; i < PHASES; i++) {
            PHASE_COS[i] = (float)Math.cos(TAU * i / PHASES);
            PHASE_SIN[i] = (float)Math.sin(TAU * i / PHASES);
        }
    }

    private record Star(float x, float y, float z,
                        float ux, float uy, float uz, float vx, float vy, float vz,
                        int rgb, int twinkle, float brightness, boolean flare) {}

    private final Star[] atlas = new Star[MAX];
    private final float[] twinkle = new float[PHASES * SPEEDS];

    SkyStarField() {
        Random rnd = new Random(1337);
        // Orthonormal basis of an inclined great circle through the northern night sky.
        double cYaw = Math.cos(0.65), sYaw = Math.sin(0.65);
        double cTilt = Math.cos(1.02), sTilt = Math.sin(1.02);
        for (int i = 0; i < atlas.length; i++) {
            float x, y, z;
            if (rnd.nextFloat() < 0.34f) {
                // Slightly different latitudes make a soft star-rich band instead of a rigid line.
                double lon = 0.24 + rnd.nextDouble() * (Math.PI - 0.48);
                double lat = (rnd.nextDouble() - rnd.nextDouble()) * 0.16;
                double a = Math.cos(lon) * Math.cos(lat);
                double b = Math.sin(lon) * Math.cos(lat);
                double h = Math.sin(lat);
                x = (float)(a * cYaw - b * sYaw * cTilt - h * sYaw * sTilt);
                y = (float)(b * sTilt - h * cTilt);
                z = (float)(a * sYaw + b * cYaw * cTilt + h * cYaw * sTilt);
            } else {
                y = 0.08f + rnd.nextFloat() * 0.92f;
                double angle = rnd.nextDouble() * TAU;
                float horizontal = (float)Math.sqrt(Math.max(0, 1 - y * y));
                x = horizontal * (float)Math.cos(angle);
                z = horizontal * (float)Math.sin(angle);
            }

            // Precompute the tangent frame once. No per-star normalizations in render.
            float horizontal = (float)Math.sqrt(x * x + z * z);
            float ux = horizontal < 0.0001f ? 1 : z / horizontal;
            float uz = horizontal < 0.0001f ? 0 : -x / horizontal;
            float vx = y * uz, vy = z * ux - x * uz, vz = -y * ux;
            float seed = rnd.nextFloat();
            boolean flare = i % 23 == 3;
            float size = (0.00095f + 0.0017f * seed * seed * seed) * (flare ? 1.28f : 1);
            float tint = rnd.nextFloat();
            int rgb = tint < 0.22f ? 0xB4D2FF : tint > 0.83f ? 0xFFE0CF : 0xF7F5FF;
            float brightness = (0.43f + 0.57f * seed) * (0.52f + 0.48f * Math.min(1, y / 0.35f));
            atlas[i] = new Star(x, y, z, ux * size, 0, uz * size, vx * size, vy * size, vz * size,
                    rgb, rnd.nextInt(twinkle.length), brightness, flare);
        }
    }

    void render(VertexConsumer vc, PoseStack.Pose pose, float radius, float night,
                float phase, int requested, int tier) {
        int count = Math.min(Math.max(0, requested), LIMITS[tier]);
        if (count == 0) return;

        // Reuse four smooth frequencies and sixteen phases across the atlas.
        // All frequencies are integer multiples of the 64s master cycle, so the wrap is seamless.
        for (int speed = 0; speed < SPEEDS; speed++) {
            float angle = phase * (14 + 7 * speed);
            float cs = (float)Math.cos(angle), sn = (float)Math.sin(angle);
            for (int i = 0; i < PHASES; i++) {
                twinkle[speed * PHASES + i] = 0.76f + 0.24f * (sn * PHASE_COS[i] + cs * PHASE_SIN[i]);
            }
        }

        for (int i = 0; i < count; i++) {
            Star s = atlas[i];
            int a = Math.round(255 * night * twinkle[s.twinkle] * s.brightness);
            if (a < 6) continue;
            int color = (a << 24) | s.rgb;
            if (s.flare && tier > 0) {
                // Two tapered rays with transparent tips; the brightest point remains a small diamond.
                int light = (Math.round(a * 0.48f) << 24) | s.rgb;
                diamond(vc, pose, radius, s, 3.1f, 0.23f, s.rgb, light);
                diamond(vc, pose, radius, s, 0.23f, 2.45f, light, s.rgb);
            }
            diamond(vc, pose, radius, s, 1, 1, color, color);
        }
    }

    private static void diamond(VertexConsumer vc, PoseStack.Pose pose, float r, Star s,
                                float u, float v, int alongU, int alongV) {
        float x = s.x * r, y = s.y * r, z = s.z * r;
        float ux = s.ux * u * r, uy = s.uy * u * r, uz = s.uz * u * r;
        float vx = s.vx * v * r, vy = s.vy * v * r, vz = s.vz * v * r;
        vc.addVertex(pose, x - ux, y - uy, z - uz).setColor(alongU);
        vc.addVertex(pose, x - vx, y - vy, z - vz).setColor(alongV);
        vc.addVertex(pose, x + ux, y + uy, z + uz).setColor(alongU);
        vc.addVertex(pose, x + vx, y + vy, z + vz).setColor(alongV);
    }
}
