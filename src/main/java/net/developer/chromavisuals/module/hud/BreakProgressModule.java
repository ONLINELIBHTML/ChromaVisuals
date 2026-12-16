package net.developer.chromavisuals.module.hud;

import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.client.ModFont;
import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.developer.chromavisuals.client.mixin.GameModeAccessor;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Сколько осталось ломать блок: процент и полоска под прицелом. */
public class BreakProgressModule extends Module {

    private final BooleanSetting bar = register(new BooleanSetting("Bar", "Thin progress bar under the crosshair", true));
    private final BooleanSetting percent = register(new BooleanSetting("Percent", "Progress in percent", true));

    public BreakProgressModule() {
        super("Break Progress", "Shows how far along you are breaking a block", Category.HUD, false);
    }

    @Override
    public void renderHud(GuiGraphicsExtractor g, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.gameMode == null || !mc.gameMode.isDestroying() || mc.options.hideGui || !ModConfig.hudEnabled) {
            return;
        }
        float progress = Math.max(0f, Math.min(1f, ((GameModeAccessor) mc.gameMode).chromavisuals$destroyProgress()));
        int cx = mc.getWindow().getGuiScaledWidth() / 2;
        int cy = mc.getWindow().getGuiScaledHeight() / 2;
        int color = UiTheme.lerpColor(0xFFE5484D, 0xFF5BDA6A, progress);
        if (this.bar.get()) {
            UiTheme.fill(g, cx - 15, cy + 9, cx + 15, cy + 11, 0x90101018);
            UiTheme.fill(g, cx - 15, cy + 9, cx - 15 + Math.round(30 * progress), cy + 11, color);
        }
        if (this.percent.get()) {
            String t = Math.round(progress * 100) + "%";
            ModFont.draw(g, mc.font, t, cx - ModFont.width(mc.font, t) / 2, cy + 13, 0xFFF4F5FA, true);
        }
    }
}
