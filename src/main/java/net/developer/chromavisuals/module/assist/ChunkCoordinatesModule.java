package net.developer.chromavisuals.module.assist;

import net.minecraft.client.Minecraft;

public class ChunkCoordinatesModule extends AssistModule {

    public ChunkCoordinatesModule() {
        super("Chunk Coordinates", "Shows the current chunk coordinates", false);
    }

    @Override
    public String line() {
        var player = Minecraft.getInstance().player;
        if (player == null) {
            return null;
        }

        int cx = ((int) Math.floor(player.getX())) >> 4;
        int cz = ((int) Math.floor(player.getZ())) >> 4;
        int localX = ((int) Math.floor(player.getX())) & 15;
        int localZ = ((int) Math.floor(player.getZ())) & 15;

        return String.format("Chunk: %d, %d (in chunk %d, %d)", cx, cz, localX, localZ);
    }
}
