package net.developer.chromavisuals.module.visuals;

import net.developer.chromavisuals.client.gui.StudioBoard;

public final class StudioChecks {
    public static void main(String[] args) {
        checkWingGeometry();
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
        assert !meter.running() && meter.result().equals("50 FPS  •  P99 20 ms");
        meter.start();
        meter.frame(1,true);
        meter.frame(20_000_000_001L,true);
        assert meter.result().endsWith("1000+ ms");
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
            int[] pixels = new int[17];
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
