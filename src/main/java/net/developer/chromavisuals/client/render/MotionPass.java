package net.developer.chromavisuals.client.render;

import org.joml.Matrix4f;
import org.joml.Quaternionfc;

/** Eligibility for the camera-reprojection pass; no objects allocated per decision. */
enum MotionPass {
    SKIP, STILL, DRAW;

    static MotionPass select(long gapNanos, double dx, double dy, double dz,
                             Quaternionfc rotation, Quaternionfc previousRotation,
                             Matrix4f projection, Matrix4f previousProjection) {
        double distanceSquared = dx * dx + dy * dy + dz * dz;
        if (gapNanos <= 0 || gapNanos >= 250_000_000L || !(distanceSquared < 16.0)) return SKIP;
        // Never approximate a still camera: even FOV/bobbing-only changes can move pixels.
        if (dx == 0 && dy == 0 && dz == 0 && sameRotation(rotation, previousRotation)
                && projection.equals(previousProjection)) return STILL;
        return DRAW;
    }

    private static boolean sameRotation(Quaternionfc a, Quaternionfc b) {
        // Quaternion signs may alternate even when they encode the same orientation.
        return (a.x() == b.x() && a.y() == b.y() && a.z() == b.z() && a.w() == b.w())
                || (a.x() == -b.x() && a.y() == -b.y() && a.z() == -b.z() && a.w() == -b.w());
    }
}
