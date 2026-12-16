package net.developer.chromavisuals.module.overview;

import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.Module;

import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Режим стримера: прячет координаты, адрес сервера и F3, чтобы зрители не нашли базу.
 * Другие модули спрашивают у него, что можно показывать.
 */
public class StreamerModeModule extends Module {

    private static StreamerModeModule instance;
    private static final Pattern NUMBER = Pattern.compile("-?\\d+(?:[.,]\\d+)?");

    /** Строки этих модулей содержат координаты: цифры в них прячем. */
    private static final Set<String> COORD_MODULES = Set.of(
            "Coordinates", "Chunk Coordinates", "Region Coordinates", "Death Coordinates", "Portal Coords",
            "Block Info", "Distance to Spawn", "Distance to Death", "Server");

    private final BooleanSetting coords = register(new BooleanSetting(
            "Hide Coordinates", "Hides coordinates in the HUD, on the minimap and in the death recap", true));
    private final BooleanSetting server = register(new BooleanSetting(
            "Hide Server", "Hides the server address in the HUD, Discord status and the window title", true));
    private final BooleanSetting debug = register(new BooleanSetting(
            "Block F3", "The F3 debug screen is not drawn while streaming", true));

    public StreamerModeModule() {
        super("Streamer Mode", "Hides coordinates, the server address and the F3 screen so viewers can't find your base",
                Category.OVERVIEW, false);
        instance = this;
    }

    private static boolean on() {
        return instance != null && instance.isEnabled();
    }

    public static boolean hideCoords() {
        return on() && instance.coords.get();
    }

    public static boolean hideServer() {
        return on() && instance.server.get();
    }

    public static boolean blockDebug() {
        return on() && instance.debug.get();
    }

    /** Заменяет все числа в строке на звёздочки. */
    public static String mask(String text) {
        return NUMBER.matcher(text).replaceAll("***");
    }

    /** Маскирует строки HUD-модуля, если он показывает координаты. */
    public static void filter(Module module, List<String> lines) {
        if (!on()) {
            return;
        }
        String name = module.name();
        boolean isServer = name.equals("Server");
        if (isServer ? !instance.server.get() : !instance.coords.get() || !COORD_MODULES.contains(name)) {
            return;
        }
        for (int i = 0; i < lines.size(); i++) {
            lines.set(i, isServer ? "Server: hidden" : mask(lines.get(i)));
        }
    }

}
