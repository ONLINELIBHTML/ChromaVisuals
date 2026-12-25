package net.developer.chromavisuals.module.visuals;

import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.developer.chromavisuals.client.render.WorldDraw;
import net.minecraft.client.Camera;

/** Short-lived local hit feedback; silhouettes keep their shape from any view angle. */
final class ImpactSparksRenderer {
    private static final int SLOTS = 24;
    private static final float[] DX = new float[SLOTS], DZ = new float[SLOTS], LIFT = new float[SLOTS], SIZE = new float[SLOTS];
    static {
        for (int i = 0; i < SLOTS; i++) {
            double a = Math.PI * 2 * i / SLOTS;
            DX[i] = (float)Math.cos(a);
            DZ[i] = (float)Math.sin(a);
            LIFT[i] = 0.25f + 1.65f * ((i * 7 % SLOTS) / (float)(SLOTS - 1));
            SIZE[i] = 0.75f + 0.45f * ((i * 11 % SLOTS) / (float)(SLOTS - 1));
        }
    }
    private final ImpactGlyphs glyphs = new ImpactGlyphs();

    void render(WorldDraw.Frame f, Camera camera, int tier, int type, float x, float y, float z,
                float t, boolean crit, long seed, float brightness, int from, int to) {
        float opacity = brightness * ImpactGlyphs.envelope(t, 0.08f, 0.30f);
        if (opacity <= 0.004f) return;
        glyphs.camera(camera);
        var out = f.glow();
        float turn = (seed & 65535L) * (6.283185f / 65536f) + t * 0.38f;
        float cs = (float)Math.cos(turn), sn = (float)Math.sin(turn);
        float radius = (0.075f + 0.97f * ImpactGlyphs.easeOut(t)) * (crit ? 1.22f : 0.85f);
        int stride = tier == 0 ? 3 : tier == 1 ? 2 : 1;
        for (int i = 0; i < SLOTS; i += stride) {
            float dx = DX[i] * cs - DZ[i] * sn, dz = DX[i] * sn + DZ[i] * cs;
            float px = x + dx * radius, pz = z + dz * radius;
            float py = y + t * LIFT[i] - 1.22f * t * t;
            float size = (crit ? 0.095f : 0.067f) * SIZE[i] * (1 - 0.86f * t);
            int color = UiTheme.lerpColor(from, to, 0.5f + 0.5f * DX[i]);
            if (crit) color = UiTheme.lerpColor(color, 0xFFFFFFFF, 0.28f);
            float rotation = type == ImpactGlyphs.HEART ? 0.20f * DX[i] * (1 - t)
                    : turn * 0.7f + i * 0.55f + t * 1.45f;
            glyphs.draw(f, out, type, tier, px, py, pz, size, rotation, color, opacity);
        }
        if (crit && t < 0.34f) {
            float flash = brightness * ImpactGlyphs.smooth(t / 0.04f)
                    * (1 - ImpactGlyphs.smooth(t / 0.34f));
            glyphs.draw(f, out, ImpactGlyphs.STAR, 0, x, y, z,
                    0.17f * (1 + t), 0.25f, UiTheme.lerpColor(from, 0xFFFFFFFF, 0.58f), flash);
        }
    }
}
