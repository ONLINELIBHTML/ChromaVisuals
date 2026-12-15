package net.developer.chromavisuals.module.hud;

import net.minecraft.client.Minecraft;

public class XpHudModule extends BarHudModule {

    public XpHudModule() {
        super("XP HUD", "Experience bar and level", false, 10, 100, 120, 230, 90);
    }

    @Override
    protected float fraction(Minecraft client) {
        return client.player.experienceProgress;
    }

    @Override
    protected String label(Minecraft client) {
        return "Lv. " + client.player.experienceLevel;
    }

    @Override
    protected String iconName() {
        return "xp";
    }

    @Override
    protected int defaultIconColor() {
        return 0x82E650;
    }
}
