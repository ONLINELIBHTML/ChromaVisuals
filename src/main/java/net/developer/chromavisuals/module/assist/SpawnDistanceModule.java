package net.developer.chromavisuals.module.assist;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;

public class SpawnDistanceModule extends AssistModule {

    public SpawnDistanceModule() {
        super("Distance to Spawn", "Distance to world spawn", false);
    }

    @Override
    public String line() {
        var player = Minecraft.getInstance().player;
        var level = Minecraft.getInstance().level;

        if (player == null || level == null) {
            return null;
        }

        var respawn = level.getLevelData().getRespawnData();
        if (!level.dimension().equals(respawn.dimension())) return "To spawn: other dimension";
        BlockPos spawn = respawn.pos();

        double dist = Math.sqrt(player.distanceToSqr(spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5));

        return String.format("To spawn: %.1f bl.", dist);
    }
}