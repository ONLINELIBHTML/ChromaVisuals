package net.developer.chromavisuals.module.visuals;

import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.Module;

/** Ночное зрение не мигает в последние секунды, а плавно гаснет. */
public class NightVisionFixModule extends Module {

    public static NightVisionFixModule INSTANCE;

    public NightVisionFixModule() {
        super("Night Vision Fix", "No flashing when night vision ends", Category.VISUALS, false);
        INSTANCE = this;
    }

    public static boolean active() {
        return INSTANCE != null && INSTANCE.isEnabled();
    }

    /** Плавное затухание за последние 10 секунд вместо мигания. */
    public static float scale(int durationTicks) {
        return Math.max(0f, Math.min(1f, durationTicks / 200f));
    }
}
