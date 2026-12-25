package net.developer.chromavisuals.module.visuals;

import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ModeSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.minecraft.client.Minecraft;

/**
 * Fullbright: визуальная карта освещения или гамма, без изменения игровых эффектов.
 */
public class FullbrightModule extends Module {

    public final ModeSetting mode = register(new ModeSetting(
            "Mode", "Night Vision: clean white light without any effect on you. Gamma: real screen brightness",
            new String[]{"Night Vision", "Gamma"}, 0, i -> this.updateVisibility()));
    private final NumberSetting gammaBoost = register(new NumberSetting(
            "Gamma Boost", "Screen brightness in Gamma mode (0 means off)", 0, 100, 1, 100, "%"));

    private final NumberSetting strength = register(new NumberSetting(
            "Strength", "How bright dark places become in Night Vision mode", 10, 100, 5, 100, "%"));

    private static FullbrightModule instance;
    private Double originalGamma;
    private Double appliedGamma;

    public FullbrightModule() {
        super("Fullbright", "See in the dark", Category.VISUALS, false);
        instance = this;
        this.updateVisibility();
    }

    /** Сила белого ночного зрения для карты освещения или 0, если выключено. */
    public static float lightmapStrength() {
        FullbrightModule m = instance;
        if (m == null || !m.isEnabled() || m.mode.index() != 0) {
            return 0f;
        }
        return m.strength.get() / 100f;
    }

    private void updateVisibility() {
        if (this.gammaBoost != null) {
            this.gammaBoost.setVisible(this.mode.index() == 1);
        }
        if (this.strength != null) {
            this.strength.setVisible(this.mode.index() == 0);
        }
    }

    @Override
    public void onTick() {
        Minecraft mc = Minecraft.getInstance();

        if (mc.player == null || this.mode.index() != 1 || gammaBoost.get() <= 0) {
            restoreGamma();
            return;
        }

        // The lightmap mixin handles Night Vision without adding or removing any real effects.
        // Gamma stores only our own override and treats an external adjustment as a new baseline.
        var gamma = mc.options.gamma();
        double current = gamma.get();
        if (originalGamma == null || appliedGamma == null || Double.compare(current, appliedGamma) != 0) {
            originalGamma = current;
        }
        double target = Math.min(1.0, originalGamma + gammaBoost.get() / 100f * (1.0 - originalGamma));
        if (Double.compare(current, target) != 0) gamma.set(target);
        appliedGamma = gamma.get();
    }

    @Override
    protected void onDisable() { restoreGamma(); }

    @Override
    public void onClientStopping() {
        this.restoreGamma();
    }

    private void restoreGamma() {
        if (this.originalGamma != null) {
            var gamma = Minecraft.getInstance().options.gamma();
            // Do not overwrite a change the player made after our last update.
            if (appliedGamma != null && Double.compare(gamma.get(), appliedGamma) == 0) {
                gamma.set(originalGamma);
            }
            originalGamma = appliedGamma = null;
        }
    }
}