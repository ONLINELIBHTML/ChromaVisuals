package net.developer.chromavisuals.module.visuals;

import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.developer.chromavisuals.client.render.WorldDraw;

/** Draw a composed, counter-rotating rune seal with a single depth-tested glow buffer. */
final class RuneHaloRenderer {
    private final int[] palette = new int[RuneHaloMesh.BANDS * RuneHaloMesh.SHADES];

    void render(WorldDraw.Frame f, int tier, float x, float y, float z, float radius,
                float beat, float time, float alpha, int from, int to) {
        if (!(time > 0 && time < 1 && radius > 0 && alpha > 0)) return;
        RuneHaloMesh mesh = RuneHaloMesh.forTier(tier);
        float scale = radius * RuneHaloMesh.expansion(time) * (1 + 0.06f * Math.max(0, Math.min(1, beat)));
        var buffer = f.glow();

        for (int layer = 0; layer < RuneHaloMesh.LAYERS; layer++) {
            float opacity = alpha * RuneHaloMesh.opacity(layer, time);
            if (opacity < 0.004f) continue;
            palette(from, to, opacity);

            // The rim, inscriptions, and central emblem turn at different speeds.
            float angle = switch (layer) {
                case RuneHaloMesh.GLYPHS -> -1.55f * time;
                case RuneHaloMesh.CORE -> 2.1f * time;
                case RuneHaloMesh.SHARDS -> -0.85f * time;
                default -> 1.1f * time;
            };
            float cs = (float)Math.cos(angle), sn = (float)Math.sin(angle);
            float lift = layer == RuneHaloMesh.SHARDS
                    ? scale * (0.045f + 0.095f * (float)Math.sin(Math.PI * time))
                    : layer * 0.002f;
            for (int i = 0; i < mesh.vertexCount(layer); i++) {
                RuneHaloMesh.Vertex v = mesh.vertex(layer, i);
                float px = (v.x() * cs - v.z() * sn) * scale;
                float pz = (v.x() * sn + v.z() * cs) * scale;
                buffer.addVertex(f.pose, x + px, y + lift + v.y() * scale, z + pz)
                        .setColor(palette[v.band() * RuneHaloMesh.SHADES + v.shade()]);
            }
        }
    }

    private void palette(int from, int to, float opacity) {
        for (int i = 0; i < RuneHaloMesh.BANDS; i++) {
            int c = UiTheme.lerpColor(from, to, i / (float)(RuneHaloMesh.BANDS - 1));
            int light = UiTheme.lerpColor(c, (c & 0xFF000000) | 0xFFFFFF, 0.28f);
            int base = i * RuneHaloMesh.SHADES;
            palette[base] = c & 0xFFFFFF;
            palette[base + 1] = UiTheme.withAlpha(c, opacity * 0.32f);
            palette[base + 2] = UiTheme.withAlpha(c, opacity * 0.83f);
            palette[base + 3] = UiTheme.withAlpha(light, opacity);
        }
    }
}
