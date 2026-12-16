package net.developer.chromavisuals.client;

import net.developer.chromavisuals.client.gui.MenuScreenBase;
import net.developer.chromavisuals.module.overview.StreamerModeModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Фильтр всего текста на экране для Streamer Mode: ник, координаты, аргументы команд и адрес сервера.
 * Подключён к Font.prepareText и Font.width, поэтому работает для чата, Tab, табличек над головой,
 * таблицы сервера, титров и любого интерфейса. Стили символов сохраняются.
 */
public final class StreamerText {

    /** Три числа подряд: "120 64 -300", "120, 64, -300", "120 / 64 / -300", "6.30, 70.00, -10.3". */
    private static final Pattern TRIPLE = Pattern.compile(
            "(?<![\\w.])-?\\d{1,8}(?:\\.\\d+)?(?:\\s*[,/;]\\s*|\\s+)-?\\d{1,4}(?:\\.\\d+)?(?:\\s*[,/;]\\s*|\\s+)-?\\d{1,8}(?:\\.\\d+)?(?![\\w.])");
    /** Подписанные координаты: "X: 120", "z=-300". */
    private static final Pattern LABELED = Pattern.compile("(?i)(?<![\\w])([xyz])(\\s*[:=]\\s*)-?\\d+(?:\\.\\d+)?");
    /** Набранная команда: "/home base" → "/home ***". */
    private static final Pattern COMMAND = Pattern.compile("^(\\s*/[^\\s]+)(\\s+)(\\S.*)$");

    private static String namesKey = "";
    private static Pattern names;
    private static String serverKey = "";
    private static Pattern serverPattern;

    private StreamerText() {
    }

    private static boolean enabled() {
        if (!StreamerModeModule.active()) {
            return false;
        }
        // меню мода не трогаем: там видно, что вы вводите в настройки
        return !(Minecraft.getInstance().screen instanceof MenuScreenBase);
    }

    private static Pattern namesPattern() {
        if (!StreamerModeModule.hideName()) {
            return null;
        }
        Minecraft mc = Minecraft.getInstance();
        List<String> list = new ArrayList<>(StreamerModeModule.otherNames());
        list.add(mc.getUser().getName());
        String key = String.join("\u0001", list);
        if (!key.equals(namesKey)) {
            StringBuilder sb = new StringBuilder();
            for (String n : list) {
                if (n.length() < 2) {
                    continue;
                }
                if (sb.length() > 0) {
                    sb.append('|');
                }
                sb.append(Pattern.quote(n));
            }
            names = sb.length() == 0 ? null
                    : Pattern.compile("(?i)(?<![A-Za-z0-9_])(?:" + sb + ")(?![A-Za-z0-9_])");
            namesKey = key;
        }
        return names;
    }

    private static Pattern serverPattern() {
        if (!StreamerModeModule.hideServer()) {
            return null;
        }
        ServerData data = Minecraft.getInstance().getCurrentServer();
        String ip = data == null || data.ip == null ? "" : data.ip.strip();
        if (ip.endsWith(":25565")) {
            ip = ip.substring(0, ip.length() - 6);
        }
        if (!ip.equals(serverKey)) {
            serverKey = ip;
            serverPattern = ip.length() < 3 ? null : Pattern.compile("(?i)" + Pattern.quote(ip) + "(?::\\d+)?");
        }
        return serverPattern;
    }

    /** Текст с параллельным списком стилей (по одному на char). */
    private static final class Styled {
        String text;
        List<Style> styles;

        Styled(String text, List<Style> styles) {
            this.text = text;
            this.styles = styles;
        }

        void replace(Pattern p, Function<Matcher, String> repl) {
            Matcher m = p.matcher(this.text);
            if (!m.find()) {
                return;
            }
            StringBuilder out = new StringBuilder();
            List<Style> st = this.styles == null ? null : new ArrayList<>();
            int last = 0;
            do {
                out.append(this.text, last, m.start());
                if (st != null) {
                    st.addAll(this.styles.subList(last, m.start()));
                }
                String r = repl.apply(m);
                out.append(r);
                if (st != null) {
                    Style s = this.styles.get(Math.min(m.start(), this.styles.size() - 1));
                    for (int i = 0; i < r.length(); i++) {
                        st.add(s);
                    }
                }
                last = m.end();
            } while (m.find());
            out.append(this.text, last, this.text.length());
            if (st != null) {
                st.addAll(this.styles.subList(last, this.text.length()));
            }
            this.text = out.toString();
            this.styles = st;
        }
    }

    private static boolean apply(Styled s) {
        String before = s.text;
        Pattern n = namesPattern();
        if (n != null) {
            String fake = StreamerModeModule.fakeName();
            s.replace(n, m -> fake);
        }
        Pattern ip = serverPattern();
        if (ip != null) {
            s.replace(ip, m -> "server");
        }
        if (StreamerModeModule.hideCommands() && s.text.stripLeading().startsWith("/")) {
            s.replace(COMMAND, m -> m.group(1) + m.group(2) + "***");
        }
        if (StreamerModeModule.hideCoords() && hasDigit(s.text)) {
            s.replace(TRIPLE, m -> "***, ***, ***");
            s.replace(LABELED, m -> m.group(1) + m.group(2) + "***");
        }
        return !s.text.equals(before);
    }

    private static boolean hasDigit(String s) {
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= '0' && c <= '9') {
                return true;
            }
        }
        return false;
    }

    public static String filter(String text) {
        if (text == null || text.isEmpty() || !enabled()) {
            return text;
        }
        Styled s = new Styled(text, null);
        return apply(s) ? s.text : text;
    }

    public static FormattedCharSequence filter(FormattedCharSequence seq) {
        if (seq == null || !enabled()) {
            return seq;
        }
        StringBuilder sb = new StringBuilder();
        List<Style> styles = new ArrayList<>();
        seq.accept((index, style, cp) -> {
            sb.appendCodePoint(cp);
            styles.add(style);
            if (Character.charCount(cp) == 2) {
                styles.add(style);
            }
            return true;
        });
        if (sb.length() == 0) {
            return seq;
        }
        Styled s = new Styled(sb.toString(), styles);
        if (!apply(s)) {
            return seq;
        }
        String text = s.text;
        List<Style> st = s.styles;
        return sink -> {
            int idx = 0;
            for (int i = 0; i < text.length(); ) {
                int cp = text.codePointAt(i);
                if (!sink.accept(idx++, st.get(Math.min(i, st.size() - 1)), cp)) {
                    return false;
                }
                i += Character.charCount(cp);
            }
            return true;
        };
    }

}
