package net.developer.chromavisuals.module.overview;

/** Pure chat text matching, with offsets in the original UTF-16 string. */
final class ChatAuditSupport {
    private ChatAuditSupport() {}

    private static boolean wordChar(int cp) {
        return Character.isLetterOrDigit(cp) || cp == '_';
    }

    /** Search against the original UTF-16 text, never indices from an expanded lowercase string. */
    static int findWord(String text, String word, int from, int to) {
        if (word.isEmpty()) return -1;
        int limit = Math.min(to, text.length()) - word.length();
        for (int i = Math.max(0, from); i <= limit; i++) {
            int end = i + word.length();
            if (text.regionMatches(true, i, word, 0, word.length())
                    && (i == 0 || !wordChar(text.codePointBefore(i)))
                    && (end == text.length() || !wordChar(text.codePointAt(end)))) return i;
        }
        return -1;
    }
}
