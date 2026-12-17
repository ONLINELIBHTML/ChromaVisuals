package net.developer.chromavisuals.media.player;

import java.util.Locale;

/** Транслит для поиска музыки: "кино" находит и "kino", и наоборот (русский и украинский). */
final class Translit {

    private static final String[][] PAIRS = {
            {"щ", "shch"}, {"ж", "zh"}, {"ч", "ch"}, {"ш", "sh"}, {"ю", "yu"}, {"я", "ya"}, {"ё", "yo"}, {"х", "kh"},
            {"ц", "ts"}, {"є", "ye"}, {"ї", "yi"}, {"а", "a"}, {"б", "b"}, {"в", "v"}, {"г", "g"}, {"ґ", "g"},
            {"д", "d"}, {"е", "e"}, {"з", "z"}, {"и", "i"}, {"і", "i"}, {"й", "y"}, {"к", "k"}, {"л", "l"},
            {"м", "m"}, {"н", "n"}, {"о", "o"}, {"п", "p"}, {"р", "r"}, {"с", "s"}, {"т", "t"}, {"у", "u"},
            {"ф", "f"}, {"ы", "y"}, {"э", "e"}, {"ь", ""}, {"ъ", ""}};

    /** Обратно: сначала длинные сочетания латиницы. */
    private static final String[][] BACK = {
            {"shch", "щ"}, {"zh", "ж"}, {"ch", "ч"}, {"sh", "ш"}, {"yu", "ю"}, {"ya", "я"}, {"yo", "ё"}, {"kh", "х"},
            {"ts", "ц"}, {"a", "а"}, {"b", "б"}, {"v", "в"}, {"g", "г"}, {"d", "д"}, {"e", "е"}, {"z", "з"},
            {"i", "и"}, {"y", "й"}, {"k", "к"}, {"l", "л"}, {"m", "м"}, {"n", "н"}, {"o", "о"}, {"p", "п"},
            {"r", "р"}, {"s", "с"}, {"t", "т"}, {"u", "у"}, {"f", "ф"}, {"h", "х"}, {"c", "к"}, {"w", "в"},
            {"x", "кс"}, {"j", "дж"}, {"q", "к"}};

    private Translit() {
    }

    static String toLatin(String s) {
        String low = s.toLowerCase(Locale.ROOT);
        StringBuilder out = new StringBuilder();
        outer:
        for (int i = 0; i < low.length(); i++) {
            for (String[] p : PAIRS) {
                if (low.startsWith(p[0], i)) {
                    out.append(p[1]);
                    continue outer;
                }
            }
            out.append(low.charAt(i));
        }
        return out.toString();
    }

    /** Только для запросов целиком латиницей (иначе это уже не транслит). */
    static String toCyrillic(String s) {
        String low = s.toLowerCase(Locale.ROOT);
        for (int i = 0; i < low.length(); i++) {
            char c = low.charAt(i);
            if (Character.isLetter(c) && (c < 'a' || c > 'z')) {
                return s;
            }
        }
        StringBuilder out = new StringBuilder();
        outer:
        for (int i = 0; i < low.length(); i++) {
            for (String[] p : BACK) {
                if (low.startsWith(p[0], i)) {
                    out.append(p[1]);
                    i += p[0].length() - 1;
                    continue outer;
                }
            }
            out.append(low.charAt(i));
        }
        return out.toString();
    }
}
