package net.developer.chromavisuals.module.overview;

import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ModeSetting;
import net.developer.chromavisuals.api.module.Module;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

/** Время у сообщений и склейка одинаковых сообщений подряд: «Привет (x3)». */
public class ChatTweaksModule extends Module {

    public static ChatTweaksModule INSTANCE;

    private static final DateTimeFormatter SHORT = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter LONG = DateTimeFormatter.ofPattern("HH:mm:ss");

    private final BooleanSetting timestamps = register(new BooleanSetting("Timestamps", "Show the time before every message", true));
    private final ModeSetting format = register(new ModeSetting("Time Format", "How the time looks", new String[]{"HH:mm", "HH:mm:ss"}, 0));
    private final BooleanSetting stack = register(new BooleanSetting("Stack Repeats", "Merge the same message repeated in a row into one with (x2), (x3)...", true));

    public ChatTweaksModule() {
        super("Chat Tweaks", "Timestamps in chat and merging of repeated messages", Category.OVERVIEW, false);
        INSTANCE = this;
    }

    public static boolean active() {
        return INSTANCE != null && INSTANCE.isEnabled();
    }

    public static boolean timestamps() {
        return active() && INSTANCE.timestamps.get();
    }

    public static boolean stacking() {
        return active() && INSTANCE.stack.get();
    }

    public static String time() {
        return LocalTime.now().format(INSTANCE.format.index() == 1 ? LONG : SHORT);
    }
}
