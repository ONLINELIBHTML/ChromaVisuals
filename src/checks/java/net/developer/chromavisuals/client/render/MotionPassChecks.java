package net.developer.chromavisuals.client.render;

import org.joml.Matrix4f;
import org.joml.Quaternionf;

public final class MotionPassChecks {
    public static void main(String[] args) {
        Matrix4f p = new Matrix4f().perspective(1f, 1.6f, 0.05f, 1000f);
        Matrix4f prev = new Matrix4f(p);
        Quaternionf q = new Quaternionf().rotateXYZ(0.2f, 0.3f, 0.4f);
        Quaternionf old = new Quaternionf(q);
        final long frame = 16_000_000;
        for (int i = 0; i < 600; i++)
            assert MotionPass.select(frame, 0, 0, 0, q, old, p, prev) == MotionPass.STILL;
        Quaternionf equivalent = new Quaternionf(-q.x, -q.y, -q.z, -q.w);
        assert MotionPass.select(frame, -0.0, 0, 0, equivalent, old, p, prev) == MotionPass.STILL;
        // Tiny movements are not rounded to static, irrespective of axis.
        for (int axis = 0; axis < 3; axis++)
            assert MotionPass.select(frame, axis == 0 ? 1e-10 : 0, axis == 1 ? -1e-10 : 0,
                    axis == 2 ? 1e-10 : 0, q, old, p, prev) == MotionPass.DRAW;
        assert MotionPass.select(frame, 0, 0, 0, new Quaternionf(q).rotateY(0.01f), old, p, prev) == MotionPass.DRAW;
        // Zoom without camera translation/rotation; projection jitter in a non-FOV component.
        assert MotionPass.select(frame, 0, 0, 0, q, old, new Matrix4f().perspective(0.8f, 1.6f, 0.05f, 1000f), prev) == MotionPass.DRAW;
        assert MotionPass.select(frame, 0, 0, 0, q, old, new Matrix4f(p).m20(0.002f), prev) == MotionPass.DRAW;
        assert MotionPass.select(frame, 3.9999, 0, 0, q, old, p, prev) == MotionPass.DRAW;
        for (double x : new double[]{4, -4, Double.POSITIVE_INFINITY, Double.NaN})
            assert MotionPass.select(frame, x, 0, 0, q, old, p, prev) == MotionPass.SKIP;
        for (long gap : new long[]{-1, 0, 250_000_000, 1_000_000_000})
            assert MotionPass.select(gap, 1, 0, 0, q, old, p, prev) == MotionPass.SKIP;
        assert MotionPass.select(249_999_999, 1, 0, 0, q, old, p, prev) == MotionPass.DRAW;
        System.out.println("MotionPassChecks: stationary, movement, rotation, FOV/jitter and discontinuity paths passed.");
    }
}
