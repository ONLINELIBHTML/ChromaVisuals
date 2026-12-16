package net.developer.chromavisuals.module.overview;

import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.TextSetting;

import java.util.Locale;

/** Прячет сообщения со словами из вашего списка: реклама, спам, надоевшие объявления. */
public class ChatFilterModule extends Module {

    public static ChatFilterModule INSTANCE;

    private final TextSetting words = register(new TextSetting("Words", "Hide messages with any of these words, separated by commas", "", "discord.gg, vote", 300));
    private final BooleanSetting serverOnly = register(new BooleanSetting("Server Messages Only", "Only filter server announcements, not player chat", false));

    public ChatFilterModule() {
        super("Chat Filter", "Hides chat messages that contain words from your list", Category.OVERVIEW, false);
        INSTANCE = this;
    }

    public static boolean hide(String text, boolean fromPlayer) {
        ChatFilterModule m = INSTANCE;
        if (m == null || !m.isEnabled() || (fromPlayer && m.serverOnly.get())) {
            return false;
        }
        String lower = text.toLowerCase(Locale.ROOT);
        for (String w : m.words.get().split(",")) {
            String word = w.trim().toLowerCase(Locale.ROOT);
            if (!word.isEmpty() && lower.contains(word)) {
                return true;
            }
        }
        return false;
    }
}
