package net.developer.chromavisuals.module.hud;

public final class HudClarityChecks {
    public static void main(String[] args) {
        assert HudClarity.source(1, 8, true) == HudClarity.Source.NOTICE;
        assert HudClarity.source(0, 8, true) == HudClarity.Source.COMBO;
        assert HudClarity.source(-1, 1, true) == HudClarity.Source.MUSIC;
        assert HudClarity.source(-1, 1, false) == HudClarity.Source.STATS;
        // HUD stays inside every visible viewport, and a very narrow one omits it.
        for (int screen = 0; screen <= 2048; screen++) {
            int cap = HudClarity.cap(screen);
            if (screen < 80) { assert cap == 0; continue; }
            for (int text : new int[]{0, 17, 192, 1200}) {
                int width = HudClarity.goal(cap, text, 48);
                assert width <= Math.min(260, screen-16) && width >= 64;
                int x = (screen-width) / 2;
                assert x >= 8 && x+width <= screen-8;
                assert width - HudClarity.TEXT_X - 8 > 0;
            }
        }
        assert HudClarity.progressPixels(147, Double.NaN) == 0;
        assert HudClarity.progressPixels(147, -4) == 0;
        assert HudClarity.progressPixels(147, 50) == 147;
        assert HudClarity.progressPixels(20, 0.5) == 10;
        assert HudClarity.nextWidth(80, 140, 1, true) == 140;
        assert HudClarity.nextWidth(200, 140, 800_000_000L, false) == 140;
        // Time-based width smoothing should have the same endpoint at 30 and 120 FPS.
        float low = 64, high = 64;
        for (int i=0;i<15;i++) low = HudClarity.nextWidth(low, 224, 33_333_332L, false);
        for (int i=0;i<60;i++) high = HudClarity.nextWidth(high, 224, 8_333_333L, false);
        assert low > 220 && low <= 224 && Math.abs(low-high) < 0.01f;
    }
}
