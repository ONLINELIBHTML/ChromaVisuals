package net.developer.chromavisuals.module.effects;

import net.developer.chromavisuals.module.visuals.LandingTracker;
import net.developer.chromavisuals.module.visuals.SwordArt;

/** Pure regressions for landing state, meteor geometry and procedural sword texture bounds. */
public final class VisualQaChecks {
    public static void main(String[] args) {
        landing();
        meteors();
        swords();
    }

    private static void landing() {
        LandingTracker f = new LandingTracker();
        assert f.sample(-20, true, false) == 0;
        assert f.sample(-20.5, true, false) == 0; // walking down a step is not a landing
        assert f.sample(-18, false, false) == 0;
        assert f.sample(-19, false, false) == 0;
        assert f.sample(-23, true, false) == 5;
        assert f.sample(-23, true, false) == 0;
        f.sample(-22, false, false);
        assert f.sample(100, true, false) == 0; // teleport
        f.sample(101, false, false);
        f.sample(104, false, true);
        assert f.sample(100, true, false) == 0; // suspended movement
        f.sample(Double.NaN, false, false);
        assert f.sample(-25, true, false) == 0;
        f.sample(-24, false, false);
        f.reset();
        assert f.sample(-30, true, false) == 0; // world/owner reset
    }

    private static void meteors() {
        assert ShootingStarPath.sample(0.7f, 0.7f, 0, 0, -0.4f, 0.8f, 0) == null;
        assert ShootingStarPath.sample(0.7f, 0.7f, 0, 0, -0.4f, 0.8f, -0.1f) == null;
        assert ShootingStarPath.sample(0.7f, 0.7f, 0, 0, -0.4f, 0.8f, 1.1f) == null;
        assert ShootingStarPath.sample(1, 0, 0, 1, 0, 0, 0.4f) == null; // collinear, no side vector
        assert ShootingStarPath.sample(Float.NaN, 0, 1, 0, -0.4f, 0, 0.4f) == null;
        float previousFade = 1;
        for (int i = 1; i < 110; i++) {
            float age = i / 100f;
            var trail = ShootingStarPath.sample(0.7f, 0.7f, 0, 0, -0.4f, 0.8f, age);
            assert trail != null;
            finite(trail.head()); finite(trail.tail()); finite(trail.side());
            assert Math.abs(length(trail.head()) - 70) < 0.001;
            assert Math.abs(length(trail.tail()) - 70) < 0.001;
            assert Math.abs(length(trail.side()) - 0.35) < 0.001;
            assert trail.fade() >= 0 && trail.fade() <= previousFade + 1e-6;
            previousFade = trail.fade();
        }
        assert previousFade < 0.04;
    }

    private static void finite(ShootingStarPath.Point p) {
        assert Float.isFinite(p.x()) && Float.isFinite(p.y()) && Float.isFinite(p.z());
    }

    private static double length(ShootingStarPath.Point p) {
        return Math.sqrt((double)p.x() * p.x() + (double)p.y() * p.y() + (double)p.z() * p.z());
    }

    private static void swords() {
        for (int i = 0; i < SwordArt.STYLES.length; i++) {
            for (int j = 0; j < SwordArt.PALETTES.length; j++) {
                for (int k = 0; k < SwordArt.MATERIALS.length; k++) {
                    var pixels = SwordArt.render(SwordArt.styleId(i), j, k, true, true, true, 16);
                    assert pixels.length == 16 * 16;
                    int visible = 0;
                    for (int pixel : pixels) {
                        int alpha = pixel >>> 24;
                        assert alpha == 0 || alpha == 255;
                        if (alpha == 255) visible++;
                    }
                    assert visible > 0 && visible < pixels.length;
                }
            }
        }
        for (int size : new int[]{32, 64, 128}) {
            assert SwordArt.render(0, 1, 4, true, true, false, size).length == size * size;
        }
        assert SwordArt.render(-10, -1, -1, true, true, false, 3).length == 16 * 16;
        assert SwordArt.render(100, 100, 100, true, true, false, 256).length == 128 * 128;
    }
}
