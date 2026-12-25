package net.developer.chromavisuals.module.visuals;

import java.util.Locale;

public enum NeonPalette {
    AURORA(0xAC79FF, 0x35EBDC),
    EMBER(0xFF649B, 0xFFB252),
    GLACIER(0x668AFF, 0x6FFFE7),
    ORCHID(0x9C76FF, 0xFF78CD);

    final int start;
    final int end;

    NeonPalette(int start, int end) {
        this.start = 0xFF000000 | start;
        this.end = 0xFF000000 | end;
    }

    public static int slot(String address) {
        if (address == null) return 0;
        return switch (server(address)) {
            case EMBER -> 1;
            case GLACIER -> 2;
            case ORCHID -> 3;
            default -> 4;
        };
    }

    static NeonPalette server(String address) {
        if (address == null) return AURORA;
        String host = address.toLowerCase(Locale.ROOT).split(":", 2)[0];
        if (host.endsWith(".")) host = host.substring(0, host.length() - 1);
        if (matches(host, "funtime.su")) return EMBER;
        if (matches(host, "holyworld.ru") || matches(host, "holyworld.me")) return GLACIER;
        if (matches(host, "reallyworld.ru") || matches(host, "reallyworld.me")) return ORCHID;
        return AURORA;
    }

    private static boolean matches(String host, String domain) {
        return host.equals(domain) || host.endsWith("." + domain);
    }

    // Один замер в секунду. После просадки возвращаем детали постепенно.
    static final class Budget {
        private int stable;
        private int detail;

        int sample(int fps) {
            if (fps < 25) {
                detail = 0;
                stable = 0;
            } else if (fps < 40) {
                detail = Math.min(detail, 1);
                stable = 0;
            } else if (fps >= (detail == 0 ? 40 : 56)) {
                if (++stable >= 4) {
                    detail = Math.min(2, detail + 1);
                    stable = 0;
                }
            } else {
                stable = 0;
            }
            return detail;
        }
    }
}
