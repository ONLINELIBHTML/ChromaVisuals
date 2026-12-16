package net.developer.chromavisuals.module.overview;

import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.TextSetting;

import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Режим стримера: прячет ник, координаты, адрес сервера, команды и F3, чтобы зрители не нашли базу.
 * Текст на экране проходит через {@link net.developer.chromavisuals.client.StreamerText}.
 */
public class StreamerModeModule extends Module {

    private static StreamerModeModule instance;
    private static final Pattern NUMBER = Pattern.compile("-?\\d+(?:[.,]\\d+)?");

    /** Строки этих модулей содержат координаты: цифры в них прячем. */
    private static final Set<String> COORD_MODULES = Set.of(
            "Coordinates", "Chunk Coordinates", "Region Coordinates", "Death Coordinates", "Portal Coords",
            "Block Info", "Distance to Spawn", "Distance to Death", "Server");

    private final BooleanSetting name = register(new BooleanSetting(
            "Hide Nick", "Your nick is replaced everywhere: chat, Tab, name tags, scoreboard", true));
    private final TextSetting fake = register(new TextSetting(
            "Fake Nick", "What to show instead of your nick", "Streamer", "Nick", 16));
    private final TextSetting others = register(new TextSetting(
            "Other Names", "More names to hide, separated by commas: alts, friends, real name", "", "name1, name2", 200));
    private final BooleanSetting coords = register(new BooleanSetting(
            "Hide Coordinates", "Hides coordinates in any text: HUD, chat, scoreboard, titles", true));
    private final BooleanSetting commands = register(new BooleanSetting(
            "Hide Commands", "Hides what you type after a command (/home base) and command hints", true));
    private final BooleanSetting server = register(new BooleanSetting(
            "Hide Server", "Hides the server address everywhere, in Discord and the window title", true));
    private final BooleanSetting debug = register(new BooleanSetting(
            "Block F3", "The F3 debug screen is not drawn", true));

    public StreamerModeModule() {
        super("Streamer Mode", "Hides your nick, coords and server on stream", Category.OVERVIEW, false);
        instance = this;
    }

    private static boolean on() {
        return instance != null && instance.isEnabled();
    }

    public static boolean active() {
        return on();
    }

    public static boolean hideName() {
        return on() && instance.name.get();
    }

    public static String fakeName() {
        String f = instance == null ? "" : instance.fake.get().strip();
        return f.isEmpty() ? "Streamer" : f;
    }

    /** Дополнительные имена из настройки. */
    public static List<String> otherNames() {
        if (instance == null) {
            return List.of();
        }
        return java.util.Arrays.stream(instance.others.get().split(","))
                .map(String::strip).filter(s -> s.length() >= 2).toList();
    }

    public static boolean hideCoords() {
        return on() && instance.coords.get();
    }

    public static boolean hideCommands() {
        return on() && instance.commands.get();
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
        String moduleName = module.name();
        boolean isServer = moduleName.equals("Server");
        if (isServer ? !instance.server.get() : !instance.coords.get() || !COORD_MODULES.contains(moduleName)) {
            return;
        }
        for (int i = 0; i < lines.size(); i++) {
            lines.set(i, isServer ? "Server: hidden" : mask(lines.get(i)));
        }
    }
}
