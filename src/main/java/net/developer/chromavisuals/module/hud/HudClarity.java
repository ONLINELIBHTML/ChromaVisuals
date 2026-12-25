package net.developer.chromavisuals.module.hud;

/** Geometry and state policy shared by both Dynamic Island layouts. No game objects or frame allocations. */
final class HudClarity {
    static final long TOAST_NS = 3_000_000_000L;
    static final int TEXT_X = 26;
    private HudClarity() {}

    enum Source {
        NOTICE("Notification", "Уведомление"), COMBO("Combo", "Серия"),
        MUSIC("Now playing", "Сейчас играет"), STATS("Performance", "Система");
        final String en, ru;
        Source(String en, String ru) { this.en = en; this.ru = ru; }
    }

    static Source source(long remaining, int combo, boolean playing) {
        if (remaining > 0) return Source.NOTICE;
        if (combo > 1) return Source.COMBO;
        return playing ? Source.MUSIC : Source.STATS;
    }

    // Reserve 8 pixels on either side; omit the island instead of drawing invalid geometry.
    static int cap(int screenWidth) {
        return screenWidth < 80 ? 0 : Math.min(260, screenWidth - 16);
    }

    static int goal(int cap, int labelWidth, int kindWidth) {
        return Math.min(cap, Math.max(64, TEXT_X + Math.max(labelWidth, kindWidth) + 8));
    }

    static float nextWidth(float old, int target, long elapsed, boolean still) {
        if (still || elapsed < 0 || elapsed > 350_000_000L || old <= 0) return target;
        double t = 1.0 - Math.exp(-14 * elapsed / 1.0e9);
        return old + (target - old) * (float)t;
    }

    static int progressPixels(int w, double value) {
        if (w <= 0 || !(value > 0) || !Double.isFinite(value)) return 0;
        return (int)Math.round(Math.min(1.0, value) * w);
    }
}
