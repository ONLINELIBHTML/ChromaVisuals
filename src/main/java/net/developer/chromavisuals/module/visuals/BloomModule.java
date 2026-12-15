package net.developer.chromavisuals.module.visuals;

import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.client.render.PostEffects;

/** Bloom: яркие участки (солнце, лава, факелы, светокамень) мягко светятся. */
public class BloomModule extends Module {

    public static BloomModule INSTANCE;

    private final NumberSetting strength = register(new NumberSetting("Strength", "How strong the glow is", 1, 5, 1, 2, ""));

    public BloomModule() {
        super("Bloom", "Bright things like the sun, lava and torches softly glow", Category.EFFECTS, false);
        INSTANCE = this;
    }

    public int level() {
        return Math.max(1, Math.min(5, Math.round(this.strength.get())));
    }

    private static final float[] INTENSITY = {0.35f, 0.5f, 0.65f, 0.8f, 1.0f};
    private static final float[] THRESHOLD = {0.82f, 0.76f, 0.7f, 0.64f, 0.58f};

    public float intensity() {
        return INTENSITY[level() - 1];
    }

    public float threshold() {
        return THRESHOLD[level() - 1];
    }

    /** Сколько кругов размытия (второй круг шире - свечение мягче и дальше). */
    public int rounds() {
        return level() >= 3 ? 2 : 1;
    }

    @Override
    protected void onEnable() {
        PostEffects.retry();
    }
}
