package net.developer.chromavisuals.module.visuals;

/**
 * One folded, feathered wing in shoulder-local coordinates. Immutable templates
 * are shared by all frames; only the body orientation and flap change in game.
 * Each group of four vertices is one two-sided quad in the existing glow pass.
 */
public final class PrismWingMesh {
    public static final int BANDS = 9;
    public static final int SHADES = 4;
    private static final PrismWingMesh[] TIERS = {
            new PrismWingMesh(4), new PrismWingMesh(7), new PrismWingMesh(10)
    };

    public record Vertex(float out, float up, float back, int band, int shade) {}

    private final Vertex[] vertices;

    public static PrismWingMesh forTier(int tier) {
        return TIERS[Math.max(0, Math.min(TIERS.length - 1, tier))];
    }

    public int vertexCount() { return vertices.length; }
    public Vertex vertex(int i) { return vertices[i]; }

    private PrismWingMesh(int feathers) {
        vertices = new Vertex[4 * (2 * feathers + feathers - 1)];
        Vertex previousShoulder = null;
        int index = 0;
        for (int i = 0; i < feathers; i++) {
            float t = i / (float)(feathers - 1);
            int band = Math.round(t * (BANDS - 1));
            // The leading edge sweeps up to the wrist; the trailing tips form a fan.
            float ux = 0.86f * t;
            float uy = 0.04f + 0.40f * (float)Math.sin(2.04f * t) + 0.11f * t;
            float uz = 0.08f * t * t;
            float tx = 0.16f + 1.07f * t;
            float ty = -0.44f + 0.70f * t + 0.27f * t * t;
            float tz = 0.10f + 0.21f * t;
            float dx = tx - ux, dy = ty - uy;
            float length = (float)Math.sqrt(dx * dx + dy * dy);
            float halfWidth = (0.43f - 0.08f * t) / (feathers - 1);
            float wx = -dy * halfWidth / length, wy = dx * halfWidth / length;
            float mx = ux + 0.45f * dx, my = uy + 0.45f * dy;
            float mz = uz + 0.45f * (tz - uz);
            Vertex root = new Vertex(ux, uy, uz, band, 2);
            Vertex tip = new Vertex(tx, ty, tz, Math.min(BANDS - 1, band + 2), 2);
            Vertex ridge = new Vertex(mx, my, mz + 0.075f, band, 3);
            Vertex outer = new Vertex(mx + wx, my + wy, mz, band, 0);
            Vertex inner = new Vertex(mx - wx, my - wy, mz, band, 1);

            // Starting each face on its rim makes the triangulation cross the raised ridge.
            vertices[index++] = outer; vertices[index++] = tip;
            vertices[index++] = ridge; vertices[index++] = root;
            vertices[index++] = inner; vertices[index++] = root;
            vertices[index++] = ridge; vertices[index++] = tip;

            if (previousShoulder != null) {
                vertices[index++] = previousShoulder;
                vertices[index++] = root;
                vertices[index++] = below(root);
                vertices[index++] = below(previousShoulder);
            }
            previousShoulder = root;
        }
    }

    private static Vertex below(Vertex v) {
        return new Vertex(v.out(), v.up() - 0.027f, v.back() + 0.012f, v.band(), 0);
    }
}
