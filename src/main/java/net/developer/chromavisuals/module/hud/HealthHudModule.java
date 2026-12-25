package net.developer.chromavisuals.module.hud;

import net.minecraft.client.Minecraft;

public class HealthHudModule extends BarHudModule {

    final net.developer.chromavisuals.api.module.BooleanSetting hearts = register(
            new net.developer.chromavisuals.api.module.BooleanSetting("Hearts","Show animated hearts instead of a bar",false));

    public HealthHudModule() {
        super("Health HUD", "Health bar", false, 10, 50, 220, 60, 60);
    }

    @Override
    protected float fraction(Minecraft client) {
        return client.player.getHealth() / client.player.getMaxHealth();
    }

    @Override
    protected String label(Minecraft client) {
        return Math.round(client.player.getHealth()) + "/" + Math.round(client.player.getMaxHealth());
    }

    @Override
    protected String iconName() {
        return "health";
    }

    @Override
    protected int defaultIconColor() {
        return 0xFF5A69;
    }
}
