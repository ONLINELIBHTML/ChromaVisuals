package net.developer.chromavisuals.client.gui;

/** Relative to the free travel, not to the absolute screen size. Works across GUI scales. */
final class WindowAnchor {
    static final int CENTER = 5000, UNIT = 10000;
    private WindowAnchor() {}

    private static int margin(int screen, int window) {
        return Math.min(4, Math.max(0, screen - window) / 2);
    }
    static int position(int anchor, int screen, int window) {
        int margin = margin(screen, window);
        int travel = Math.max(0, screen - window - 2 * margin);
        return margin + (int)(((long) Math.clamp(anchor, 0, UNIT) * travel + UNIT/2) / UNIT);
    }
    static int clamp(int pos, int screen, int window) {
        int margin = margin(screen, window);
        return Math.clamp(pos, margin, Math.max(margin, screen - window - margin));
    }
    static int encode(int pos, int screen, int window, int previous) {
        int margin = margin(screen, window);
        int travel = Math.max(0, screen - window - 2 * margin);
        return travel == 0 ? Math.clamp(previous, 0, UNIT)
                : (int)(((long)(clamp(pos, screen, window) - margin) * UNIT + travel/2) / travel);
    }
}
