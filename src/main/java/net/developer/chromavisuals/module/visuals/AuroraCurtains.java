package net.developer.chromavisuals.module.visuals;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.developer.chromavisuals.client.render.AtmosphereColor;
import net.minecraft.util.ARGB;

/** Layered, folded light curtains with soft lower and upper edges. All scratch storage is reused. */
final class AuroraCurtains {
    private static final double TAU = 2 * Math.PI;
    private static final int ROWS = 4, MAX_SEGMENTS = 36;
    private static final Sample[][] PATHS = {path(16), path(24), path(MAX_SEGMENTS)};

    private record Sample(float u, float dx, float dz, float edge) {}

    private final float[] x = new float[(MAX_SEGMENTS + 1) * ROWS];
    private final float[] y = new float[x.length];
    private final float[] z = new float[x.length];
    private final int[] colors = new int[x.length];

    private static Sample[] path(int segments) {
        Sample[] result = new Sample[segments + 1];
        for (int i = 0; i <= segments; i++) {
            float u = i / (float)segments;
            double angle = Math.PI * (0.12 + 0.76 * u);
            float fade = (float)Math.sin(Math.PI * u);
            result[i] = new Sample(u, (float)Math.cos(angle), -(float)Math.sin(angle),
                    fade * fade * (3 - 2 * fade));
        }
        return result;
    }

    void render(VertexConsumer vc, PoseStack.Pose pose, float radius, float strength,
                float phase, int lower, int upper, int tier) {
        if (strength <= 0.005f) return;
        Sample[] path = PATHS[tier];
        int bands = 1 + tier;
        // Interpolate stop opacity independently from the existing geometric fades.
        // Weight the RGB as premultiplied colors: a transparent stop must never leak its hue.
        float lowerOpacity = ARGB.alpha(lower) / 255f;
        int mid = AtmosphereColor.gradient(lower, upper, 0.81f);
        float midOpacity = ARGB.alpha(mid) / 255f;
        int core = lowerOpacity == 0 ? mid : UiTheme.lerpColor(lower, 0xFFFFFFFF, 0.12f);
        int foot = lowerOpacity == 0 ? mid : lower;
        int tip = ARGB.alpha(upper) == 0 ? mid : upper;
        for (int band = 0; band < bands; band++) {
            float offset = band * 2.13f;
            float dist = radius * (0.76f + 0.085f * band);
            float intensity = strength / (1 + 0.54f * band);

            // Sample each knot once, rather than evaluating both ends of every segment.
            for (int i = 0; i < path.length; i++) {
                Sample s = path[i];
                float angle = s.u * (float)TAU;
                float fold = 0.065f * (float)Math.sin(2 * angle - 3 * phase + offset)
                        + 0.055f * (float)Math.sin(5 * angle + 6 * phase + offset);
                float base = dist * (0.27f + 0.05f * (float)Math.sin(angle + 2 * phase + offset)
                        + 0.025f * (float)Math.sin(3 * angle - 3 * phase));
                float height = dist * (0.30f + 0.18f * (0.5f + 0.5f *
                        (float)Math.sin(2 * angle - 4 * phase + offset)));
                float streak = 0.64f + 0.22f * (float)Math.sin((6 + 3 * tier) * angle + 8 * phase + offset)
                        + 0.14f * (float)Math.sin(3 * angle - 5 * phase);
                float alpha = intensity * s.edge * streak;

                // The surface leans away from its bright lower edge, and its folds soften as it rises.
                knot(i, 0, s, dist * (1.035f + fold), base - height * 0.13f, ARGB.color(0, foot));
                knot(i, 1, s, dist * (1 + fold), base, ARGB.color(Math.round(252 * alpha * lowerOpacity), core));
                knot(i, 2, s, dist * (0.955f + fold * 0.85f), base + height * 0.44f,
                        ARGB.color(Math.round(158 * alpha * midOpacity), mid));
                knot(i, 3, s, dist * (0.9f + fold * 0.6f), base + height, ARGB.color(0, tip));
            }
            for (int i = 0; i + 1 < path.length; i++) {
                for (int row = 0; row + 1 < ROWS; row++) {
                    int a = i * ROWS + row, b = a + ROWS;
                    vertex(vc, pose, a);
                    vertex(vc, pose, b);
                    vertex(vc, pose, b + 1);
                    vertex(vc, pose, a + 1);
                }
            }
        }
    }

    private void knot(int index, int row, Sample s, float radius, float height, int color) {
        int i = index * ROWS + row;
        x[i] = radius * s.dx;
        y[i] = height;
        z[i] = radius * s.dz;
        colors[i] = color;
    }

    private void vertex(VertexConsumer vc, PoseStack.Pose pose, int i) {
        vc.addVertex(pose, x[i], y[i], z[i]).setColor(colors[i]);
    }
}
