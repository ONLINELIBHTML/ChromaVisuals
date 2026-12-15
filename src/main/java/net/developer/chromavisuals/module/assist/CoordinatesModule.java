package net.developer.chromavisuals.module.assist;

import net.minecraft.client.Minecraft;

public class CoordinatesModule extends AssistModule {

    public CoordinatesModule() {
        super("Coordinates", "Shows the player's XYZ", true);
    }

    @Override
    public String line() {
        var player = Minecraft.getInstance().player;
        if (player == null) {
            return null;
        }

        return String.format("XYZ: %.1f, %.1f, %.1f", player.getX(), player.getY(), player.getZ());
    }
}
