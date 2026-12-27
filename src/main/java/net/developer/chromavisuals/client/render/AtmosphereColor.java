package net.developer.chromavisuals.client.render;

/** Tiny CPU-side color operations for sky stops and fog. Inputs use straight ARGB channels. */
public final class AtmosphereColor {
    private AtmosphereColor() {}

    /** Tint RGB, retaining the original sky render state's alpha and exact endpoints. */
    public static int tint(int input, int tint, int alpha) {
        if (alpha == 0) return input;
        if (alpha == 255) return (input & 0xff000000) | (tint & 0xffffff);
        return (input & 0xff000000) | rgb(input, tint, alpha / 255f);
    }

    /** Preserve vanilla's floating-point color (not an 8-bit approximation) and full-opacity behavior. */
    public static float tintChannel(float base, int channel, int alpha) {
        float target = channel / 255f;
        if (alpha == 255) return target;
        if (alpha == 0) return base;
        return base + (target - base) * (alpha / 255f);
    }

    /** Interpolate in premultiplied space, then return a straight-ARGB stop for the vertex buffer. */
    public static int gradient(int from, int to, float amount) {
        if (amount <= 0f) return from;
        if (amount >= 1f) return to;
        int a = from >>> 24, b = to >>> 24;
        if (a == b) return a == 0 ? 0 : (a << 24) | rgb(from, to, amount);
        float alpha = a + (b - a) * amount;
        if (a == 0) return (Math.round(alpha) << 24) | (to & 0xffffff);
        if (b == 0) return (Math.round(alpha) << 24) | (from & 0xffffff);
        return (Math.round(alpha) << 24) | rgb(from, to, b * amount / alpha);
    }

    private static int rgb(int from, int to, float t) {
        return (mixed(from >>> 16, to >>> 16, t) << 16)
                | (mixed(from >>> 8, to >>> 8, t) << 8) | mixed(from, to, t);
    }

    private static int mixed(int a, int b, float t) {
        a &= 255;
        b &= 255;
        return Math.round(a + (b - a) * t);
    }
}
