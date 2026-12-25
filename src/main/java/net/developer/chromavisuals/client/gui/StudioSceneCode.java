package net.developer.chromavisuals.client.gui;

/** CV1 keeps its existing length/field order. Bounds follow the installed settings. */
final class StudioSceneCode {
    private StudioSceneCode() {}

    record Scene(int bits, int theme, int[] modes, boolean neon) {}

    static Scene decode(String code, int themeCount, int[] modeCounts) {
        if (code == null || modeCounts == null || code.length() != 8 + modeCounts.length
                || !code.startsWith("CV1-")) return null;
        int hi = hex(code.charAt(4)), lo = hex(code.charAt(5)), theme = hex(code.charAt(6));
        if (hi < 0 || lo < 0 || theme < 0 || theme >= themeCount) return null;
        int[] modes = new int[modeCounts.length];
        for (int i = 0; i < modes.length; i++) {
            int mode = code.charAt(7 + i) - '0';
            if (mode < 0 || mode > 9 || mode >= modeCounts[i]) return null;
            modes[i] = mode;
        }
        char enabled = code.charAt(code.length() - 1);
        if (enabled != '0' && enabled != '1') return null;
        return new Scene(hi * 16 + lo, theme, modes, enabled == '1');
    }

    static String encode(int bits, int theme, int[] modes, boolean neon, int themeCount, int[] modeCounts) {
        if (bits < 0 || bits > 255 || theme < 0 || theme >= themeCount || theme > 15
                || modes == null || modeCounts == null || modes.length != modeCounts.length) return null;
        StringBuilder out = new StringBuilder("CV1-");
        out.append(Character.forDigit((bits >>> 4) & 15, 16));
        out.append(Character.forDigit(bits & 15, 16));
        out.append(Character.forDigit(theme, 16));
        for (int i = 0; i < modes.length; i++) {
            if (modes[i] < 0 || modes[i] > 9 || modes[i] >= modeCounts[i]) return null;
            out.append((char)('0' + modes[i]));
        }
        return out.append(neon ? '1' : '0').toString();
    }

    private static int hex(char c) {
        if (c >= '0' && c <= '9') return c - '0';
        if (c >= 'a' && c <= 'f') return c - 'a' + 10;
        if (c >= 'A' && c <= 'F') return c - 'A' + 10;
        return -1;
    }
}
