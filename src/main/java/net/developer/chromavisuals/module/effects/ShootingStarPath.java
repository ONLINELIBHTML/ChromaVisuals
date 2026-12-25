package net.developer.chromavisuals.module.effects;

/** Geometry of one meteor, excluding invalid/zero-length trails before normalizing. */
final class ShootingStarPath {
    static final float LIFETIME = 1.1f;
    private static final float RADIUS = 70f;
    record Point(float x, float y, float z) {}
    record Trail(Point head, Point tail, Point side, float fade) {}

    static Trail sample(float sx, float sy, float sz, float dx, float dy, float dz, float age) {
        if (!(age > 0 && age < LIFETIME)) return null;
        float head = Math.min(1f, age / 0.7f) * 0.35f;
        float tail = Math.max(0f, head - 0.18f);
        Point h = at(sx, sy, sz, dx, dy, dz, head);
        Point t = at(sx, sy, sz, dx, dy, dz, tail);
        if (h == null || t == null) return null;
        float vx = h.x - t.x, vy = h.y - t.y, vz = h.z - t.z;
        float cx = vy * h.z - vz * h.y, cy = vz * h.x - vx * h.z, cz = vx * h.y - vy * h.x;
        float squared = cx * cx + cy * cy + cz * cz;
        if (!(squared > 1e-8f) || !Float.isFinite(squared)) return null;
        float scale = 0.35f / (float)Math.sqrt(squared);
        float fade = age < 0.7f ? 1f : Math.max(0f, 1f - (age - 0.7f) / 0.4f);
        return new Trail(h, t, new Point(cx * scale, cy * scale, cz * scale), fade);
    }

    private static Point at(float sx, float sy, float sz, float dx, float dy, float dz, float k) {
        float x = sx + dx * k, y = sy + dy * k, z = sz + dz * k;
        float squared = x * x + y * y + z * z;
        if (!(squared > 1e-8f) || !Float.isFinite(squared)) return null;
        float r = RADIUS / (float)Math.sqrt(squared);
        return new Point(x * r, y * r, z * r);
    }
}
