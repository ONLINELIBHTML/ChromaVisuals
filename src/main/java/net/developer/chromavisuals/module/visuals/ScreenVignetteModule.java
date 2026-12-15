package net.developer.chromavisuals.module.visuals;

import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ColorSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Красное затемнение по краям экрана при низком здоровье.
 */
public class ScreenVignetteModule extends Module {

    private final ColorSetting color = register(new ColorSetting("Color", "Vignette color", 180, 0, 0, 255));
    private final NumberSetting maxIntensity = register(new NumberSetting("Intensity", "Effect strength at HP = 0", 0.1f, 1.0f, 0.05f, 0.55f, ""));
    private final NumberSetting triggerHealthFraction = register(new NumberSetting("HP Threshold", "Below which share of HP the darkening starts", 0.1f, 1.0f, 0.05f, 0.5f, ""));

    public ScreenVignetteModule() {
        super("Vignette", "Darkens the screen edges at low health", Category.EFFECTS, true);
    }

    @Override
    public void renderHud(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
        Minecraft client = Minecraft.getInstance();

        if (client.player == null || client.options.hideGui) {
            return;
        }

        float healthFrac = client.player.getHealth() / client.player.getMaxHealth();
        float threshold = this.triggerHealthFraction.get();

        if (healthFrac >= threshold) {
            return;
        }

        float alpha01 = (1.0f - healthFrac / threshold) * this.maxIntensity.get();

        int w = client.getWindow().getGuiScaledWidth();
        int h = client.getWindow().getGuiScaledHeight();
        int band = Math.round(Math.min(w, h) * 0.18f);

        for (int i = 0; i < band; i++) {
            float f = i / (float) band;
            int stripColor = this.color.argbWithAlpha01(alpha01 * (1.0f - f));

            graphics.fill(0, i, w, i + 1, stripColor);
            graphics.fill(0, h - i - 1, w, h - i, stripColor);
            graphics.fill(i, 0, i + 1, h, stripColor);
            graphics.fill(w - i - 1, 0, w - i, h, stripColor);
        }
    }
}