package net.developer.chromavisuals.module.effects;

public class ProfileChecks {
    public static void main(String[] args) {
        // An intentional 30 FPS cap must not ratchet a 60-target Adaptive scene down.
        int cap30 = PerformanceProfile.effectiveTarget(60, 30, false);
        assert cap30 == 30 && PerformanceProfile.effectiveTarget(120, 240, true) == 30;
        assert PerformanceProfile.effectiveTarget(20, 240, true) == 20;
        assert PerformanceProfile.effectiveTarget(28, 10, false) == 10;
        var capped = new PerformanceProfile.Adaptive();
        int distance = 10;
        for (int i=0;i<80;i++) distance=capped.sample(30,cap30,distance,4,10);
        assert distance == 10 && capped.detail == 2;
        for (int i=0;i<80;i++) distance=capped.sample(12,cap30,distance,4,10);
        assert distance == 4 && capped.detail == 0;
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
