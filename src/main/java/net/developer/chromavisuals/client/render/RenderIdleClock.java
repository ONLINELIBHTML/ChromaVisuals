package net.developer.chromavisuals.client.render;

/** Owner-thread-only idle lease for a reusable native render allocator. */
final class RenderIdleClock {
    // Keep briefly between bursts: avoid allocation/free churn during intermittent effects.
    static final long RETAIN_NANOS = 2_000_000_000L;
    private boolean used;
    private long lastUse;

    void used(long now) {
        used = true;
        lastUse = now;
    }

    boolean expired(long now) {
        return used && now - lastUse >= RETAIN_NANOS;
    }

    void clear() {
        used = false;
    }
}
