package net.developer.chromavisuals.module.hud;

import net.minecraft.client.Minecraft;

public class HungerHudModule extends BarHudModule {

    public HungerHudModule() {
        super("Hunger HUD", "Hunger bar", false, 10, 70, 210, 160, 60);
    }

    @Override
    protected float fraction(Minecraft client) {
        return client.player.getFoodData().getFoodLevel() / 20.0f;
    }

    @Override
    protected String label(Minecraft client) {
        return client.player.getFoodData().getFoodLevel() + "/20";
    }

    @Override
    protected String iconName() {
        return "hunger";
    }

    @Override
    protected int defaultIconColor() {
        return 0xD2733C;
    }
}
