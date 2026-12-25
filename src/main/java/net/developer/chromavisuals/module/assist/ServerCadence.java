package net.developer.chromavisuals.module.assist;

import java.lang.ref.WeakReference;

/** Estimate from the normal server time-sync heartbeat (20 server ticks), never the interpolated client clock. */
final class ServerCadence {
    private WeakReference<Object> session = new WeakReference<>(null);
    private long entered, previousPacket, lastPoll;
    private boolean hasPacket;
    private double estimate = Double.NaN;

    void reset() { session.clear(); }

    void poll(Object connection, long now, long packet, boolean paused) {
        if (connection == null || session.get() != connection || paused || now - lastPoll > 1_500_000_000L) {
            session = new WeakReference<>(connection);
            entered = now;
            previousPacket = 0;
            hasPacket = false;
            estimate = Double.NaN;
        }
        lastPoll = now;
        if (connection == null || paused || packet == 0 || packet - entered < 0 || now - packet < 0) return;
        if (hasPacket) {
            long delta = packet - previousPacket;
            // A network-thread and main-thread observation of the same packet is not a second heartbeat.
            if (delta < 100_000_000L) return;
            double measured = Math.min(20.0, 20_000_000_000.0 / delta);
            estimate = Double.isFinite(estimate) ? (estimate + measured) * 0.5 : measured;
        }
        previousPacket = packet;
        hasPacket = true;
    }

    double estimate(long now) {
        return hasPacket && now - previousPacket <= 2_500_000_000L ? estimate : Double.NaN;
    }

    double silence(long now) {
        return hasPacket ? Math.max(0L, now - previousPacket) / 1_000_000_000.0 : Double.NaN;
    }
}
