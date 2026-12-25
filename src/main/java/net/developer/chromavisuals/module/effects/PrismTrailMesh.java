package net.developer.chromavisuals.module.effects;

/** Camera-relative geometry for the Electric and Prism trails, with no Minecraft dependencies. */
final class PrismTrailMesh {
    private static final float TAU = (float)(Math.PI * 2);
    private static final int PERIOD = 4000;

    final float[] x = new float[TrailHistory.MAX_POINTS], y = x.clone(), z = x.clone();
    final float[] ax = x.clone(), ay = x.clone(), az = x.clone();
    final float[] ux = x.clone(), uy = x.clone(), uz = x.clone();
    final float[] alpha = x.clone(), core = x.clone(), glow = x.clone(), strand = x.clone();
    final int[] colors = new int[TrailHistory.MAX_POINTS], accents = colors.clone();
    int size;

    static int quadsPerSegment(int tier) {
        // One normal core, optionally two chromatic strands; two transparent halo halves.
        return tier == 0 ? 3 : 5;
    }

    static float fade(float t, long age, long life) {
        float ageFactor = clamp(1f - Math.max(0L, age) / (float)Math.max(1L, life), 0, 1);
        return smooth(clamp(t * 5f, 0, 1)) * smooth(ageFactor);
    }

    private static float smooth(float x) { return x * x * (3f - 2f * x); }
    private static float clamp(float x, float lo, float hi) { return Math.max(lo, Math.min(hi, x)); }

    static float phase(long at, long now) {
        // Integer cycles over a fixed period are continuous at wrap and retain precision on long sessions.
        return TAU * (3f * Math.floorMod(at, PERIOD) / PERIOD - Math.floorMod(now, PERIOD) / (float)PERIOD);
    }

    void prepare(TrailHistory.Point[] points, int count, long now, long life, double camX, double camY,
                 double camZ, float height, float lift, float brightness, boolean prism) {
        size = count;
        float lastNx = 1f, lastNz = 0f;
        for (int i = 0; i < count; i++) {
            TrailHistory.Point p = points[i];
            TrailHistory.Point before = points[Math.max(0, i - 1)];
            TrailHistory.Point after = points[Math.min(count - 1, i + 1)];
            double dx = after.x() - before.x(), dy = after.y() - before.y(), dz = after.z() - before.z();
            double horizontal = Math.sqrt(dx * dx + dz * dz);
            float nx = lastNx, nz = lastNz;
            if (horizontal > 1.0e-5) {
                nx = (float)(dz / horizontal);
                nz = (float)(-dx / horizontal);
                // Do not flip the sides on a sharp U-turn.
                if (nx * lastNx + nz * lastNz < 0) { nx = -nx; nz = -nz; }
            }
            lastNx = nx; lastNz = nz;
            // Near-vertical movement turns the width axis sideways, so a jumping/falling trail
            // does not collapse to zero-area quads along the direction of travel.
            double total = Math.hypot(horizontal, dy);
            float verticalWeight = total > 1.0e-5 ? (float)(Math.abs(dy) / total) : 0f;
            ux[i] = nx * verticalWeight;
            uy[i] = total > 1.0e-5 ? (float)(horizontal / total) : 1f;
            uz[i] = nz * verticalWeight;
            float t = i / (float)Math.max(1, count - 1);
            float taper = 0.10f + 0.90f * smooth(t);
            float a = phase(p.at(), now);
            float wave = (float)Math.sin(a);
            float pulse = 0.65f + 0.35f * (float)Math.cos(a * 2f);
            float rapid = prism ? wave : 0.74f * wave + 0.26f * (float)Math.sin(a * 3f);
            float lateral = Math.min(0.32f, height * 0.16f) * taper;
            float drift = rapid * lateral * 0.2f;
            x[i] = (float)(p.x() - camX) + nx * drift;
            y[i] = (float)(p.y() - camY) + lift + height * (0.43f + rapid * (prism ? 0.07f : 0.12f));
            z[i] = (float)(p.z() - camZ) + nz * drift;

            // The two filaments rotate on opposite sides of the center ribbon.
            ax[i] = nx * lateral * wave;
            az[i] = nz * lateral * wave;
            ay[i] = height * (0.12f * (float)Math.cos(a)) * taper;
            core[i] = clamp(height * (prism ? 0.055f : 0.026f), 0.015f, 0.13f) * taper;
            glow[i] = Math.max(core[i] * 2.5f, clamp(height * 0.13f, 0.045f, 0.40f) * taper);
            strand[i] = Math.max(0.006f, core[i] * 0.40f);
            alpha[i] = fade(t, now - p.at(), life) * clamp(brightness, 0, 1) * (0.70f + 0.30f * pulse);
        }
    }
}
