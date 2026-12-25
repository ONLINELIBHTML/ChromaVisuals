package net.developer.chromavisuals.module.assist;

/** Coordinate and time conversions shared by the information readouts. */
final class AssistReadings {
    private AssistReadings() {}

    static long day(long time) { return Math.floorDiv(time, 24000L); }
    static long timeOfDay(long time) { return Math.floorMod(time, 24000L); }
    static int moonPhase(long time) { return (int) Math.floorMod(day(time), 8L); }

    // A portal's destination is a block, not the nearest block centre.
    static long portalBlock(double position, double scale) {
        return (long) Math.floor(position * scale);
    }

    static int durabilityPercent(int remaining, int maximum) {
        if (maximum <= 0) return 0;
        return (int) (100L * Math.clamp(remaining, 0, maximum) / maximum);
    }

    static String cpuReading(double game, double system) {
        if (!(game >= 0 && game <= 1)) return null;
        String pc = system >= 0 && system <= 1 ? Math.round(system * 100) + "%" : "n/a";
        return "CPU: " + Math.round(game * 100) + "% (PC " + pc + ")";
    }
}
