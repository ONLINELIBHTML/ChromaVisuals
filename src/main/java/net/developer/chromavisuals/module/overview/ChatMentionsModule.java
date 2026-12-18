package net.developer.chromavisuals.module.overview;

import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ColorSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.TextSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;

import java.util.Locale;

/** Подсвечивает сообщения, где упомянут ваш ник или ваши слова, и играет звук. */
public class ChatMentionsModule extends Module {

    public static ChatMentionsModule INSTANCE;

    private final TextSetting nicks = register(new TextSetting("My Other Nicks",
            "Your other nicknames and short names, separated by commas (Steve, stev, st3ve)", "", "nick2, nick3", 300));
    private final TextSetting words = register(new TextSetting("Extra Words", "More words to watch for, separated by commas", "", "base, help", 300));
    private final TextSetting friends = register(new TextSetting("Friends",
            "Nicks of friends, separated by commas: their messages get their own color", "", "friend1, friend2", 300));
    private final ColorSetting friendColor = register(new ColorSetting("Friend Color", "Color of messages from friends", 110, 220, 140, 255));
    private final ColorSetting color = register(new ColorSetting("Color", "Color of highlighted messages", 255, 211, 74, 255));
    private final BooleanSetting sound = register(new BooleanSetting("Sound", "Play a sound when you are mentioned", true));
    private final net.developer.chromavisuals.api.module.ModeSetting soundType = register(new net.developer.chromavisuals.api.module.ModeSetting(
            "Sound Type", "Which game sound plays on a mention. Picking one plays it so you can hear it",
            net.developer.chromavisuals.util.NotifySounds.NAMES, 0, i -> previewSound()));
    private final net.developer.chromavisuals.api.module.NumberSetting volume = register(new net.developer.chromavisuals.api.module.NumberSetting(
            "Volume", "Loudness of the mention sound", 10, 100, 5, 100, "%"));
    private final net.developer.chromavisuals.api.module.NumberSetting pitch = register(new net.developer.chromavisuals.api.module.NumberSetting(
            "Pitch", "Higher or lower sound", 50, 200, 5, 100, "%"));
    private final BooleanSetting friendSound = register(new BooleanSetting("Friend Sound", "Also play the sound on every message from a friend", false));

    private long lastSound;

    private static void previewSound() {
        ChatMentionsModule m = INSTANCE;
        if (m != null && m.volume != null && Minecraft.getInstance().player != null) {
            m.playSound();
        }
    }

    private void playSound() {
        net.developer.chromavisuals.util.NotifySounds.play(this.soundType.index(), this.volume.get() / 100f, this.pitch.get() / 100f);
    }

    public ChatMentionsModule() {
        super("Chat Mentions", "Highlights messages with your nick", Category.OVERVIEW, false);
        INSTANCE = this;
    }

    public static Component process(Component contents) {
        ChatMentionsModule m = INSTANCE;
        Minecraft mc = Minecraft.getInstance();
        if (m == null || !m.isEnabled() || mc.player == null) {
            return contents;
        }
        String name = mc.player.getGameProfile().name();
        String text = contents.getString();
        String lower = text.toLowerCase(Locale.ROOT);
        // Ищем только в сообщениях игроков: "<Ник> текст", "[Ник] текст", "Ранг Ник: текст".
        // Ответы команд вроде "Teleported Ник to ..." не подсвечиваются.
        int sep = senderEnd(lower);
        if (sep < 0) {
            return contents;
        }
        String sender = lower.substring(0, sep);
        String body = lower.substring(sep);
        String me = name.toLowerCase(Locale.ROOT);
        if (containsWord(sender, me)) {
            return contents;
        }
        boolean friend = anyWord(sender, m.friends.get());
        boolean mention = m.mentioned(body, me);
        if (!friend && !mention) {
            return contents;
        }
        if (m.sound.get() && (mention || m.friendSound.get()) && System.currentTimeMillis() - m.lastSound > 1000) {
            m.lastSound = System.currentTimeMillis();
            m.playSound();
        }
        TextColor tc = TextColor.fromRgb((mention ? m.color.argb() : m.friendColor.argb()) & 0xFFFFFF);
        if (!mention) {
            return Component.literal("\u258d").withStyle(s -> s.withColor(tc)).append(contents.copy());
        }
        return Component.literal("\u258d").withStyle(s -> s.withColor(tc))
                .append(contents.copy().withStyle(s -> s.withColor(tc)));
    }

    private static int senderEnd(String text) {
        if (text.startsWith("<") || text.startsWith("[")) {
            int end = text.indexOf(text.charAt(0) == '<' ? '>' : ']');
            if (end > 0 && end < 48) {
                return end + 1;
            }
        }
        int best = -1;
        for (String sepStr : new String[]{": ", " \u00bb ", " > ", " | ", " -> ", " \u2192 "}) {
            int i = text.indexOf(sepStr);
            if (i > 0 && i < 48 && (best < 0 || i < best)) {
                best = i + sepStr.length() - 1;
            }
        }
        return best;
    }

    private boolean mentioned(String lower, String name) {
        if (containsWord(lower, name)) {
            return true;
        }
        return anyWord(lower, this.words.get()) || anyWord(lower, this.nicks.get());
    }

    /** Есть ли в тексте хоть одно слово из списка через запятую (или точку с запятой). */
    private static boolean anyWord(String lower, String list) {
        for (String w : list.split("[,;]")) {
            String word = w.trim().toLowerCase(Locale.ROOT);
            if (!word.isEmpty() && containsWord(lower, word)) {
                return true;
            }
        }
        return false;
    }

    private static boolean containsWord(String text, String word) {
        int i = text.indexOf(word);
        while (i >= 0) {
            boolean startOk = i == 0 || !Character.isLetterOrDigit(text.charAt(i - 1));
            int end = i + word.length();
            boolean endOk = end >= text.length() || !Character.isLetterOrDigit(text.charAt(end));
            if (startOk && endOk) {
                return true;
            }
            i = text.indexOf(word, i + 1);
        }
        return false;
    }
}
