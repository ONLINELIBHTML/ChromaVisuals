package net.developer.chromavisuals.client.render;

public final class LayerGuardChecks {
    private static final long S = 1_000_000_000L;

    public static void main(String[] args) {
        // Also cross nanoTime's signed boundary: differences, not absolute timestamps, matter.
        long start = Long.MAX_VALUE - S/2;
        int[] attempts = {0}, reports = {0}, healthyFrames = {0};
        boolean[] broken = {true};
        RuntimeException fault = new IllegalStateException("synthetic render failure");
        LayerGuard<Object> guarded = new LayerGuard<>(frame -> {
            attempts[0]++;
            if (broken[0]) throw fault;
        }, (error, seconds) -> {
            assert error == fault;
            assert seconds == (reports[0] == 0 ? 1 : 8);
            reports[0]++;
        });
        LayerGuard<Object> other = new LayerGuard<>(frame -> healthyFrames[0]++, (e, d) -> {
            throw new AssertionError(e);
        });
        // Retry at seconds 0, 1, 3, 7, 15, 23 and 31; 60 frames per second.
        for (int tick = 0; tick <= 31 * 60; tick++) {
            long now = start + (tick * S)/60;
            guarded.render(null, now);
            other.render(null, now);
        }
        assert attempts[0] == 7 && reports[0] == 2;
        assert healthyFrames[0] == 31 * 60 + 1;
        broken[0] = false;
        guarded.render(null, start + 39*S - 1);
        assert attempts[0] == 7;
        guarded.render(null, start + 39*S);
        guarded.render(null, start + 39*S + 1);
        assert attempts[0] == 9;
        // Failure after recovery starts with one second again, without logging every flicker.
        broken[0] = true;
        guarded.render(null, start + 40*S);
        guarded.render(null, start + 41*S - 1);
        assert attempts[0] == 10;
        guarded.render(null, start + 41*S);
        assert attempts[0] == 11 && reports[0] == 2;
        // Never swallow VM errors or assertions.
        AssertionError fatal = new AssertionError();
        try {
            new LayerGuard<Object>(frame -> { throw fatal; }, (e, d) -> {}).render(null, 0);
        } catch (AssertionError err) {
            if (err == fatal) return;
            throw err;
        }
        throw new AssertionError("Error was swallowed");
    }
}
