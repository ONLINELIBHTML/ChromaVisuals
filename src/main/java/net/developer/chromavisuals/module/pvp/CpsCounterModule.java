package net.developer.chromavisuals.module.pvp;

import net.developer.chromavisuals.client.HudStyle;

import net.developer.chromavisuals.client.ModFont;
import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ColorSetting;
import net.developer.chromavisuals.api.module.HudDraggable;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public class CpsCounterModule extends Module implements HudDraggable {

    private final NumberSetting x = register(new NumberSetting("X", "Horizontal position", 0, 4000, 1, 250, " px"));
    private final NumberSetting y = register(new NumberSetting("Y", "Vertical position", 0, 4000, 1, 100, " px"));
    private final ColorSetting color = register(new ColorSetting("Color", "Text Color", 216, 180, 254, 255).hud());

    public CpsCounterModule() {
        super("CPS Counter", "Your clicks per second (drag it with the mouse in open chat)", Category.PVP, true);
        // Позиция меняется перетаскиванием в чате, поэтому в настройках она не нужна
        this.x.setVisible(false);
        this.y.setVisible(false);
    }

    private static String text() {
        return "CPS: " + ClickTracker.leftCps() + " | " + ClickTracker.rightCps();
    }

    @Override
    public void renderHud(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
        Minecraft client = Minecraft.getInstance();

        if (client.player == null || client.options.hideGui || !ModConfig.hudEnabled) {
            return;
        }

        String text = text();
        int px = Math.round(this.x.get());
        int py = Math.round(this.y.get());

        HudStyle.panel(graphics, px - 7, py - 4, ModFont.width(client.font, text) + 14, client.font.lineHeight + 7, 1f);
        HudStyle.labeledLine(graphics, client.font, text, px, py, this.color.argb(), 1f);
    }

    @Override
    public String hudLabel() {
        return "CPS";
    }

    @Override
    public int hudX() {
        return Math.round(this.x.get()) - 7;
    }

    @Override
    public int hudY() {
        return Math.round(this.y.get()) - 4;
    }

    @Override
    public int hudWidth() {
        return ModFont.width(Minecraft.getInstance().font, "CPS: 00 | 00") + 14;
    }

    @Override
    public int hudHeight() {
        return Minecraft.getInstance().font.lineHeight + 7;
    }

    @Override
    public void setHudPosition(int hx, int hy) {
        this.x.set(hx + 7);
        this.y.set(hy + 4);
    }
}
