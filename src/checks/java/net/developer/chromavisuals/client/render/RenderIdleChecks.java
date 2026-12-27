package net.developer.chromavisuals.client.render;

public final class RenderIdleChecks {
    private static final long RETAIN = RenderIdleClock.RETAIN_NANOS;

    private static void check(boolean ok,String why) {
        if (!ok) throw new AssertionError(why);
    }
    public static void main(String[] args) {
        var idle = new RenderIdleClock();
        for(long now : new long[]{Long.MIN_VALUE, 0, RETAIN, Long.MAX_VALUE})
            check(!idle.expired(now),"never allocated must remain idle");
        idle.used(0); // zero is a perfectly valid nanoTime origin
        check(!idle.expired(RETAIN-1),"released too early");
        check(idle.expired(RETAIN),"expired at exact boundary");
        idle.used(RETAIN-1); // a new burst extends the lease
        check(!idle.expired(RETAIN),"burst didn't renew");
        check(idle.expired(2*RETAIN-1),"expiration not renewed");
        idle.clear(); // done on discard, failure, or world teardown
        check(!idle.expired(4*RETAIN),"expired inactive buffer");
        long nearWrap=Long.MAX_VALUE-RETAIN/2;
        idle.used(nearWrap);
        check(!idle.expired(nearWrap+RETAIN-1),"nanoTime wrap premature");
        check(idle.expired(nearWrap+RETAIN),"nanoTime wrap missed");
        // Reusing a buffer each pass through a continuous animation never frees it.
        for(long now=0; now<RETAIN*10; now+=8_000_000) {
            idle.used(now);
            check(!idle.expired(now+8_000_000),"repeated active frame retired");
        }
        System.out.println("RenderIdleChecks: exact timeout, renew, reset, wrap and continuous render passed.");
    }
}
