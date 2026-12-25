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
        super("Vignette", "Dark screen edges at low health", Category.EFFECTS, false);
    }

    @Override
    public void renderHud(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
        Minecraft client = Minecraft.getInstance();

        if (client.player == null || client.options.hideGui) {
            return;
        }

        float maxHealth = client.player.getMaxHealth();
        if (!Float.isFinite(maxHealth) || maxHealth <= 0) return;
        float healthFrac = client.player.getHealth() / maxHealth;
        if (!Float.isFinite(healthFrac)) return;
        float threshold = this.triggerHealthFraction.get();

        if (healthFrac >= threshold) {
            return;
        }

        float alpha01 = (1.0f - healthFrac / threshold) * this.maxIntensity.get();

        int w = client.getWindow().getGuiScaledWidth();
        int h = client.getWindow().getGuiScaledHeight();
        int band = Math.round(Math.min(w, h) * 0.18f);

        ScreenFxPolish.edges(graphics, w, h, band, color.argb(), alpha01);
    }
}
