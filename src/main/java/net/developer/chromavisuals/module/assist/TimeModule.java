package net.developer.chromavisuals.module.assist;

import net.minecraft.client.Minecraft;

public class TimeModule extends AssistModule {

    public TimeModule() {
        super("Time of Day", "In-game time as a clock", false);
    }

    @Override
    public String line() {
        var level = Minecraft.getInstance().level;

        if (level == null) {
            return null;
        }

        long dayTime = Math.floorMod(level.getDefaultClockTime(), 24000L);
        // 0 тиков = 06:00
        long totalMinutes = ((dayTime + 6000L) % 24000L) * 24L * 60L / 24000L;

        return String.format("Time: %02d:%02d", (totalMinutes / 60) % 24, totalMinutes % 60);
    }
}