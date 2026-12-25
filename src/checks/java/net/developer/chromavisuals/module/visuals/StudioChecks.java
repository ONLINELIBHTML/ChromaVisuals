package net.developer.chromavisuals.module.visuals;

import net.developer.chromavisuals.client.gui.StudioBoard;

public final class StudioChecks {
    public static void main(String[] args) {
        checkWingGeometry();
        checkStudioComparison();
        assert NeonPalette.slot(null)==0;
        assert NeonPalette.slot("mc.funtime.su:25565")==1;
        assert NeonPalette.slot("play.holyworld.me")==2;
        assert NeonPalette.slot("reallyworld.ru.")==3;
        assert NeonPalette.slot("fakefuntime.su")==4;
        var meter = new net.developer.chromavisuals.client.FrameMeter();
        meter.start();
        meter.frame(1,true);
        meter.frame(2,false);
        meter.frame(50_000_000_001L,true);
        assert meter.running() && meter.seconds()==20;
        for (int i=1;i<=1000;i++) meter.frame(50_000_000_001L+i*20_000_000L,true);
        assert !meter.running() && meter.result().equals("50 FPS  ·  P95/P99 20/20 ms  ·  50ms+: 0");
        meter.start();
        meter.frame(1,true);
        meter.frame(20_000_000_001L,true);
        assert meter.result().equals("0 FPS  ·  P95/P99 1000+/1000+ ms  ·  50ms+: 1");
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
