package net.developer.chromavisuals.client;

import java.util.Arrays;

/** Lightweight 20-second foreground-only frame-time measurement. */
public final class FrameMeter {
    private static final long DURATION = 20_000_000_000L;
    private static final long SLOW_FRAME = 50_000_000L;
    private final int[] histogram = new int[1001];
    private int frames, slowFrames;
    private long elapsed, last;
    private boolean running;
    private String result = "";

    public void start() {
        Arrays.fill(histogram, 0);
        frames = slowFrames = 0;
        last = elapsed = 0;
        result = "";
        running = true;
    }

    public boolean running() { return running; }
    public String result() { return result; }
    public int seconds() { return Math.max(0, 20 - (int) (elapsed / 1_000_000_000L)); }

    public void frame(long now, boolean active) {
        if (!running) return;
        // Starting the benchmark in its menu is expected. But once sampling has
        // begun, do not silently splice together gameplay from separate sessions.
        if (!active) {
            if (frames > 0) {
                result = "Benchmark interrupted; retry";
                running = false;
            }
            last = 0;
            return;
        }
        long previous = last;
        last = now;
        long dt = now - previous;
        if (previous == 0 || dt <= 0) return;

        elapsed += dt;
        frames++;
        if (dt >= SLOW_FRAME) slowFrames++;
        histogram[(int) Math.min(1000, Math.ceil(dt / 1e6))]++;
        if (elapsed >= DURATION) {
            // Elapsed includes the final complete frame (even a hitch); trimming
            // it to exactly 20.0 seconds would understate that frame's cost.
            result = Math.round(frames * 1e9 / elapsed) + " FPS  ·  P95/P99 "
                    + percentile(0.95) + "/" + percentile(0.99) + " ms  ·  50ms+: " + slowFrames;
            running = false;
        }
    }

    private String percentile(double rank) {
        int wanted = Math.max(1, (int) Math.ceil(frames * rank));
        int cumulative = 0;
        for (int ms = 0; ms < histogram.length; ms++) {
            cumulative += histogram[ms];
            if (cumulative >= wanted) return ms == 1000 ? "1000+" : Integer.toString(ms);
        }
        return "1000+";
    }
}
