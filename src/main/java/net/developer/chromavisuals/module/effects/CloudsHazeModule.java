package net.developer.chromavisuals.module.effects;

import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ColorSetting;
import net.developer.chromavisuals.api.module.ModeSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.minecraft.client.Camera;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.world.attribute.EnvironmentAttributes;

/**
 * Clouds & Haze: настройка облаков (высота, цвет и прозрачность, стиль, дальность, скорость)
 * и мягкая дымка вдали по глубине кадра - дальние горы плавно растворяются в воздухе.
 */
public class CloudsHazeModule extends Module {

    public static CloudsHazeModule INSTANCE;

    private final ModeSetting cloudStyle = register(new ModeSetting("Cloud Style",
            "Flat or 3D clouds, or no clouds at all", new String[]{"Vanilla", "Flat", "3D", "Off"}, 0));
    private final BooleanSetting customHeight = register(new BooleanSetting("Custom Cloud Height", "Move the clouds up or down", false));
    private final NumberSetting height = register(new NumberSetting("Cloud Height", "Height of the clouds", 64, 400, 2, 192, " Y"));
    private final BooleanSetting customColor = register(new BooleanSetting("Custom Cloud Color",
            "Your own cloud color; alpha sets how see-through they are", false));
    private final ColorSetting color = register(new ColorSetting("Cloud Color", "Cloud color and opacity", 255, 235, 245, 210));
    private final NumberSetting speed = register(new NumberSetting("Cloud Speed", "How fast the clouds move", 0f, 5f, 0.1f, 1f, "x"));
    private final NumberSetting range = register(new NumberSetting("Cloud Distance",
            "How far clouds are drawn, in chunks (0 = game setting)", 0, 64, 2, 0, " ch"));

    private final BooleanSetting haze = register(new BooleanSetting("Distant Haze",
            "Soft air haze: far terrain gently fades into the sky", true));
    private final ModeSetting hazeColorMode = register(new ModeSetting("Haze Color",
            "Take the color from the sky/fog or use your own", new String[]{"Sky", "Custom"}, 0));
    private final ColorSetting hazeColor = register(new ColorSetting("Custom Haze Color", "Haze color for the Custom mode", 190, 210, 235, 255));
    private final NumberSetting density = register(new NumberSetting("Haze Density", "How thick the haze is", 0.05f, 1f, 0.05f, 0.35f, ""));
    private final NumberSetting start = register(new NumberSetting("Haze Start", "Distance where the haze begins", 0, 256, 4, 32, " bl."));
    private final NumberSetting falloff = register(new NumberSetting("Height Falloff",
            "Haze thins out higher above sea level (0 = same everywhere)", 0f, 1f, 0.05f, 0.3f, ""));
    private final NumberSetting maxOpacity = register(new NumberSetting("Max Opacity", "Haze never gets thicker than this", 0.1f, 1f, 0.05f, 0.8f, ""));
    private final NumberSetting horizon = register(new NumberSetting("Horizon Glow", "Light haze over the sky near the horizon", 0f, 1f, 0.05f, 0.35f, ""));

    public CloudsHazeModule() {
        super("Clouds & Haze", "Cloud height, color, style and speed plus a soft haze in the distance", Category.EFFECTS, false);
        INSTANCE = this;
    }

    public static CloudsHazeModule active() {
        CloudsHazeModule m = INSTANCE;
        return m != null && m.isEnabled() ? m : null;
    }

    // ---- облака ----

    public boolean cloudsOff() {
        return this.cloudStyle.index() == 3;
    }

    public CloudStatus cloudStatus(CloudStatus vanilla) {
        return switch (this.cloudStyle.index()) {
            case 1 -> CloudStatus.FAST;
            case 2 -> CloudStatus.FANCY;
            default -> vanilla;
        };
    }

    public float cloudHeight(float vanilla) {
        return this.customHeight.get() ? this.height.get() : vanilla;
    }

    public int cloudColor(int vanilla) {
        if (!this.customColor.get()) {
            return vanilla;
        }
        // яркость дня/ночи берём из ванильного цвета, оттенок и прозрачность - из настройки
        float light = Math.max((vanilla >> 16) & 0xFF, Math.max((vanilla >> 8) & 0xFF, vanilla & 0xFF)) / 255f;
        int r = Math.round(this.color.r() * light);
        int g = Math.round(this.color.g() * light);
        int b = Math.round(this.color.b() * light);
        int a = Math.round(((vanilla >>> 24) & 0xFF) * this.color.a() / 255f);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    public int cloudRange(int vanilla) {
        int ch = Math.round(this.range.get());
        return ch > 0 ? ch : vanilla;
    }

    private double scaledTime() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return 0;
        }
        float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        return (mc.level.getGameTime() + partial) * this.speed.get();
    }

    public long cloudTime(long vanilla) {
        if (Math.abs(this.speed.get() - 1f) < 0.001f) {
            return vanilla;
        }
        return (long) Math.floor(this.scaledTime());
    }

    public float cloudPartial(float vanilla) {
        if (Math.abs(this.speed.get() - 1f) < 0.001f) {
            return vanilla;
        }
        double t = this.scaledTime();
        return (float) (t - Math.floor(t));
    }

    // ---- дымка ----

    public boolean hazeEnabled() {
        return this.haze.get();
    }

    public int hazeColor(Camera camera, float partial) {
        if (this.hazeColorMode.index() == 1) {
            return this.hazeColor.argb() & 0xFFFFFF;
        }
        try {
            Integer fog = camera.attributeProbe().getValue(EnvironmentAttributes.FOG_COLOR, partial);
            if (fog != null) {
                return fog & 0xFFFFFF;
            }
        } catch (RuntimeException ignored) {
        }
        return 0xBFD3EB;
    }

    public float hazeDensity() {
        float d = this.density.get();
        return d * d * 0.02f;
    }

    public float hazeStart() {
        return this.start.get();
    }

    public float hazeFalloff() {
        return this.falloff.get() * 0.03f;
    }

    public float hazeMaxOpacity() {
        return this.maxOpacity.get();
    }

    public float horizonGlow() {
        return this.horizon.get();
    }
}
