package net.developer.chromavisuals.module.effects;

import java.util.ArrayDeque;

/** Bounded history for a single player. All positions and times are in world space. */
final class TrailHistory {
    static final int MAX_POINTS = 96;
    private static final int MAX_INTERPOLATED = 6;
    private static final double TELEPORT_SQUARED = 36;

    record Point(double x, double y, double z, long at) {
        double distanceSquared(double ox, double oy, double oz) {
            double dx = x - ox, dy = y - oy, dz = z - oz;
            return dx * dx + dy * dy + dz * dz;
        }
    }

    private final ArrayDeque<Point> points = new ArrayDeque<>();
    private Point head;

    static int pointLimit(int tier, boolean local) {
        if (local) return switch (tier) { case 0 -> 32; case 1 -> 64; default -> MAX_POINTS; };
        return switch (tier) { case 0 -> 16; case 1 -> 24; default -> 32; };
    }

    static int otherSlots(int tier) {
        return switch (tier) { case 0 -> 2; case 1 -> 5; default -> 11; };
    }

    void clear() {
        points.clear();
        head = null;
    }

    void sample(double x, double y, double z, long now, long life, int limit, double spacing) {
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) {
            clear();
            return;
        }
        limit = Math.max(2, Math.min(MAX_POINTS, limit));
        life = Math.max(1, life);
        spacing = Math.max(0.01, spacing);
        if (head != null && (now < head.at || now - head.at > life
                || head.distanceSquared(x, y, z) > TELEPORT_SQUARED)) {
            clear();
        }
        while (!points.isEmpty() && now - points.peekFirst().at > life) points.removeFirst();
        if (points.isEmpty()) {
            if (head != null) points.addLast(head);
            else {
                head = new Point(x, y, z, now);
                points.addLast(head);
            }
        }

        Point previous = head;
        double moved = previous.distanceSquared(x, y, z);
        if (moved >= 1.0e-6) {
            head = new Point(x, y, z, now);
        }

        Point anchor = points.peekLast();
        double d2 = anchor.distanceSquared(head.x, head.y, head.z);
        if (d2 > TELEPORT_SQUARED) {
            points.clear();
            points.addLast(head);
        } else if (d2 >= spacing * spacing) {
            // Interpolate a bounded number of samples rather than stretching a huge quad at low FPS.
            int steps = Math.max(1, Math.min(MAX_INTERPOLATED, (int)(Math.sqrt(d2) / spacing)));
            for (int i = 1; i < steps; i++) {
                double t = (double)i / steps;
                points.addLast(new Point(anchor.x + (head.x - anchor.x) * t,
                        anchor.y + (head.y - anchor.y) * t, anchor.z + (head.z - anchor.z) * t,
                        anchor.at + Math.round((head.at - anchor.at) * t)));
            }
            points.addLast(head);
        }

        // Keep one slot for the latest interpolated render position if it has not met the spacing.
        int savedLimit = limit - (head != points.peekLast() ? 1 : 0);
        while (points.size() > savedLimit) points.removeFirst();
    }

    int snapshot(Point[] out) {
        int count = 0;
        for (Point p : points) out[count++] = p;
        if (head != null && head != points.peekLast()) out[count++] = head;
        return count;
    }
}
