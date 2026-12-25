package net.developer.chromavisuals.module.visuals;

/** Geometry and animation checks without starting the Minecraft client. */
public final class RuneHaloChecks {
    public static void main(String[] args) {
        assert RuneHaloMesh.forTier(-1) == RuneHaloMesh.forTier(0);
        assert RuneHaloMesh.forTier(8) == RuneHaloMesh.forTier(2);
        int[][] expected = {
                {60, 46, 18, 6},
                {90, 58, 24, 12},
                {120, 70, 24, 12}
        };
        for (int tier = 0; tier < 3; tier++) {
            RuneHaloMesh mesh = RuneHaloMesh.forTier(tier);
            for (int layer = 0; layer < RuneHaloMesh.LAYERS; layer++) {
                int vertices = mesh.vertexCount(layer);
                assert vertices == expected[tier][layer] * 4 : tier + "/" + layer + ": " + vertices;
                float outerRadius = 0;
                for (int i = 0; i < vertices; i++) {
                    var v = mesh.vertex(layer, i);
                    assert Float.isFinite(v.x()) && Float.isFinite(v.y()) && Float.isFinite(v.z());
                    assert v.band() >= 0 && v.band() < RuneHaloMesh.BANDS;
                    assert v.shade() >= 0 && v.shade() < RuneHaloMesh.SHADES;
                    float radius = (float)Math.hypot(v.x(), v.z());
                    assert radius < 1f;
                    outerRadius = Math.max(radius, outerRadius);
                    if (layer != RuneHaloMesh.SHARDS) assert v.y() == 0;
                }
                if (layer == RuneHaloMesh.RING) assert Math.abs(outerRadius - 0.976f) < 1e-4f;
                for (int i = 0; i < vertices; i += 4) {
                    assert area2(mesh.vertex(layer, i), mesh.vertex(layer, i + 1),
                            mesh.vertex(layer, i + 2)) > 1e-10f;
                    assert area2(mesh.vertex(layer, i), mesh.vertex(layer, i + 2),
                            mesh.vertex(layer, i + 3)) > 1e-10f;
                }
            }
        }

        assert Math.abs(RuneHaloMesh.expansion(0) - 0.18f) < 0.00001f;
        assert RuneHaloMesh.expansion(1) == 1;
        float prev = 0;
        for (int i = 0; i <= 100; i++) {
            float t = i / 100f;
            float size = RuneHaloMesh.expansion(t);
            assert size >= prev && size <= 1;
            prev = size;
            for (int layer = 0; layer < RuneHaloMesh.LAYERS; layer++) {
                float alpha = RuneHaloMesh.opacity(layer, t);
                assert Float.isFinite(alpha) && alpha >= 0 && alpha <= 1;
            }
        }

        for (int layer = 0; layer < RuneHaloMesh.LAYERS; layer++) {
            assert RuneHaloMesh.opacity(layer, -1) == 0;
            assert RuneHaloMesh.opacity(layer, 0) == 0;
            assert RuneHaloMesh.opacity(layer, 0.45f) > 0.99f;
            assert RuneHaloMesh.opacity(layer, 0.99f) < 0.01f;
            assert RuneHaloMesh.opacity(layer, 1) == 0;
            assert RuneHaloMesh.opacity(layer, 2) == 0;
            float last = 1;
            for (int i = 56; i <= 100; i++) {
                float alpha = RuneHaloMesh.opacity(layer, i / 100f);
                assert alpha <= last + 1e-6f;
                last = alpha;
            }
        }
        assert RuneHaloMesh.opacity(RuneHaloMesh.RING, 0.04f) > 0;
        assert RuneHaloMesh.opacity(RuneHaloMesh.GLYPHS, 0.04f) == 0;
        assert RuneHaloMesh.opacity(RuneHaloMesh.GLYPHS, 0.10f) > 0;
        assert RuneHaloMesh.opacity(RuneHaloMesh.CORE, 0.10f) == 0;
        assert RuneHaloMesh.opacity(RuneHaloMesh.SHARDS, 0.16f) == 0;
    }

    private static float area2(RuneHaloMesh.Vertex a, RuneHaloMesh.Vertex b, RuneHaloMesh.Vertex c) {
        float x = b.x() - a.x(), y = b.y() - a.y(), z = b.z() - a.z();
        float u = c.x() - a.x(), v = c.y() - a.y(), w = c.z() - a.z();
        float i = y * w - z * v, j = z * u - x * w, k = x * v - y * u;
        return i * i + j * j + k * k;
    }
}
