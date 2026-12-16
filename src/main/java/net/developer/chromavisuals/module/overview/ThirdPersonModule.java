package net.developer.chromavisuals.module.overview;

import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;

/** Дистанция камеры от третьего лица (F5). Стены камера по-прежнему не проходит. */
public class ThirdPersonModule extends Module {

    public static ThirdPersonModule INSTANCE;

    private final NumberSetting distance = register(new NumberSetting("Distance", "Camera distance in blocks (vanilla is 4)", 1, 16, 0.5f, 6, " bl."));

    public ThirdPersonModule() {
        super("Third Person Camera", "Change how far the F5 camera is from you", Category.OVERVIEW, false);
        INSTANCE = this;
    }

    /** Новая дистанция с учётом размера игрока (vanilla - 4 блока на обычный размер). */
    public static float adjust(float vanilla) {
        float freeLook = FreeLookModule.cameraDistance();
        if (freeLook > 0) {
            return vanilla / 4f * freeLook;
        }
        ThirdPersonModule m = INSTANCE;
        if (m == null || !m.isEnabled()) {
            return vanilla;
        }
        return vanilla / 4f * m.distance.get();
    }
}
