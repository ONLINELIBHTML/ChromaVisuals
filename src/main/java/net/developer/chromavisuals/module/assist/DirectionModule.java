package net.developer.chromavisuals.module.assist;

import net.minecraft.client.Minecraft;

public class DirectionModule extends AssistModule {

    public DirectionModule() {
        super("Direction", "Shows which compass direction you are facing", true);
    }

    @Override
    public String line() {
        var player = Minecraft.getInstance().player;
        if (player == null) {
            return null;
        }

        float yaw = player.getYRot() % 360.0f;
        if (yaw < 0) {
            yaw += 360.0f;
        }

        String[] names = {"South", "Southwest", "West", "Northwest", "North", "Northeast", "East", "Southeast"};
        int index = Math.round(yaw / 45.0f) & 7;

        return "Facing: " + names[index] + String.format(" (%.0f°)", yaw);
    }
}
