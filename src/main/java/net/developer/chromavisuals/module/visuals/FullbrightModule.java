package net.developer.chromavisuals.module.visuals;

import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ModeSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

/**
 * Fullbright: скрытое ночное зрение (без иконки и частиц) и, опционально,
 * усиление гаммы. Миксин не нужен - всё делается в тике модуля.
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

        if (mc.player == null) {
            return;
        }

        if (this.mode.get().equals("Night Vision")) {
            // Свет подставляет FullbrightLightmapMixin; скрытый эффект от старых версий убираем
            this.removeHiddenNightVision();
            this.restoreGamma();
        } else {
            // Реальная гамма: при переключении режима убираем наш скрытый эффект
            this.removeHiddenNightVision();

            float boost = this.gammaBoost.get() / 100.0f;

            if (boost > 0.0f) {
                var gamma = mc.options.gamma();

                if (this.originalGamma == null) {
                    this.originalGamma = gamma.get();
                }

                double target = Math.min(1.0, this.originalGamma + boost * (1.0 - this.originalGamma));

                if (gamma.get() != target) {
                    gamma.set(target);
                }
            } else {
                this.restoreGamma();
            }
        }
    }

    @Override
    protected void onDisable() {
        this.removeHiddenNightVision();
        this.restoreGamma();
    }

    private void removeHiddenNightVision() {
        Minecraft mc = Minecraft.getInstance();

        if (mc.player != null) {
            MobEffectInstance current = mc.player.getEffect(MobEffects.NIGHT_VISION);

            if (current != null && !current.isVisible()) {
                mc.player.removeEffect(MobEffects.NIGHT_VISION);
            }
        }
    }

    @Override
    public void onClientStopping() {
        this.restoreGamma();
    }

    private void restoreGamma() {
        if (this.originalGamma != null) {
            Minecraft.getInstance().options.gamma().set(this.originalGamma);
            this.originalGamma = null;
        }
    }
}