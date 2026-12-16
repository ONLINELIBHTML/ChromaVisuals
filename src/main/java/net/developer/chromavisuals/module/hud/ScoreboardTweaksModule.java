package net.developer.chromavisuals.module.hud;

import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;

/** Таблица справа (scoreboard): размер или полное скрытие. */
public class ScoreboardTweaksModule extends Module {

    public static ScoreboardTweaksModule INSTANCE;

    private final BooleanSetting hide = register(new BooleanSetting("Hide", "Hide the sidebar completely", false));
    private final NumberSetting scale = register(new NumberSetting("Scale", "Size of the sidebar", 0.4f, 1.5f, 0.05f, 0.8f, "x"));

    public ScoreboardTweaksModule() {
        super("Scoreboard Tweaks", "Make the server sidebar smaller or hide it", Category.HUD, false);
        INSTANCE = this;
    }

    public static boolean hidden() {
        return INSTANCE != null && INSTANCE.isEnabled() && INSTANCE.hide.get();
    }

    public static float scale() {
        return INSTANCE != null && INSTANCE.isEnabled() ? INSTANCE.scale.get() : 1f;
    }
}
