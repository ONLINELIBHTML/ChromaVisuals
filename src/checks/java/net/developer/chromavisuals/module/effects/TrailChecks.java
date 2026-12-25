package net.developer.chromavisuals.module.effects;

public final class TrailChecks {
    private static final TrailHistory.Point[] OUT = new TrailHistory.Point[TrailHistory.MAX_POINTS];

    public static void main(String[] args) {
        TrailHistory h = new TrailHistory();
        h.sample(0, 0, 0, 0, 1000, 32, 0.10);
        h.sample(0.04, 0, 0, 16, 1000, 32, 0.10);
        assert h.snapshot(OUT) == 2; // sub-spacing render endpoint
        assert OUT[1].x() == 0.04 && OUT[1].at() == 16;
        h.sample(0.04, 0, 0, 100, 1000, 32, 0.10);
        assert h.snapshot(OUT) == 2 && OUT[1].at() == 16; // standing still must not refresh alpha
        h.sample(1.04, 0, 0, 120, 1000, 32, 0.10);
        assert h.snapshot(OUT) == 7 && OUT[6].x() == 1.04;
        for (int i=1; i<h.snapshot(OUT); i++) assert OUT[i].at() >= OUT[i-1].at();
        for (int i=1; i<=200; i++) h.sample(1.04 + i*0.14, 0, 0, 120 + i*5L, 10000, 32, 0.12);
        assert h.snapshot(OUT) == 32;
        h.sample(28.99, 0, 0, 1121, 10000, 16, 0.12);
        assert h.snapshot(OUT) <= 16;
        h.sample(100, 0, 0, 1200, 10000, 16, 0.10);
        assert h.snapshot(OUT) == 1 && OUT[0].x() == 100; // teleport
        h.sample(Double.NaN, 0, 0, 1201, 1000, 32, 0.10);
        assert h.snapshot(OUT) == 0;

        for (int i = 0; i < 10; i++) h.sample(50.0, i*.12, -100.0, i*50L, 1000, 32, 0.10);
        int count = h.snapshot(OUT);
        PrismTrailMesh mesh = new PrismTrailMesh();
        for (boolean prism : new boolean[]{false, true}) {
            mesh.prepare(OUT, count, 500, 1000, 50, 0, -100, 2f, 0, 0.85f, prism);
            assert mesh.size == count && mesh.alpha[0] == 0;
            assert mesh.alpha[count-1] > 0 && mesh.alpha[count-1] <= 0.85f;
            for (int i=0; i<count; i++) {
                assert Float.isFinite(mesh.x[i]) && Float.isFinite(mesh.y[i]) && Float.isFinite(mesh.z[i]);
                assert Float.isFinite(mesh.ax[i]) && Float.isFinite(mesh.ay[i]) && Float.isFinite(mesh.az[i]);
                assert mesh.glow[i] > mesh.core[i] && mesh.core[i] > 0;
                float unit = mesh.ux[i]*mesh.ux[i] + mesh.uy[i]*mesh.uy[i] + mesh.uz[i]*mesh.uz[i];
                assert Math.abs(unit - 1f) < 1.0e-4f;
                assert Math.abs(mesh.uy[i]) < 1.0e-4f; // vertical path still has lateral thickness
            }
        }
        assert PrismTrailMesh.fade(1, 1000, 1000) == 0;
        assert PrismTrailMesh.fade(1, 200, 1000) > PrismTrailMesh.fade(1, 800, 1000);
        assert Math.abs(Math.sin(PrismTrailMesh.phase(150, 200)) - Math.sin(PrismTrailMesh.phase(4150, 4200))) < 1.0e-5;
        assert Math.abs(Math.sin(PrismTrailMesh.phase(3999, 3999)) - Math.sin(PrismTrailMesh.phase(4000, 4000))) < 0.01;
        for (int tier=0; tier<=2; tier++) {
            int budget = (TrailHistory.pointLimit(tier, true)-1
                    + TrailHistory.otherSlots(tier)*(TrailHistory.pointLimit(tier, false)-1))
                    * PrismTrailMesh.quadsPerSegment(tier);
            assert budget <= new int[]{183, 890, 2180}[tier] : budget;
        }
    }
}
