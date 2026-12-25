package net.developer.chromavisuals.module.assist;

import java.lang.ref.WeakReference;

/** A death belongs to its connection, not just to a dimension ID shared by many worlds. */
final class DeathMemory {
    record Point(double x, double y, double z, String dimension) {}

    private WeakReference<Object> session = new WeakReference<>(null);
    private boolean wasDead;
    private Point last;

    Point current(Object connection) {
        return connection != null && session.get() == connection ? last : null;
    }

    Point observe(Object connection, String dimension, float health, double x, double y, double z) {
        if (connection == null || session.get() != connection) {
            session = new WeakReference<>(connection);
            wasDead = false;
            last = null;
        }
        if (connection == null || dimension == null || !Float.isFinite(health)) return null;
        if (health > 0) {
            wasDead = false;
            return null;
        }
        if (wasDead || !Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) return null;
        wasDead = true;
        last = new Point(x, y, z, dimension);
        return last;
    }
}
