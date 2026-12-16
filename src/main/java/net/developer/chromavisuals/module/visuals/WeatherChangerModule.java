package net.developer.chromavisuals.module.visuals;

import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ModeSetting;
import net.developer.chromavisuals.api.module.Module;

/** Погода только у вас на экране: ясно, дождь или гроза. На сервер и других игроков не влияет. */
public class WeatherChangerModule extends Module {

    public static WeatherChangerModule INSTANCE;

    private final ModeSetting weather = register(new ModeSetting("Weather", "What weather you see",
            new String[]{"Clear", "Rain", "Thunder"}, 0));

    public WeatherChangerModule() {
        super("Weather Changer", "Choose the weather you see (only on your screen)", Category.VISUALS, false);
        INSTANCE = this;
    }

    /** Сила дождя для отрисовки или -1, если не меняем. */
    public static float rain() {
        WeatherChangerModule m = INSTANCE;
        return m == null || !m.isEnabled() ? -1f : (m.weather.index() == 0 ? 0f : 1f);
    }

    public static float thunder() {
        WeatherChangerModule m = INSTANCE;
        return m == null || !m.isEnabled() ? -1f : (m.weather.index() == 2 ? 1f : 0f);
    }
}
