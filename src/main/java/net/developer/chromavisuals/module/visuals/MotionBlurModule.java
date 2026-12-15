package net.developer.chromavisuals.module.visuals;

import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.client.render.PostEffects;

/** Motion Blur: лёгкий "шлейф" кадра при движении и повороте камеры. */
public class MotionBlurModule extends Module {

    public static MotionBlurModule INSTANCE;

    private final NumberSetting strength = register(new NumberSetting("Strength", "How much the picture blurs in motion", 1, 5, 1, 2, ""));

    public MotionBlurModule() {
        super("Motion Blur", "Blurs the world when you turn or move the camera, like in films", Category.EFFECTS, false);
        INSTANCE = this;
    }

    public int level() {
        return Math.max(1, Math.min(5, Math.round(this.strength.get())));
    }

    private static final float[] SHUTTER = {0.35f, 0.55f, 0.8f, 1.1f, 1.5f};

    /** "Выдержка" в долях кадра при 60 FPS. */
    public float shutter() {
        return SHUTTER[level() - 1];
    }

    public int samples() {
        return level() >= 4 ? 12 : 10;
    }

    @Override
    protected void onEnable() {
        PostEffects.retry();
    }
}
