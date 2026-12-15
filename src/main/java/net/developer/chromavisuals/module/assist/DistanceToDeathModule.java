package net.developer.chromavisuals.module.assist;

import net.minecraft.client.Minecraft;

public class DistanceToDeathModule extends AssistModule {

    public DistanceToDeathModule() {
        super("Distance to Death", "Shows the distance to your last death location", false);
    }

    @Override
    public String line() {
        var player = Minecraft.getInstance().player;
        var level = Minecraft.getInstance().level;

        if (player == null || level == null || !DeathTracker.hasDeathPoint()) {
            return "To death: no data";
        }

        if (!level.dimension().identifier().toString().equals(DeathTracker.dimension())) {
            return "To death: other dimension";
        }

        double dist = Math.sqrt(player.distanceToSqr(DeathTracker.x(), DeathTracker.y(), DeathTracker.z()));
        return String.format("To death: %.1f bl.", dist);
    }
}
