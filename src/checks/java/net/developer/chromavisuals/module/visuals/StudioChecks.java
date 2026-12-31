package net.developer.chromavisuals.module.visuals;

import net.developer.chromavisuals.client.gui.StudioBoard;

public final class StudioChecks {
    public static void main(String[] args) {
        checkColorFlow();
        checkWingGeometry();
        HatPatternChecks.main(args);
        checkStudioComparison();
        assert NeonPalette.slot(null)==0;
        assert NeonPalette.slot("mc.funtime.su:25565")==1;
        assert NeonPalette.slot("play.holyworld.me")==2;
        assert NeonPalette.slot("reallyworld.ru.")==3;
        assert NeonPalette.slot("fakefuntime.su")==4;
        checkBenchmark();
        LandingTracker tracker = new LandingTracker();
        assert tracker.sample(-20,true,false) == 0;
        assert tracker.sample(-18,false,false) == 0;
        assert tracker.sample(-19,false,false) == 0;
        assert tracker.sample(-23,true,false) == 5;
        assert tracker.sample(-23,true,false) == 0;
        tracker.sample(130,false,false);
        tracker.sample(-6,false,true);
        assert tracker.sample(-7,true,false) == 0;
        tracker.reset();
        assert tracker.sample(-40,true,false) == 0;
        for (int width : new int[]{170,250,317,318,359,360,480,540}) {
            StudioBoard b = new StudioBoard(width);
            int[] pixels = new int[StudioBoard.CONTROLS];
            for (int y=0;y<b.height();y++) {
                for (int x=0;x<width;x++) {
                    int id = b.hit(x,y);
                    if (id>=0) pixels[id]++;
                }
            }
            for (int area : pixels) assert area > 600;
            assert b.hit(-1,0)==-1;
            assert b.hit(width,0)==-1;
            assert b.hit(width/2,b.height())==-1;
        }
    }

    private static void checkColorFlow() {
        // A slow accent and shine, independent of the number of draw calls.
        long second = 1_000_000_000L;
        long cycle = Math.round((2.0 * Math.PI / 0.85) * second);
        assert NeonColorFlow.PERIOD_NANOS == cycle;
        for (long t : new long[]{-2 * second, -second, -1, 0, 1, second, 2 * second, cycle - 1, cycle, cycle + 1}) {
            float actual = NeonColorFlow.phase(t, true);
            assert Math.abs(actual - Math.sin(0.85 * ((double) t / second))) < 1e-6 : t;
            assert actual == NeonColorFlow.phase(t + cycle, true);
        }
        for (long t : new long[]{Long.MIN_VALUE, Long.MIN_VALUE + 1, -1, 0, 1, Long.MAX_VALUE - 1, Long.MAX_VALUE}) {
            float actual = NeonColorFlow.phase(t, true);
            assert Float.isFinite(actual) && Math.abs(actual) <= 1;
            assert NeonColorFlow.phase(t, false) == 0f;
        }
        for (int fps : new int[]{20, 40, 60, 144}) {
            float last = NeonColorFlow.phase(-second, true);
            for (int i = 1; i <= fps * 10; i++) {
                long t = i * second / fps - second;
                float next = NeonColorFlow.phase(t, true);
                assert Math.abs(next - last) <= (0.85 / fps) + 1e-6 : fps;
                last = next;
            }
        }
    }

    private static void checkBenchmark() {
        var meter = new net.developer.chromavisuals.client.FrameMeter();
        Object a = new Object(), b = new Object();
        long second = 1_000_000_000L;
        // Starting inside Studio is normal. Menu time and an interrupted warmup do not count.
        meter.start();
        meter.frame(0, false, a);
        meter.frame(second, true, a);
        meter.frame(2*second, true, a);
        meter.frame(3*second, false, a);
        meter.frame(50*second, true, a);
        meter.frame(51*second, true, a);
        assert meter.warmingUp() && meter.warmupSeconds() == 1 && meter.seconds() == 20;
        meter.frame(52*second, true, a);
        assert !meter.warmingUp() && meter.running() && meter.report().isEmpty();
        for (int i = 1; i <= 1000; i++) meter.frame(52*second + i*20_000_000L, true, a);
        assert meter.complete() && !meter.running();
        assert meter.result().equals("50 FPS  ·  P95/P99 20/20 ms  ·  50ms+: 0");
        assert meter.report().contains("1000 frames / 20.000 s; avg 50.00 FPS; P95 20 ms; P99 20 ms");

        // A single 21s foreground stall after warmup is *not* trimmed or hidden.
        meter.start();
        assert !meter.complete() && meter.report().isEmpty();
        meter.frame(0, true); // nanoTime may legitimately be zero or negative
        meter.frame(2*second, true);
        meter.frame(23*second, true);
        assert meter.result().equals("0 FPS  ·  P95/P99 >1000/>1000 ms  ·  50ms+: 1");
        assert meter.report().contains("1 frames / 21.000 s; avg 0.05 FPS");

        // Non-uniform data: nearest ranks, integer-ms bucket rounding, whole last frame.
        meter.start();
        long t = 2*second;
        meter.frame(0, true); meter.frame(t, true);
        for (int i=0; i<94; i++) meter.frame(t += 195_000_000L, true);
        for (int i=0; i<4; i++) meter.frame(t += 250_100_000L, true);
        for (int i=0; i<2; i++) meter.frame(t += 400_000_000L, true);
        assert meter.complete() && meter.result().contains("251/400 ms") && meter.result().endsWith("50ms+: 100");
        meter.start();
        meter.frame(-second, true); meter.frame(second, true);
        for (int i=1; i<=20; i++) meter.frame((i+1)*second, true);
        assert meter.result().contains("1000/1000 ms"); // exact 1s is not the overflow bucket

        // A different world can appear without any intervening HUD calls.
        meter.start();
        meter.frame(0, true, a); meter.frame(2*second, true, a); meter.frame(2*second + 10, true, a);
        meter.frame(90*second, true, b);
        assert !meter.complete() && !meter.running() && meter.result().contains("interrupted") && meter.report().isEmpty();
        meter.start();
        meter.frame(0, true, b); meter.frame(2*second, true, b); meter.frame(2*second+1, false, b);
        assert !meter.running() && !meter.complete() && meter.report().isEmpty();
    }

    private static void checkStudioComparison() {
        var sample = new net.developer.chromavisuals.client.gui.StudioComparison();
        int[] changes={0}, applied={-1};
        java.util.function.IntConsumer commit = id->{changes[0]++; applied[0]=id;};
        sample.select(-1);
        sample.select(9);
        sample.apply(commit);
        assert changes[0]==0 && sample.draft()==-1;
        for (int id=0;id<3;id++) {
            sample.select(id);
            assert sample.showingDraft() && sample.draft()==id;
            assert sample.mask(17)==new int[]{6,31,63}[id];
            assert sample.palette(1)==new int[]{2,0,3}[id];
            sample.side(false);
            assert sample.mask(17)==17 && sample.palette(1)==1;
            sample.side(true);
            sample.cancel();
            assert sample.mask(17)==17 && sample.palette(1)==1 && changes[0]==0;
        }
        sample.select(0);
        sample.select(2);
        // Probe the same UI paint path used in game in both languages; no live modules required.
        var labels=new java.util.ArrayList<String>();
        StudioBoard.Canvas canvas=new StudioBoard.Canvas() {
            public void box(int x,int y,int w,int h,int r,int c) { assert w>0 && h>0; }
            public void line(float x,float y,float u,float v,float w,int c) {
                assert Float.isFinite(x+y+u+v) && w>0;
            }
            public void text(String s,int x,int y,int width,int c,boolean bold) {
                assert width>0;
                labels.add(s);
            }
        };
        for (int width:new int[]{170,318,540}) {
            var board=new StudioBoard(width);
            sample.side(true);
            labels.clear();
            board.draw(canvas,true,-1,1,17,true,false,-1,0,sample,true);
            assert labels.contains("B: Nova") && labels.contains("Эскиз · 6/6") && labels.contains("Применить B");
            sample.side(false);
            labels.clear();
            board.draw(canvas,false,-1,1,17,true,true,-1,2,sample,false);
            assert labels.contains("A: current") && labels.contains("Sketch · 2/6") && labels.contains("4 GB · active");
        }
        sample.apply(commit);
        sample.apply(commit);
        assert changes[0]==1 && applied[0]==2 && sample.draft()==-1;
    }

    private static void checkWingGeometry() {
        int[] perWing = {44, 80, 116};
        assert PrismWingMesh.forTier(-1) == PrismWingMesh.forTier(0);
        assert PrismWingMesh.forTier(3) == PrismWingMesh.forTier(2);
        for (int tier = 0; tier < perWing.length; tier++) {
            var mesh = PrismWingMesh.forTier(tier);
            assert mesh.vertexCount() == perWing[tier];
            float farTip = 0;
            for (int i = 0; i < mesh.vertexCount(); i++) {
                var v = mesh.vertex(i);
                assert Float.isFinite(v.out()) && Float.isFinite(v.up()) && Float.isFinite(v.back());
                assert v.band() >= 0 && v.band() < PrismWingMesh.BANDS;
                assert v.shade() >= 0 && v.shade() < PrismWingMesh.SHADES;
                farTip = Math.max(farTip, v.out());
            }
            // Same outer span on every tier: low detail removes facets, not the silhouette.
            assert Math.abs(farTip - 1.23f) < 0.001f;
            for (int i = 0; i < mesh.vertexCount(); i += 4) {
                assert area2(mesh.vertex(i), mesh.vertex(i + 1), mesh.vertex(i + 2)) > 1e-9f;
                assert area2(mesh.vertex(i), mesh.vertex(i + 2), mesh.vertex(i + 3)) > 1e-9f;
            }
        }
    }

    private static float area2(PrismWingMesh.Vertex a, PrismWingMesh.Vertex b, PrismWingMesh.Vertex c) {
        float x = b.out() - a.out(), y = b.up() - a.up(), z = b.back() - a.back();
        float u = c.out() - a.out(), v = c.up() - a.up(), w = c.back() - a.back();
        float i = y * w - z * v, j = z * u - x * w, k = x * v - y * u;
        return i * i + j * j + k * k;
    }
}
