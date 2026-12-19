package net.developer.chromavisuals.module.hud;

import net.minecraft.client.Minecraft;

public class AirHudModule extends BarHudModule {

    public AirHudModule() {
        super("Air HUD", "Air bar while underwater", false, 10, 90, 90, 180, 230);
    }

    @Override
    protected float fraction(Minecraft client) {
        int max = client.player.getMaxAirSupply();
        return max <= 0 ? 0f : client.player.getAirSupply() / (float) max;
    }

    @Override
    protected String label(Minecraft client) {
        boolean underwater = client.player.getAirSupply() < client.player.getMaxAirSupply();
        return underwater ? (client.player.getAirSupply() / 20) + " s" : null;
    }

    @Override
    public void renderHud(net.minecraft.client.gui.GuiGraphicsExtractor graphics, net.minecraft.client.DeltaTracker deltaTracker) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) {
            return;
        }

        // Показываем только когда игрок реально теряет воздух - не занимаем HUD на суше.
        if (client.player.getAirSupply() >= client.player.getMaxAirSupply()) {
            return;
        }

        super.renderHud(graphics, deltaTracker);
    }

    @Override
    protected String iconName() {
        return "air";
    }

    @Override
    protected int defaultIconColor() {
        return 0x5AB4F5;
    }
}
