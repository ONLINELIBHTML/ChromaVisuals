package net.developer.chromavisuals.module.visuals;

/** Closed 32-sided hat. Galaxy stars belong to material-space vertices for their whole lifetime. */
final class HatPattern {
    static final int SEGMENTS = 32, RINGS = 6;
    private static final double TAU = 2.0 * Math.PI;
    private static final float[] PHASE = new float[SEGMENTS * (RINGS + 1)];
    private static final float[] RATE = new float[PHASE.length];
    record Star(int col, int row, float size, float tiltSin, float tiltCos) {}
    static final Star[] STARS;
    static {
        var anchors = new java.util.ArrayList<Star>();
        for (int col = 0; col < SEGMENTS; col++) {
            for (int row = 1; row <= RINGS; row++) {
                int i = col * (RINGS + 1) + row;
                if (hash(i * 667 + 23) > 0.93f) {
                    PHASE[i] = hash(i + 91);
                    RATE[i] = 0.38f + 0.34f * hash(i * 13 + 7);
                    double tilt = (hash(i + 117) - 0.5) * 0.72;
                    anchors.add(new Star(col, row, 0.040f + 0.026f * hash(i + 11),
                            (float)Math.sin(tilt), (float)Math.cos(tilt)));
                }
            }
        }
        STARS = anchors.toArray(Star[]::new);
    }

    static int next(int column) { return column == SEGMENTS - 1 ? 0 : column + 1; }
    static int rows(int style) { return style >= 2 && style <= 4 ? RINGS : 1; }

    static float starlight(int col, int row, double seconds) {
        int i = col * (RINGS + 1) + row;
        if (RATE[i] == 0f) return 0f;
        double wave = 0.5 + 0.5 * Math.cos(TAU * ((seconds * RATE[i] + PHASE[i]) % 1.0));
        return (float)(0.18 + 0.82 * wave * wave);
    }

    static float hash(int n) {
        n = (n << 13) ^ n;
        return ((n * (n * n * 15731 + 789221) + 1376312589) & 0x7fffffff) / 2147483647f;
    }

    private HatPattern() {}
}
