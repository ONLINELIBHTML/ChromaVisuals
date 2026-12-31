package net.developer.chromavisuals.module.visuals;

/** Slow, bounded phase shared by the animated accent and HUD shine. */
final class NeonColorFlow {
    // A full turn at about 0.85 radians per second, expressed in nanoseconds.
    static final long PERIOD_NANOS = 7_391_982_714L;

    private NeonColorFlow() {}

    static float phase(long nowNanos, boolean enabled) {
        if (!enabled) return 0f;
        double fraction = Math.floorMod(nowNanos, PERIOD_NANOS) / (double) PERIOD_NANOS;
        return (float) Math.sin(fraction * (2.0 * Math.PI));
    }
}
