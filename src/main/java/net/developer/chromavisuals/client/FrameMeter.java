package net.developer.chromavisuals.client;

import java.lang.ref.WeakReference;
import java.util.Arrays;

/** Two seconds of foreground warmup followed by 20 seconds of complete frame intervals. */
public final class FrameMeter {
    private static final long SECOND = 1_000_000_000L, WARMUP = 2 * SECOND, DURATION = 20 * SECOND;
    private static final long SLOW_FRAME = 50_000_000L;
    private static final Object DEFAULT_SCENE = new Object();
    // Buckets are upper bounds in ms; bucket 1001 is strictly greater than 1000 ms.
    private final int[] histogram = new int[1002];
    private int frames, slowFrames;
    private long elapsed, warm, last;
    private boolean running, measuring, haveLast, complete;
    private WeakReference<Object> scene;
    private String result = "";

    public void start() {
        Arrays.fill(histogram, 0);
        frames = slowFrames = 0;
        elapsed = 0;
        resetOrigin();
        result = "";
        complete = false;
        running = true;
    }

    public boolean running() { return running; }
    public boolean warmingUp() { return running && !measuring; }
    public boolean complete() { return complete; }
    public String result() { return result; }
    public int seconds() { return (int) Math.max(0L, 20 - elapsed / SECOND); }
    public int warmupSeconds() { return (int) Math.max(0L, 2 - warm / SECOND); }

    /** Separate human-readable values for sharing; no live FPS or instantaneous samples. */
    public String report() {
        if (!complete) return "";
        return String.format(java.util.Locale.ROOT, "%d frames / %.3f s; avg %.2f FPS; P95 %s ms; P99 %s ms; >=50 ms: %d",
                frames, elapsed / 1e9, frames * 1e9 / elapsed, percentile(0.95), percentile(0.99), slowFrames);
    }

    public void frame(long now, boolean active) { frame(now, active, DEFAULT_SCENE); }

    public void frame(long now, boolean active, Object world) {
        if (!running) return;
        if (!active || world == null || (scene != null && scene.get() != world)) {
            if (measuring) {
                result = "Benchmark interrupted; retry";
                running = false;
            }
            resetOrigin();
            if (!running || !active || world == null) return;
        }
        if (!haveLast) {
            haveLast = true;
            scene = new WeakReference<>(world);
            last = now;
            return;
        }
        long dt = now - last;
        if (dt <= 0) return;
        last = now;
        if (!measuring) {
            warm += dt;
            if (warm >= WARMUP) measuring = true;
            // Only complete intervals after the warmup boundary enter the histogram.
            return;
        }
        elapsed += dt;
        frames++;
        if (dt >= SLOW_FRAME) slowFrames++;
        histogram[(int) Math.min(1001, Math.ceil(dt / 1e6))]++;
        if (elapsed >= DURATION) {
            // Include the complete final frame, even when it overshoots the target.
            result = Math.round(frames * 1e9 / elapsed) + " FPS  ·  P95/P99 "
                    + percentile(0.95) + "/" + percentile(0.99) + " ms  ·  50ms+: " + slowFrames;
            complete = true;
            running = false;
            resetOrigin();
        }
    }

    private void resetOrigin() {
        haveLast = measuring = false;
        warm = 0;
        scene = null;
    }

    private String percentile(double rank) {
        int wanted = Math.max(1, (int) Math.ceil(frames * rank));
        int cumulative = 0;
        for (int ms = 0; ms < histogram.length; ms++) {
            cumulative += histogram[ms];
            if (cumulative >= wanted) return ms == 1001 ? ">1000" : Integer.toString(ms);
        }
        throw new IllegalStateException("Incomplete frame histogram");
    }
}
