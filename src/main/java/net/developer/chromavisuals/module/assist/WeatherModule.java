package net.developer.chromavisuals.module.assist;

import net.minecraft.client.Minecraft;

public class WeatherModule extends AssistModule {

    public WeatherModule() {
        super("Weather", "Shows the current weather", false);
    }

    @Override
    public String line() {
        var level = Minecraft.getInstance().level;
        if (level == null) {
            return null;
        }

        String weather;
        if (level.isThundering()) {
            weather = "Thunderstorm";
        } else if (level.isRaining()) {
            weather = "Rain";
        } else {
            weather = "Clear";
        }

        return "Weather: " + weather;
    }
}
