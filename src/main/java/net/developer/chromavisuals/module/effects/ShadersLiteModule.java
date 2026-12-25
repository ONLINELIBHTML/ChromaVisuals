package net.developer.chromavisuals.module.effects;

import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ColorSetting;
import net.developer.chromavisuals.api.module.ModeSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.client.render.WorldFx;

/**
 * Shaders Lite: лёгкие "шейдеры" без OptiFine и Iris - мягкие тени в углах (AO),
 * лучи солнца и цветокоррекция с готовыми фильтрами.
 */
public class ShadersLiteModule extends Module {

    public static ShadersLiteModule INSTANCE;

    private final ModeSetting quality = register(new ModeSetting("Quality",
            "Low is lighter for weak PCs, High looks smoother", new String[]{"Low", "High"}, 0, i -> WorldFx.retry()));

    private final BooleanSetting softShadows = register(new BooleanSetting("Soft Shadows",
            "Darkens corners and contact spots between blocks (ambient occlusion)", true));
    private final NumberSetting aoStrength = register(new NumberSetting("Shadow Strength", "How dark the soft shadows are", 0.1f, 1.5f, 0.05f, 0.7f, ""));
    private final NumberSetting aoRadius = register(new NumberSetting("Shadow Radius", "How far the soft shadows spread", 0.3f, 3f, 0.1f, 1.2f, " bl."));

    private final BooleanSetting sunRays = register(new BooleanSetting("Sun Rays", "Light shafts from the sun through gaps in trees and terrain", true));
    private final NumberSetting raysStrength = register(new NumberSetting("Rays Strength", "How bright the sun rays are", 0.1f, 2f, 0.05f, 0.8f, ""));
    private final NumberSetting raysLength = register(new NumberSetting("Rays Length", "How long the rays are", 0.2f, 1f, 0.05f, 0.75f, ""));
    private final ColorSetting raysColor = register(new ColorSetting("Rays Color", "Tint of the sun rays", 255, 236, 200, 255));

    private final ModeSetting filter = register(new ModeSetting("Color Filter", "Ready-made color look for the whole picture",
            new String[]{"None", "Warm", "Cinema", "Pastel", "Vivid", "Cold", "Noir"}, 1));
    private final NumberSetting filterStrength = register(new NumberSetting("Filter Strength", "How strong the filter is", 0f, 1f, 0.05f, 0.7f, ""));
    private final NumberSetting contrast = register(new NumberSetting("Contrast", "Extra contrast on top of the filter", 0.5f, 1.5f, 0.05f, 1f, "x"));
    private final NumberSetting saturation = register(new NumberSetting("Saturation", "Extra color saturation on top of the filter", 0f, 2f, 0.05f, 1f, "x"));
    private final NumberSetting brightness = register(new NumberSetting("Brightness", "Overall brightness", 0.6f, 1.4f, 0.02f, 1f, "x"));

    // тинт RGB, оттенок теней RGB + сила, контраст, насыщенность, яркость, подъём чёрного
    private static final float[][] PRESETS = {
            {1f, 1f, 1f, 0.5f, 0.5f, 0.5f, 0f, 1f, 1f, 1f, 0f},              // None
            {1.08f, 1.0f, 0.86f, 0.58f, 0.46f, 0.38f, 0.18f, 1.05f, 1.1f, 1.02f, 0f},   // Warm
            {1.06f, 0.99f, 0.9f, 0.30f, 0.50f, 0.62f, 0.40f, 1.16f, 0.9f, 0.97f, 0.02f}, // Cinema (бирюзовые тени)
            {1.02f, 1.0f, 1.05f, 0.62f, 0.52f, 0.66f, 0.18f, 0.82f, 0.72f, 1.06f, 0.09f}, // Pastel
            {1f, 1f, 1f, 0.5f, 0.5f, 0.5f, 0f, 1.12f, 1.4f, 1.02f, 0f},         // Vivid
            {0.9f, 0.98f, 1.1f, 0.40f, 0.50f, 0.66f, 0.22f, 1.06f, 0.92f, 1f, 0f},  // Cold
            {1f, 1f, 1f, 0.5f, 0.5f, 0.5f, 0f, 1.3f, 0f, 1f, 0.02f},           // Noir
    };

    public ShadersLiteModule() {
        super("Shaders Lite", "Light shaders: shadows, sun rays", Category.EFFECTS, false);
        INSTANCE = this;
    }

    @Override
    protected void onEnable() {
        WorldFx.retry();
    }

    public boolean highQuality() {
        return this.quality.index() == 1;
    }

    public boolean aoEnabled() {
        return this.softShadows.get();
    }

    public float aoStrength() {
        return this.aoStrength.get();
    }

    public float aoRadius() {
        return this.aoRadius.get();
    }

    public boolean raysEnabled() {
        return this.sunRays.get();
    }

    public float raysStrength() {
        return this.raysStrength.get();
    }

    public float raysLength() {
        return this.raysLength.get();
    }

    public int raysColor() {
        return this.raysColor.argb() & 0xFFFFFF;
    }

    public boolean gradeEnabled() {
        if (this.filter.index() != 0) return this.filterStrength.get() > 0f;
        return Math.abs(this.contrast.get() - 1f) > 0.01f
                || Math.abs(this.saturation.get() - 1f) > 0.01f || Math.abs(this.brightness.get() - 1f) > 0.01f;
    }

    /** 12 чисел для шейдера: Tint(rgb, сила), Shadow(rgb, сила), Params(контраст, насыщ., яркость, подъём). */
    public float[] gradeParams() {
        float[] p = PRESETS[Math.max(0, Math.min(PRESETS.length - 1, this.filter.index()))];
        boolean none = this.filter.index() == 0;
        float s = none ? 1f : this.filterStrength.get();
        // ползунки пользователя - поверх пресета; при "None" работают только они
        return new float[]{
                p[0], p[1], p[2], s,
                p[3], p[4], p[5], p[6],
                p[7] * this.contrast.get(), p[8] * this.saturation.get(), p[9] * this.brightness.get(), p[10]
        };
    }
}
