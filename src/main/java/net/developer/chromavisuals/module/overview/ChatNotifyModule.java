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

/**
 * Chat Notify: подсвечивает в сообщениях ваш ник и ваши слова (только сами слова) и играет звук.
 * Друзья добавляются в поле "Friends" на странице функции (ники через запятую).
 */
public class ChatNotifyModule extends Module {

    public static ChatNotifyModule INSTANCE;

    private final TextSetting nicks = register(new TextSetting("My Other Nicks",
            "Your other nicknames and short names, separated by commas (Steve, stev, st3ve)", "", "nick2, nick3", 300));
    private final TextSetting words = register(new TextSetting("Extra Words", "More words to watch for, separated by commas", "", "base, help", 300));
    private final TextSetting friends = register(new TextSetting("Friends",
            "Type your friends' nicknames here, separated by commas (Alex, Notch). Their messages get their own color "
                    + "and can play a sound", "", "friend1, friend2", 300));
    private final ColorSetting friendColor = register(new ColorSetting("Friend Color", "Color of your friends' nicknames in chat", 110, 220, 140, 255));
    private final ColorSetting color = register(new ColorSetting("Color", "Color of your nick and your words in messages", 255, 211, 74, 255));
    private final BooleanSetting sound = register(new BooleanSetting("Sound", "Play a sound when you are mentioned", true));
    private final net.developer.chromavisuals.api.module.ModeSetting soundType = register(new net.developer.chromavisuals.api.module.ModeSetting(
            "Sound Type", "Which game sound plays on a mention. Picking one plays it so you can hear it",
            net.developer.chromavisuals.util.NotifySounds.NAMES, 0, i -> previewSound()));
    private final net.developer.chromavisuals.api.module.NumberSetting volume = register(new net.developer.chromavisuals.api.module.NumberSetting(
            "Volume", "Loudness of the mention sound", 10, 100, 5, 100, "%"));
    private final net.developer.chromavisuals.api.module.NumberSetting pitch = register(new net.developer.chromavisuals.api.module.NumberSetting(
            "Pitch", "Higher or lower sound", 50, 200, 5, 100, "%"));
    private final BooleanSetting friendSound = register(new BooleanSetting("Friend Sound", "Also play the sound on every message from a friend", false));
    private final BooleanSetting mine = register(new BooleanSetting("Check My Messages",
            "Also react to your own messages. Handy to test the setup alone in single player", false));

    private long lastSound;

    private static void previewSound() {
        ChatNotifyModule m = INSTANCE;
        if (m != null && m.volume != null && Minecraft.getInstance().player != null) {
            m.playSound();
        }
    }

    private void playSound() {
        net.developer.chromavisuals.util.NotifySounds.play(this.soundType.index(), this.volume.get() / 100f, this.pitch.get() / 100f);
    }

    public ChatNotifyModule() {
        super("Chat Notify", "Color and sound when someone writes your nick, your words or when a friend writes", Category.OVERVIEW, false);
        INSTANCE = this;
    }

    public static Component process(Component contents) {
        ChatNotifyModule m = INSTANCE;
        Minecraft mc = Minecraft.getInstance();
        if (m == null || !m.isEnabled() || mc.player == null) {
            return contents;
        }
        String name = mc.player.getGameProfile().name();
        String full = contents.getString();
        String lower = full.toLowerCase(Locale.ROOT);
        if (lower.length() != full.length()) {
            // редкие буквы меняют длину при смене регистра, тогда позиции бы съехали
            lower = full;
        }
        int off = timeEnd(lower);
        // Ищем только в сообщениях игроков: "<Ник> текст", "[Ник] текст", "Ранг Ник: текст".
        // Ответы команд вроде "Teleported Ник to ..." не подсвечиваются.
        int sep = senderEnd(lower.substring(off));
        if (sep < 0) {
            return contents;
        }
        int bodyStart = off + sep;
        String sender = lower.substring(off, bodyStart);
        String me = name.toLowerCase(Locale.ROOT);
        if (containsWord(sender, me) && !m.mine.get()) {
            return contents;
        }
        int mentionRgb = m.color.argb() & 0xFFFFFF;
        int friendRgb = m.friendColor.argb() & 0xFFFFFF;
        java.util.List<int[]> marks = new java.util.ArrayList<>();
        // упоминание: светится только само слово (ник), а не всё сообщение и не отправитель
        markWords(marks, lower, bodyStart, lower.length(), me, mentionRgb);
        markList(marks, lower, bodyStart, lower.length(), m.nicks.get(), mentionRgb);
        markList(marks, lower, bodyStart, lower.length(), m.words.get(), mentionRgb);
        boolean mention = !marks.isEmpty();
        // друг: светится его ник в начале сообщения
        int before = marks.size();
        markList(marks, lower, off, bodyStart, m.friends.get(), friendRgb);
        boolean friend = marks.size() > before;
        if (!friend && !mention) {
            return contents;
        }
        if (m.sound.get() && (mention || m.friendSound.get()) && System.currentTimeMillis() - m.lastSound > 1000) {
            m.lastSound = System.currentTimeMillis();
            m.playSound();
        }
        return highlight(contents, marks);
    }

    /** Собирает сообщение заново: отмеченные куски получают цвет и жирность, остальное как было. */
    private static Component highlight(Component contents, java.util.List<int[]> marks) {
        net.minecraft.network.chat.MutableComponent out = Component.empty();
        int[] pos = {0};
        contents.visit((style, text) -> {
            int start = pos[0];
            int end = start + text.length();
            int i = start;
            while (i < end) {
                int next = end;
                int[] hit = null;
                for (int[] mk : marks) {
                    if (mk[0] <= i && i < mk[1]) {
                        hit = mk;
                        next = Math.min(next, mk[1]);
                    } else if (mk[0] > i) {
                        next = Math.min(next, mk[0]);
                    }
                }
                String piece = text.substring(i - start, next - start);
                net.minecraft.network.chat.Style st = hit == null ? style
                        : style.withColor(TextColor.fromRgb(hit[2])).withBold(true);
                out.append(Component.literal(piece).withStyle(st));
                i = next;
            }
            pos[0] = end;
            return java.util.Optional.empty();
        }, net.minecraft.network.chat.Style.EMPTY);
        return out;
    }

    private static void markList(java.util.List<int[]> marks, String lower, int from, int to, String list, int rgb) {
        for (String w : list.split("[,;]")) {
            markWords(marks, lower, from, to, w.trim().toLowerCase(Locale.ROOT), rgb);
        }
    }

    /** Отмечает каждое вхождение слова целиком (не кусок другого слова) в промежутке [from, to). */
    private static void markWords(java.util.List<int[]> marks, String text, int from, int to, String word, int rgb) {
        if (word.isEmpty()) {
            return;
        }
        int i = text.indexOf(word, from);
        while (i >= 0 && i + word.length() <= to) {
            int end = i + word.length();
            boolean startOk = i == 0 || !Character.isLetterOrDigit(text.charAt(i - 1));
            boolean endOk = end >= text.length() || !Character.isLetterOrDigit(text.charAt(end));
            if (startOk && endOk && !overlaps(marks, i, end)) {
                marks.add(new int[]{i, end, rgb});
            }
            i = text.indexOf(word, i + 1);
        }
    }

    private static boolean overlaps(java.util.List<int[]> marks, int s, int e) {
        for (int[] mk : marks) {
            if (s < mk[1] && mk[0] < e) {
                return true;
            }
        }
        return false;
    }

    /** Длина метки времени в начале ("[12:30] "), её добавляет Chat Tweaks или сервер. */
    private static int timeEnd(String text) {
        java.util.regex.Matcher m = TIME.matcher(text);
        return m.lookingAt() ? m.end() : 0;
    }

    private static final java.util.regex.Pattern TIME = java.util.regex.Pattern.compile("\\s*[\\[(]?\\d{1,2}:\\d{2}(:\\d{2})?[\\])]?\\s+");

    private static int senderEnd(String text) {
        int best = -1;
        for (String sepStr : new String[]{": ", " \u00bb ", " > ", " | ", " -> ", " \u2192 "}) {
            int i = text.indexOf(sepStr);
            if (i > 0 && i < 48 && (best < 0 || i < best)) {
                best = i + sepStr.length() - 1;
            }
        }
        if (text.startsWith("<")) {
            int end = text.indexOf('>');
            if (end > 0 && end < 48 && (best < 0 || end < best)) {
                return end + 1;
            }
        }
        if (best < 0 && text.startsWith("[")) {
            // "[Ник] текст" без двоеточия
            int end = text.indexOf(']');
            if (end > 0 && end < 48) {
                return end + 1;
            }
        }
        return best;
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
