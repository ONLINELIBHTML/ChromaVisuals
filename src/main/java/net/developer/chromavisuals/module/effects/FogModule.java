package net.developer.chromavisuals.module.effects;

import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ColorSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;

/**
 * Настройки тумана. Сами изменения применяет FogMixin, читая поля этого
 * модуля. Пока модуль выключен - туман ванильный.
 */
public class FogModule extends Module {

    public static FogModule INSTANCE;

    public final BooleanSetting removeFog = register(new BooleanSetting("Remove Fog", "Completely disables fog", true));
    public final BooleanSetting overworld = register(new BooleanSetting("Overworld", "Remove fog in the Overworld", true));
    public final BooleanSetting nether = register(new BooleanSetting("Nether", "Remove fog in the Nether", true));
    public final BooleanSetting end = register(new BooleanSetting("End", "Remove fog in the End", true));

    public final BooleanSetting customColor = register(new BooleanSetting("Custom Fog Color", "Replaces the fog color with the chosen one", false));
    public final ColorSetting color = register(new ColorSetting("Fog Color", "Fog color (alpha is not used)", 128, 0, 255, 255));

    public final BooleanSetting customDistance = register(new BooleanSetting("Custom Distances", "Set where fog starts and ends manually", false));
    public final NumberSetting fogStart = register(new NumberSetting("Fog Start", "Distance where fog starts", 0, 512, 1, 10, " bl."));
    public final NumberSetting fogEnd = register(new NumberSetting("Fog End", "Distance where fog ends", 0, 512, 1, 100, " bl."));

    public FogModule() {
        super("Fog", "Remove fog, set a custom color and distances", Category.EFFECTS, false);
        INSTANCE = this;
    }
}