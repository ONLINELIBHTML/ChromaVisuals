package net.developer.chromavisuals.module.assist;

import net.minecraft.client.Minecraft;

public class RegionCoordinatesModule extends AssistModule {

    public RegionCoordinatesModule() {
        super("Region Coordinates", "Shows the .mca region coordinates", false);
    }

    @Override
    public String line() {
        var player = Minecraft.getInstance().player;
        if (player == null) {
            return null;
        }

        int rx = ((int) Math.floor(player.getX())) >> 9;
        int rz = ((int) Math.floor(player.getZ())) >> 9;

        return String.format("Region: r.%d.%d", rx, rz);
    }
}
