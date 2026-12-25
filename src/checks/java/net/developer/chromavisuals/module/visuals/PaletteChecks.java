package net.developer.chromavisuals.module.visuals;

public class PaletteChecks {
    public static void main(String[] args) {
        assert NeonPalette.server("PLAY.FUNTIME.SU:25565") == NeonPalette.EMBER;
        assert NeonPalette.server("hub.holyworld.me.") == NeonPalette.GLACIER;
        assert NeonPalette.server("mc.reallyworld.me") == NeonPalette.ORCHID;
        assert NeonPalette.server("notfuntime.su") == NeonPalette.AURORA;
        assert NeonPalette.server("holyworld.ru.example.com") == NeonPalette.AURORA;
        assert NeonPalette.server(null) == NeonPalette.AURORA;
        var b = new NeonPalette.Budget();
        for (int i = 0; i < 3; i++) assert b.sample(60) == 0;
        assert b.sample(60) == 1;
        for (int i = 0; i < 4; i++) b.sample(60);
        assert b.sample(60) == 2;
        assert b.sample(16) == 0;
    }
}
