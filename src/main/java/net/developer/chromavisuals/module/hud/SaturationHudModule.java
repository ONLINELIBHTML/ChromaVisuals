package net.developer.chromavisuals.module.hud;

import net.minecraft.client.Minecraft;

public class SaturationHudModule extends BarHudModule {

    public SaturationHudModule() {
        super("Saturation HUD", "Saturation bar (buffer before hunger)", false, 10, 80, 230, 190, 90);
    }

    @Override
    protected float fraction(Minecraft client) {
        float sat = client.player.getFoodData().getSaturationLevel();
        float food = client.player.getFoodData().getFoodLevel();
        return food <= 0 ? 0f : Math.max(0f, Math.min(1f, sat / Math.max(1f, food)));
    }

    @Override
    protected String label(Minecraft client) {
        return String.format(java.util.Locale.ROOT, "%.1f", client.player.getFoodData().getSaturationLevel());
    }

    @Override
    protected String iconName() {
        return "saturation";
    }

    @Override
    protected int defaultIconColor() {
        return 0xFFC850;
    }
}
