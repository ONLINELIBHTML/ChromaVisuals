package net.developer.chromavisuals.module.effects;

public class ProfileChecks {
    public static void main(String[] args) {
        var pressure=new PerformanceProfile.Pressure();
        pressure.sample(12,400,1000);
        assert pressure.cap(16)==4 && pressure.detail(2)==0;
        for(int i=0;i<4;i++) pressure.sample(30,500,1000);
        assert pressure.cap(16)==4;
        pressure.sample(30,500,1000);
        assert pressure.cap(16)==8;
        for(int i=0;i<5;i++) pressure.sample(30,500,1000);
        assert pressure.cap(16)==16;
        pressure.sample(60,950,1000);
        assert pressure.cap(16)==4 && pressure.cap(2)==1;
        String[] order = {"Balanced", "Performance", "Maximum FPS", "Adaptive", "Potato", "Laptop 4 GB"};
        var profiles = PerformanceProfile.values();
        assert profiles.length == order.length;
        for (var p : profiles) {
            assert p.label.equals(order[p.ordinal()]);
            assert p.detail >= 0 && p.detail <= 2 && p.particles > 0 && p.chunks >= 2;
            assert p.density > 0 && p.density <= 100;
        }
        var a = new PerformanceProfile.Adaptive();
        int d = 10;
        for (int i = 0; i < 5; i++) d = a.sample(15, 30, d, 4, 10);
        assert d == 10 && a.detail == 0;
        d = a.sample(15, 30, d, 4, 10);
        assert d == 9;
        for (int i = 0; i < 11; i++) d = a.sample(15, 30, d, 4, 10);
        assert d == 9;
        for (int i = 0; i < 100; i++) d = a.sample(15, 30, d, 4, 10);
        assert d == 4;
        for (int i = 0; i < 150; i++) d = a.sample(50, 30, d, 4, 10);
        assert d == 10 && a.detail == 2;
        for (int i = 0; i < 100; i++) d = a.sample(i % 2 == 0 ? 16 : 55, 30, d, 4, 10);
        assert d == 10 && a.detail == 2;
        assert a.sample(90, 60, 3, 6, 3) == 3;
    }
}
