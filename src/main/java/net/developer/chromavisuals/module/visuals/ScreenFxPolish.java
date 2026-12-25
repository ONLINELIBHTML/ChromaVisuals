package net.developer.chromavisuals.module.visuals;

import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import java.util.function.IntBinaryOperator;

/** Time and inexpensive drawing helpers for screen-only overlays, not post-processing passes. */
final class ScreenFxPolish {
    private ScreenFxPolish() {}

    static int tier() { return Math.max(0, Math.min(2, NeonStudioModule.detailLevel())); }

    static float clamp(float value) { return Math.max(0, Math.min(1, value)); }

    static float smooth(float value) {
        float t = clamp(value);
        return t * t * (3 - 2 * t);
    }

    static float approach(float current, float target, float seconds, float rate) {
        return current + (target - current) * (1 - (float)Math.exp(-rate * seconds));
    }

    static final class Clock {
        private long previous;
        private boolean started;
        float step(long now) {
            float dt = started ? Math.max(0, Math.min(0.25f, (now - previous) / 1e9f)) : 1 / 60f;
            previous = now;
            started = true;
            return dt;
        }
        void clear() { started = false; }
    }

    /** A single smooth rise/fall measured in real seconds rather than rendered frames. */
    static final class Pulse {
        private final float attack, hold, duration;
        private long birth;
        private float start, peak;
        private boolean active;

        Pulse(float attack, float hold, float duration) {
            this.attack = attack;
            this.hold = hold;
            this.duration = duration;
        }

        void fire(long now, float strength) {
            start = value(now);
            peak = Math.max(start, clamp(strength));
            birth = now;
            active = true;
        }

        float value(long now) {
            if (!active) return 0;
            float age = (now - birth) / 1e9f;
            if (age < 0 || age >= duration) {
                clear();
                return 0;
            }
            if (age < attack) return start + (peak - start) * smooth(age / attack);
            if (age < attack + hold) return peak;
            return peak * (1 - smooth((age - attack - hold) / (duration - attack - hold)));
        }

        void clear() { active = false; start = peak = 0; }
    }

    /** Four gradient rectangles regardless of output resolution; overlapping corners read naturally. */
    static void edges(GuiGraphicsExtractor g, int width, int height, int band, int color, float alpha) {
        if (width <= 0 || height <= 0 || band <= 0 || alpha <= 0) return;
        int outer = UiTheme.withAlpha(color, alpha);
        int inner = outer & 0xFFFFFF;
        if ((outer >>> 24) == 0) return;
        int b = Math.min(band, Math.min(width, height) / 2);
        if (b <= 0) return;
        g.fillGradient(0, 0, width, b, outer, inner);
        g.fillGradient(0, height - b, width, height, inner, outer);
        sides(g, width, height, b, color, alpha);
    }

    /** Rotate the GUI's vertical gradient primitive to draw true horizontal fades. */
    static void sides(GuiGraphicsExtractor g, int width, int height, int band, int color, float alpha) {
        int b = Math.min(band, width / 2);
        if (width <= 0 || height <= 0 || b <= 0 || alpha <= 0) return;
        int outer = UiTheme.withAlpha(color, alpha), inner = outer & 0xFFFFFF;
        if ((outer >>> 24) == 0) return;
        var pose = g.pose();
        pose.pushMatrix();
        try {
            pose.translate(0, height);
            pose.rotate(-(float)Math.PI / 2);
            g.fillGradient(0, 0, height, b, outer, inner);
        } finally {
            pose.popMatrix();
        }
        pose.pushMatrix();
        try {
            pose.translate(width, 0);
            pose.rotate((float)Math.PI / 2);
            g.fillGradient(0, 0, height, b, outer, inner);
        } finally {
            pose.popMatrix();
        }
    }

    /** A long gradient streak is one or two rotated rectangles, not a trail of dozens of pixels. */
    static void streak(GuiGraphicsExtractor g, float x, float y, float angle, float length,
                       float width, int color, boolean glow) {
        if (length < 1 || width <= 0 || (color >>> 24) == 0) return;
        int clear = color & 0xFFFFFF;
        var pose = g.pose();
        pose.pushMatrix();
        try {
            pose.translate(x, y);
            pose.rotate(angle - (float)Math.PI / 2);
            pose.scale(width / 16f, length / 64f);
            if (glow) g.fillGradient(-15, 0, 15, 64, clear, UiTheme.withAlpha(color, 0.28f));
            g.fillGradient(-8, 0, 8, 64, clear, color);
        } finally {
            pose.popMatrix();
        }
    }

    /** Small, deterministic masks are uploaded once and reused as normal HUD blits. */
    static DynamicTexture mask(Identifier id, int width, int height, IntBinaryOperator pixel) {
        DynamicTexture texture = new DynamicTexture(() -> "ChromaVisuals " + id, width, height, false);
        var image = texture.getPixels();
        if (image == null) {
            texture.close();
            return null;
        }
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) image.setPixel(x, y, pixel.applyAsInt(x, y));
        }
        Minecraft.getInstance().getTextureManager().register(id, texture);
        texture.upload();
        return texture;
    }

    static long mix(long x) {
        x = (x ^ (x >>> 30)) * 0xbf58476d1ce4e5b9L;
        x = (x ^ (x >>> 27)) * 0x94d049bb133111ebL;
        return x ^ (x >>> 31);
    }
}
