package net.developer.chromavisuals.module.overview;

import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.Module;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;

/**
 * Убирает раздражающие эффекты камеры, временно подменяя соответствующие
 * опции игры (и возвращая их при выключении / закрытии игры, чтобы не
 * испортить options.txt).
 */
public class CameraTweaksModule extends Module {

    private final BooleanSetting noBob = register(new BooleanSetting("No View Bobbing", "Disables walking view bobbing", true));
    private final BooleanSetting noHurtTilt = register(new BooleanSetting("No Hurt Shake", "Disables camera tilt when taking damage", true));
    private final BooleanSetting noDistortion = register(new BooleanSetting("No Distortion", "Disables nausea and portal distortion", true));

    private final OptionOverride<Boolean> bob = new OptionOverride<>();
    private final OptionOverride<Double> tilt = new OptionOverride<>();
    private final OptionOverride<Double> distortion = new OptionOverride<>();

    public CameraTweaksModule() {
        super("Camera", "Removes view bobbing, hurt shake and distortion", Category.OVERVIEW, false);
    }

    /** Запоминает исходное значение опции и подменяет/возвращает его. */
    private static final class OptionOverride<T> {
        private T original;
        private boolean active;

        void update(OptionInstance<T> option, boolean want, T value) {
            if (want) {
                if (!this.active) {
                    this.original = option.get();
                    this.active = true;
                }

                if (!option.get().equals(value)) {
                    option.set(value);
                }
            } else {
                this.restore(option);
            }
        }

        void restore(OptionInstance<T> option) {
            if (this.active) {
                option.set(this.original);
                this.active = false;
            }
        }
    }

    @SuppressWarnings("rawtypes")
    @Override
    public void onTick() {
        var options = Minecraft.getInstance().options;

        this.bob.update(options.bobView(), this.noBob.get(), Boolean.FALSE);
        this.tilt.update(options.damageTiltStrength(), this.noHurtTilt.get(), 0.0);
        this.distortion.update(options.screenEffectScale(), this.noDistortion.get(), 0.0);
    }

    @Override
    protected void onDisable() {
        this.restoreAll();
    }

    @Override
    public void onClientStopping() {
        this.restoreAll();
    }

    private void restoreAll() {
        var options = Minecraft.getInstance().options;

        this.bob.restore(options.bobView());
        this.tilt.restore(options.damageTiltStrength());
        this.distortion.restore(options.screenEffectScale());
    }
}