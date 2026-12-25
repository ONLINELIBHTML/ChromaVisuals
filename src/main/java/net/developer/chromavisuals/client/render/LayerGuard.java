package net.developer.chromavisuals.client.render;

import java.util.function.Consumer;

/** Render-thread-only retry state. One instance per registration, not per frame. */
final class LayerGuard<T> {
    private static final long SECOND = 1_000_000_000L;
    private final Consumer<T> draw;
    private final Reporter reporter;
    private int failures;
    private long retryAt;
    private boolean reported;
    private long lastReport;

    interface Reporter {
        void warn(RuntimeException cause, int retrySeconds);
    }

    LayerGuard(Consumer<T> draw, Reporter reporter) {
        this.draw = draw;
        this.reporter = reporter;
    }

    // false means the current layer may have left an unfinished vertex batch.
    boolean render(T frame, long now) {
        if (failures != 0 && now - retryAt < 0) return true;
        try {
            draw.accept(frame);
            failures = 0;
            return true;
        } catch (RuntimeException ex) {
            // Stop a broken effect from throwing (and building a stack trace) on every frame.
            failures = Math.min(4, failures + 1);
            int delay = 1 << (failures - 1);
            retryAt = now + delay * SECOND;
            // Keep the log quiet even if the failure alternates with successful frames.
            if (!reported || now - lastReport >= 30 * SECOND) {
                reported = true;
                lastReport = now;
                reporter.warn(ex, delay);
            }
            return false;
        }
    }

    void reset() {
        failures = 0;
        retryAt = 0;
        reported = false;
        lastReport = 0;
    }
}
