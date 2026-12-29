package net.developer.chromavisuals.module.world;

/** Source texels for the stationary minimap HUD rectangle; no per-frame allocation. */
final class MinimapViewport {
    static final int RES = 128, CROP = 15, SPAN = RES - 2 * CROP;

    private MinimapViewport() {}

    static float sourceStart(double position, int centerBlock, float blocksPerTexel) {
        // Subtract in double before conversion, including near the world border.
        double offset = (position - centerBlock - 0.5) / blocksPerTexel;
        // A teleport can precede the next map update. Never sample outside the cached image.
        return (float) Math.max(0.0, Math.min(RES - SPAN, CROP + offset));
    }
}
