package net.developer.chromavisuals.module.visuals;

import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;

/** Меньше огня на экране, без мутной воды, настраиваемая анимация тотема. */
public class OverlayTweaksModule extends Module {

    public static OverlayTweaksModule INSTANCE;

    private final NumberSetting fireHeight = register(new NumberSetting("Fire Height",
            "How low the fire overlay sits when you burn (0 = like vanilla)", 0, 0.5f, 0.05f, 0.3f, ""));
    private final BooleanSetting hideFire = register(new BooleanSetting("Hide Fire", "No fire overlay at all while burning", false));
    private final BooleanSetting hideWater = register(new BooleanSetting("Clear Water View", "No dark overlay under water", false));
    private final BooleanSetting hidePumpkin = register(new BooleanSetting("Hide Pumpkin", "See clearly with a carved pumpkin on your head", true));
    private final BooleanSetting hidePowderSnow = register(new BooleanSetting("Hide Frost", "No frosty screen edges in powder snow", false));
    private final NumberSetting totemSize = register(new NumberSetting("Totem Animation", "Size of the totem pop animation (0 = hidden)", 0, 1, 0.05f, 1, "x"));

    public OverlayTweaksModule() {
        super("Overlay Tweaks", "Lower fire, clear water view, no pumpkin blur, smaller totem animation", Category.VISUALS, false);
        INSTANCE = this;
    }

    private static OverlayTweaksModule on() {
        OverlayTweaksModule m = INSTANCE;
        return m != null && m.isEnabled() ? m : null;
    }

    public static boolean hideFire() {
        OverlayTweaksModule m = on();
        return m != null && m.hideFire.get();
    }

    public static float fireOffset() {
        OverlayTweaksModule m = on();
        return m == null ? 0f : m.fireHeight.get();
    }

    public static boolean hideWater() {
        OverlayTweaksModule m = on();
        return m != null && m.hideWater.get();
    }

    public static boolean hidePumpkin() {
        OverlayTweaksModule m = on();
        return m != null && m.hidePumpkin.get();
    }

    public static boolean hidePowderSnow() {
        OverlayTweaksModule m = on();
        return m != null && m.hidePowderSnow.get();
    }

    public static float totemScale() {
        OverlayTweaksModule m = on();
        return m == null ? 1f : m.totemSize.get();
    }
}
