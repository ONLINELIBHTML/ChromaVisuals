package net.developer.chromavisuals.module.hud;

import net.minecraft.client.Minecraft;

public class ArmorHudModule extends BarHudModule {

    public ArmorHudModule() {
        super("Armor HUD", "Armor bar", false, 10, 60, 150, 150, 160);
    }

    @Override
    protected float fraction(Minecraft client) {
        return client.player.getArmorValue() / 20.0f;
    }

    @Override
    protected String label(Minecraft client) {
        return client.player.getArmorValue() + "/20";
    }

    @Override
    protected String iconName() {
        return "armor";
    }

    @Override
    protected int defaultIconColor() {
        return 0xAAB9D7;
    }
}
