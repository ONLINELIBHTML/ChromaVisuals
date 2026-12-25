package net.developer.chromavisuals.module.assist;

/** Headless regressions for readouts and world switching; does not require an OpenGL client. */
public final class AssistChecks {
    private static int count;
    private static void check(boolean ok, String name) {
        if (!ok) throw new AssertionError(name);
        count++;
    }

    public static void main(String[] args) {
        check(AssistReadings.portalBlock(-0.2, 0.125) == -1, "west of zero");
        check(AssistReadings.portalBlock(7.999, 0.125) == 0, "before chunk-scale boundary");
        check(AssistReadings.portalBlock(-8.001, 0.125) == -2, "west of negative boundary");
        check(AssistReadings.portalBlock(8, 0.125) == 1, "exact portal boundary");
        check(AssistReadings.portalBlock(1.99, 8) == 15, "nether to overworld");
        check(AssistReadings.durabilityPercent(2_000_000_000, 2_000_000_000) == 100, "large max damage");
        check(AssistReadings.durabilityPercent(1_000_000_000, 2_000_000_000) == 50, "large half");
        check(AssistReadings.durabilityPercent(5, 0) == 0, "no maximum");
        check(AssistReadings.durabilityPercent(-1, 10) == 0, "invalid remainder");
        check(AssistReadings.durabilityPercent(11, 10) == 100, "clamped remainder");
        check(AssistReadings.moonPhase(0) == 0, "initial moon");
        check(AssistReadings.moonPhase(-1) == 7, "previous day's moon");
        check(AssistReadings.moonPhase(-24000) == 7, "negative cycle");
        check(AssistReadings.moonPhase(8 * 24000L) == 0, "cycle wraps");
        check(AssistReadings.day(-1) == -1 && AssistReadings.timeOfDay(-1) == 23999, "negative clock");
        check(AssistReadings.cpuReading(-1, 0.2) == null, "no process sample");
        check(AssistReadings.cpuReading(Double.NaN, 1) == null, "NaN CPU");
        check("CPU: 25% (PC n/a)".equals(AssistReadings.cpuReading(.25, -1)), "unsupported system sample");
        check("CPU: 25% (PC 100%)".equals(AssistReadings.cpuReading(.25, 1)), "available samples");

        Object a = new Object(), b = new Object();
        DeathMemory memory = new DeathMemory();
        check(memory.current(null) == null && memory.current(a) == null, "no spawn-origin marker");
        check(memory.observe(a, "overworld", 20, 1, 2, 3) == null, "alive");
        var p = memory.observe(a, "nether", 0, -5, 60, 9);
        check(p != null && p.x() == -5 && p.y() == 60 && p.z() == 9 && p.dimension().equals("nether"), "actual death frame");
        check(memory.observe(a, "nether", 0, -4, 60, 9) == null, "no duplicate waypoint");
        check(memory.current(a) == p, "death available in same connection");
        check(memory.current(b) == null && memory.current(null) == null, "no cross-server leak before tick");
        check(memory.observe(b, "overworld", 0, Double.NaN, 0, 2) == null, "non-finite death ignored");
        var fresh = memory.observe(b, "overworld", 0, 10, 64, 20);
        check(fresh != null && fresh.x() == 10 && memory.current(b) == fresh, "first seen dead gets real coordinates");
        memory.observe(b, "overworld", 20, 2, 3, 4);
        check(memory.observe(b, "overworld", 0, 3, 4, 5) != null, "subsequent death recorded");
        memory.observe(null, null, Float.NaN, 0, 0, 0);
        check(memory.current(b) == null, "disconnect clears state");
        ServerCadence cadence = new ServerCadence();
        long t = 10_000_000_000L, second = 1_000_000_000L;
        cadence.poll(a, t, t - second, false);
        check(Double.isNaN(cadence.estimate(t)) && Double.isNaN(cadence.silence(t)), "old server packet ignored");
        cadence.poll(a, t + second, t + second, false);
        check(Double.isNaN(cadence.estimate(t + second)), "one heartbeat is insufficient");
        cadence.poll(a, t + 2 * second, t + 2 * second, false);
        check(cadence.estimate(t + 2 * second) == 20, "regular server heartbeat");
        cadence.poll(a, t + 3 * second, t + 2 * second, false);
        cadence.poll(a, t + 4 * second, t + 4 * second, false);
        check(cadence.estimate(t + 4 * second) == 15, "slow heartbeat affects estimate");
        check(Double.isNaN(cadence.estimate(t + 7 * second)), "no stale rate while stalled");
        check(cadence.silence(t + 7 * second) == 3, "silence measures real seconds");
        cadence.poll(b, t + 5 * second, t + 4 * second, false);
        check(Double.isNaN(cadence.silence(t + 5 * second)), "joining does not report old server lag");
        cadence.poll(b, t + 6 * second, t + 6 * second, true);
        check(Double.isNaN(cadence.silence(t + 6 * second)), "pause invalidates baseline");
        cadence.reset();
        cadence.poll(b, t + 9 * second, t + 7 * second, false);
        check(Double.isNaN(cadence.silence(t + 9 * second)), "toggling does not report disabled interval");
        System.out.println("AssistChecks: PASS (" + count + " assertions)");
    }
}
