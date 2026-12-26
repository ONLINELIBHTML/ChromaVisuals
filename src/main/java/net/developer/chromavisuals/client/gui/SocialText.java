package net.developer.chromavisuals.client.gui;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

/** Plain-text presentation only. Never parse peer text as Minecraft formatting, links or commands. */
final class SocialText {
    private SocialText() {}

    static String safe(String raw, int limit) {
        if (raw == null || limit <= 0) return "";
        StringBuilder value = new StringBuilder();
        raw.codePoints().limit(limit).forEach(cp -> {
            if (cp == 0xA7 || Character.isISOControl(cp)
                    || (Character.getType(cp) == Character.FORMAT && cp != 0x200C && cp != 0x200D)
                    || Character.getType(cp) == Character.SURROGATE
                    || Character.getType(cp) == Character.LINE_SEPARATOR || Character.getType(cp) == Character.PARAGRAPH_SEPARATOR) value.append(' ');
            else value.appendCodePoint(cp);
        });
        return value.toString();
    }

    /** Wrap on word boundaries when possible, but split long unbroken nicknames/words. Never split surrogate pairs. */
    static List<String> wrap(String raw, int width, ToIntFunction<String> pixels) {
        String rest = safe(raw, 500).strip();
        List<String> lines = new ArrayList<>();
        while (!rest.isEmpty()) {
            if (pixels.applyAsInt(rest) <= width) { lines.add(rest); break; }
            int i = 0, end = 0, space = -1;
            while (i < rest.length()) {
                int cp = rest.codePointAt(i);
                int next = i + Character.charCount(cp);
                if (pixels.applyAsInt(rest.substring(0, next)) > width) break;
                if (Character.isWhitespace(cp)) space = i;
                end = next;
                i = next;
            }
            if (end == 0) end = Character.charCount(rest.codePointAt(0));
            else if (space > 0) end = space;
            lines.add(rest.substring(0, end).stripTrailing());
            rest = rest.substring(end).stripLeading();
        }
        return lines.isEmpty() ? List.of("") : List.copyOf(lines);
    }
}
