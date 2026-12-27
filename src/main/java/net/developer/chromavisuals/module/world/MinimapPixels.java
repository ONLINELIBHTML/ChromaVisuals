package net.developer.chromavisuals.module.world;

import java.util.BitSet;

/** Render-thread-only CPU image with pending updates to its native texture. */
final class MinimapPixels {
    @FunctionalInterface interface Writer {
        void set(int x, int y, int color);
    }

    private final int width;
    private final int[] colors;
    private final BitSet dirty;

    MinimapPixels(int width, int height) {
        this.width = width;
        this.colors = new int[Math.multiplyExact(width, height)];
        this.dirty = new BitSet(colors.length);
        invalidate();
    }

    /** On a scan row, only keep genuinely changed values pending for the native image. */
    void set(int x, int y, int color) {
        int i = y * width + x;
        if (colors[i] != color) {
            colors[i] = color;
            dirty.set(i);
        }
    }

    boolean pending() { return !dirty.isEmpty(); }

    void invalidate() {
        dirty.set(0, colors.length);
    }

    /**
     * Copy changed pixels in scan order and submit a single texture upload.
     * Pending state survives any exception (including a failed GPU upload), so
     * retry is safe. A new image always calls invalidate() before this method.
     */
    void flush(Writer write, Runnable upload) {
        if (!pending()) return;
        for (int i = dirty.nextSetBit(0); i >= 0; i = dirty.nextSetBit(i + 1)) {
            write.set(i % width, i / width, colors[i]);
        }
        upload.run();
        dirty.clear();
    }
}
