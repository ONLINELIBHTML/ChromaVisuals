package net.developer.chromavisuals.module.overview;

import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ColorSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.TextSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.sounds.SoundEvents;

import java.util.Locale;

/** Подсвечивает сообщения, где упомянут ваш ник или ваши слова, и играет звук. */
public class ChatMentionsModule extends Module {

    public static ChatMentionsModule INSTANCE;

    private final TextSetting words = register(new TextSetting("Extra Words", "More words to watch for, separated by commas", "", "base, help", 200));
    private final ColorSetting color = register(new ColorSetting("Color", "Color of highlighted messages", 255, 211, 74, 255));
    private final BooleanSetting sound = register(new BooleanSetting("Sound", "Play a sound when you are mentioned", true));

    private long lastSound;

    public ChatMentionsModule() {
        super("Chat Mentions", "Highlights chat messages with your name or your own words and plays a sound", Category.OVERVIEW, false);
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
        if (containsWord(sender, name.toLowerCase(Locale.ROOT))) {
            return contents;
        }
        if (!m.mentioned(body, name.toLowerCase(Locale.ROOT))) {
            return contents;
        }
        if (m.sound.get() && System.currentTimeMillis() - m.lastSound > 1000) {
            m.lastSound = System.currentTimeMillis();
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.EXPERIENCE_ORB_PICKUP, 1.6f));
        }
        TextColor tc = TextColor.fromRgb(m.color.argb() & 0xFFFFFF);
        return Component.literal("▍").withStyle(s -> s.withColor(tc))
                .append(contents.copy().withStyle(s -> s.withColor(tc)));
    }

    private static int senderEnd(String text) {
        if (text.startsWith("<") || text.startsWith("[")) {
            int end = text.indexOf(text.charAt(0) == '<' ? '>' : ']');
            if (end > 0 && end < 48) {
                return end + 1;
            }
        }
        int colon = text.indexOf(": ");
        return colon > 0 && colon < 48 ? colon + 1 : -1;
    }

    private boolean mentioned(String lower, String name) {
        if (containsWord(lower, name)) {
            return true;
        }
        for (String w : this.words.get().split(",")) {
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
