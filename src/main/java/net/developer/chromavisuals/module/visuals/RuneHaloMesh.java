package net.developer.chromavisuals.module.visuals;

import java.util.ArrayList;
import java.util.List;

/** Original, normalized geometric seal for the Runes jump halo. Created once per detail tier. */
final class RuneHaloMesh {
    static final int RING = 0, GLYPHS = 1, CORE = 2, SHARDS = 3, LAYERS = 4;
    static final int BANDS = 9, SHADES = 4;
    private static final double TAU = 2 * Math.PI;

    // Six invented angular sigils. Coordinates are (tangential, radial), relative to a glyph.
    private static final float[][] SIGILS = {
            {-1,-1,0,1, 0,1,1,-1, -0.55f,-0.12f,0.55f,-0.12f},
            {-1,0,0,1, 0,1,1,0, 1,0,0,-1, 0,-1,-1,0},
            {-1,-1,-1,1, -1,1,1,1, 1,1,0,-0.15f, 0,-0.15f,1,-1},
            {-1,1,0,0, 1,1,0,0, 0,0,0,-1},
            {-1,0,-1,-1, -1,-1,1,1, 1,1,1,0, 0,-1,0,1},
            {-1,-1,0,-0.3f, 0,-0.3f,1,-1, -1,1,0,0.3f, 0,0.3f,1,1}
    };

    private static final RuneHaloMesh[] TIERS = {
            new RuneHaloMesh(0), new RuneHaloMesh(1), new RuneHaloMesh(2)
    };

    record Vertex(float x, float y, float z, int band, int shade) {}
    private final Vertex[][] layers = new Vertex[LAYERS][];

    static RuneHaloMesh forTier(int tier) {
        return TIERS[Math.max(0, Math.min(2, tier))];
    }

    int vertexCount(int layer) { return layers[layer].length; }
    Vertex vertex(int layer, int i) { return layers[layer][i]; }

    private RuneHaloMesh(int tier) {
        List<Vertex> points = new ArrayList<>();
        int segments = 24 + 12 * tier;
        // Feathered outer ring. The core is bright; both edges fade to transparency.
        for (int i = 0; i < segments; i++) {
            double a = TAU * i / segments, b = TAU * (i + 1) / segments;
            Vertex aCore = polar(0.94f, a, 2), bCore = polar(0.94f, b, 2);
            quad(points, aCore, bCore, polar(0.904f, b, 0), polar(0.904f, a, 0));
            quad(points, aCore, bCore, polar(0.976f, b, 0), polar(0.976f, a, 0));
        }
        int ticks = 12 + 6 * tier;
        for (int i = 0; i < ticks; i++) {
            double a = TAU * i / ticks;
            stroke(points, polar(i % (ticks / 6) == 0 ? 0.85f : 0.877f, a, 2),
                    polar(0.903f, a, 3), 0.007f);
        }
        save(RING, points);

        // Six interrupted inner arcs framing the angular sigils.
        for (int i = 0; i < 6; i++) {
            double a = TAU * i / 6;
            double span = TAU / 6 * 0.75;
            int cuts = 3 + tier;
            for (int j = 0; j < cuts; j++) {
                double lo = a - span / 2 + span * j / cuts;
                double hi = a - span / 2 + span * (j + 1) / cuts;
                stroke(points, polar(0.63f, lo, 2), polar(0.63f, hi, 2), 0.008f);
            }
            float[] glyph = SIGILS[i];
            for (int j = 0; j < glyph.length; j += 4) {
                stroke(points, glyphPoint(a, glyph[j], glyph[j + 1], 3),
                        glyphPoint(a, glyph[j + 2], glyph[j + 3], 3), 0.009f);
            }
            // Tangential separators preserve the sixfold rhythm at every tier.
            double sep = a + TAU / 12;
            quad(points, polar(0.82f, sep, 1), polar(0.77f, sep + 0.025, 3),
                    polar(0.72f, sep, 1), polar(0.77f, sep - 0.025, 3));
            if (tier > 0) {
                stroke(points, polar(0.69f, a - 0.09, 1), polar(0.69f, a + 0.09, 2), 0.006f);
            }
            if (tier == 2) {
                stroke(points, polar(0.86f, a - 0.045, 1), polar(0.86f, a + 0.045, 2), 0.005f);
            }
        }
        save(GLYPHS, points);

        // A six-point prism outline with a small hexagonal aperture at its center.
        for (int i = 0; i < 12; i++) {
            double a = TAU * i / 12, b = TAU * (i + 1) / 12;
            stroke(points, polar(i % 2 == 0 ? 0.50f : 0.27f, a, i % 2 == 0 ? 3 : 1),
                    polar(i % 2 == 0 ? 0.27f : 0.50f, b, i % 2 == 0 ? 1 : 3), 0.012f);
        }
        for (int i = 0; i < 6; i++) {
            double a = TAU * i / 6, b = TAU * (i + 1) / 6;
            stroke(points, polar(0.15f, a, 2), polar(0.15f, b, 2), 0.009f);
            if (tier > 0) {
                stroke(points, polar(0.19f, a, 1), polar(0.25f, a, 2), 0.006f);
            }
        }
        save(CORE, points);

        // Small crossed translucent prisms, raised off the plane by the renderer.
        int shards = tier == 0 ? 3 : 6;
        for (int i = 0; i < shards; i++) {
            double a = TAU * i / shards;
            Vertex c = polar(0.89f, a, 3);
            Vertex top = new Vertex(c.x, 0.105f, c.z, c.band, 3);
            Vertex bottom = new Vertex(c.x, -0.032f, c.z, c.band, 0);
            float dx = (float)Math.cos(a) * 0.026f, dz = (float)Math.sin(a) * 0.026f;
            quad(points, bottom, side(c, -dz, dx), top, side(c, dz, -dx));
            quad(points, bottom, side(c, dx, dz), top, side(c, -dx, -dz));
        }
        save(SHARDS, points);
    }

    private void save(int layer, List<Vertex> points) {
        layers[layer] = points.toArray(Vertex[]::new);
        points.clear();
    }

    private static int band(double angle) {
        return Math.round((float)(0.5 + 0.5 * Math.cos(angle)) * (BANDS - 1));
    }

    private static Vertex polar(float radius, double a, int shade) {
        return new Vertex(radius * (float)Math.cos(a), 0, radius * (float)Math.sin(a), band(a), shade);
    }

    private static Vertex glyphPoint(double a, float tangential, float radial, int shade) {
        float c = (float)Math.cos(a), s = (float)Math.sin(a);
        float r = 0.765f + 0.065f * radial, t = 0.041f * tangential;
        return new Vertex(c * r - s * t, 0, s * r + c * t, band(a), shade);
    }

    private static Vertex side(Vertex p, float dx, float dz) {
        return new Vertex(p.x + dx, p.y, p.z + dz, p.band, 2);
    }

    private static void stroke(List<Vertex> points, Vertex a, Vertex b, float halfWidth) {
        float dx = b.x - a.x, dz = b.z - a.z;
        float k = halfWidth / (float)Math.sqrt(dx * dx + dz * dz);
        float nx = -dz * k, nz = dx * k;
        quad(points, offset(a, nx, nz), offset(b, nx, nz), offset(b, -nx, -nz), offset(a, -nx, -nz));
    }

    private static Vertex offset(Vertex p, float dx, float dz) {
        return new Vertex(p.x + dx, p.y, p.z + dz, p.band, p.shade);
    }

    private static void quad(List<Vertex> points, Vertex a, Vertex b, Vertex c, Vertex d) {
        points.add(a); points.add(b); points.add(c); points.add(d);
    }

    /** Ease-out expansion: the configured outer radius stays identical on all quality tiers. */
    static float expansion(float time) {
        float k = 1 - clamp(time);
        return 1 - 0.82f * k * k * k;
    }

    /** The seal forms from the rim inward; all groups fade gently to zero at expiry. */
    static float opacity(int layer, float time) {
        if (!(time > 0 && time < 1)) return 0;
        float delay = switch (layer) {
            case GLYPHS -> 0.055f;
            case CORE -> 0.12f;
            case SHARDS -> 0.17f;
            default -> 0;
        };
        return smooth((time - delay) / 0.15f) * (1 - smooth((time - 0.56f) / 0.44f));
    }

    private static float clamp(float x) { return Math.max(0, Math.min(1, x)); }
    private static float smooth(float x) {
        x = clamp(x);
        return x * x * (3 - 2 * x);
    }
}
