package net.developer.chromavisuals.client;

import java.util.Arrays;

public final class FrameMeter {
    private final int[] histogram = new int[1001];
    private int frames;
    private long elapsed, last;
    private boolean running;
    private String result = "";

    public void start() {
        Arrays.fill(histogram,0);
        frames = 0;
        last = elapsed = 0;
        result = "";
        running = true;
    }

    public boolean running() { return running; }
    public String result() { return result; }
    public int seconds() { return 20 - (int)(elapsed/1_000_000_000L); }

    public void frame(long now, boolean active) {
        if (!running) return;
        long dt = now - last;
        long previous = last;
        last = active ? now : 0;
        if (!active || previous == 0 || dt <= 0) return;
        elapsed += dt;
        frames++;
        histogram[(int)Math.min(1000,Math.round(dt/1e6))]++;
        if (elapsed >= 20_000_000_000L) {
            int cumulative = 0;
            int p99 = 0;
            for (;p99<1000;p99++) {
                cumulative += histogram[p99];
                if (cumulative >= frames*0.99) break;
            }
            result = Math.round(frames * 1e9 / elapsed) + " FPS  •  P99 " + p99 + (p99 == 1000 ? "+" : "") + " ms";
            running = false;
        }
    }
}
