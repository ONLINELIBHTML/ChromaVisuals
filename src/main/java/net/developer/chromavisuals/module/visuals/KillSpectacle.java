package net.developer.chromavisuals.module.visuals;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.developer.chromavisuals.client.render.WorldDraw;
import net.minecraft.client.Minecraft;

import java.util.Arrays;

/** Three original local death-site spectacles. No entity rendering, gameplay or network changes. */
final class KillSpectacle {
    static final int SUPERNOVA = 6, DISSOLVE = 7, ASCENSION = 8;
    private static final float TAU = 6.283185f;
    private static final float GOLDEN = 2.3999632f;
    private static final int CIRCLE = 48;
    private static final float[] COS = new float[CIRCLE + 1], SIN = new float[CIRCLE + 1];
    static {
        for (int i = 0; i <= CIRCLE; i++) {
            COS[i] = (float)Math.cos(TAU * i / CIRCLE);
            SIN[i] = (float)Math.sin(TAU * i / CIRCLE);
        }
    }

    private record Burst(double x, double y, double z, float height, float width,
                         int style, int amount, long birth, float turn, int from, int to) {}

    private final Burst[] bursts = new Burst[4];
    private final ImpactGlyphs glyphs = new ImpactGlyphs();
    private int next;
    private Object world;

    void clear() {
        Arrays.fill(bursts, null);
        world = null;
        next = 0;
    }

    void emit(Object level, double x, double y, double z, float height, float width, int style, int amount) {
        if (!Double.isFinite(x + y + z) || !Float.isFinite(height) || !Float.isFinite(width)) return;
        if (world != level) {
            clear();
            world = level;
        }
        long birth = System.nanoTime();
        bursts[next] = new Burst(x, y, z, Math.max(0.5f, Math.min(3.5f, height)),
                Math.max(0.42f, Math.min(1.35f, width)), style, amount, birth,
                (birth & 65535L) * (TAU / 65536f), NeonStudioModule.spectrum(0), NeonStudioModule.spectrum(1));
        next = (next + 1) % bursts.length;
    }

    void render(WorldDraw.Frame f) {
        Minecraft mc = Minecraft.getInstance();
        if (world == null) return;
        if (mc.level == null || mc.level != world) {
            clear();
            return;
        }
        if (mc.options.hideGui) return;
        int tier = Math.max(0, Math.min(2, NeonStudioModule.detailLevel()));
        float distance = 24 + 12 * tier;
        long now = System.nanoTime();
        boolean prepared = false;
        for (int i = 1; i <= 2 + tier; i++) {
            int slot = (next + bursts.length - i) % bursts.length;
            Burst b = bursts[slot];
            if (b == null) continue;
            float lifetime = switch (b.style) {
                case DISSOLVE -> 1_050_000_000f;
                case ASCENSION -> 1_200_000_000f;
                default -> 960_000_000f;
            };
            float t = (now - b.birth) / lifetime;
            if (t < 0 || t >= 1) {
                bursts[slot] = null;
                continue;
            }
            float alpha = ImpactGlyphs.envelope(t, 0.075f, 0.43f);
            if (alpha <= 0.004f) continue;
            float x = (float)(b.x - f.cam.x), y = (float)(b.y - f.cam.y), z = (float)(b.z - f.cam.z);
            if (x * x + y * y + z * z > distance * distance) continue;
            int count = Math.min(b.amount, tier == 0 ? 10 : tier == 1 ? 18 : 28);
            if (!prepared) {
                glyphs.camera(mc.gameRenderer.getMainCamera());
                prepared = true;
            }
            VertexConsumer vc = f.glow();
            switch (b.style) {
                case DISSOLVE -> dissolve(f, vc, b, tier, count, x, y, z, t, alpha);
                case ASCENSION -> ascend(f, vc, b, tier, count, x, y, z, t, alpha);
                default -> supernova(f, vc, b, tier, count, x, y, z, t, alpha);
            }
        }
    }

    private void supernova(WorldDraw.Frame f, VertexConsumer vc, Burst b, int tier, int count,
                           float x, float y, float z, float t, float alpha) {
        float scale = 0.78f + 0.34f * b.width;
        float radius = scale * (0.16f + 1.65f * ImpactGlyphs.easeOut(t));
        float width = 0.052f * (1 - 0.75f * t);
        ring(f, vc, tier, x, y, z, radius, width, 0, b.turn + t, b.from, b.to, alpha);
        if (tier > 0) {
            ring(f, vc, tier - 1, x, y, z, radius * 0.82f, width * 0.8f,
                    1.00f, -b.turn + t * 1.3f, b.to, b.from, alpha * 0.74f);
        }
        float center = alpha * (1 - ImpactGlyphs.smooth(t / 0.48f));
        glyphs.draw(f, vc, ImpactGlyphs.STAR, tier, x, y, z,
                0.12f + 0.20f * (1 - t), b.turn + t, b.to, center);

        // Tapered radial crystal rays on an evenly spaced sphere.
        for (int i = 0; i < count; i++) {
            float u = (i + 0.5f) / count;
            float dy = 1 - 2 * u;
            float h = (float)Math.sqrt(Math.max(0, 1 - dy * dy));
            float a = b.turn + i * GOLDEN;
            float dx = h * (float)Math.cos(a), dz = h * (float)Math.sin(a);
            float head = radius * (0.76f + 0.18f * ((i * 7 % count) / (float)count));
            float tail = Math.max(0, head - scale * (0.15f + 0.32f * (1 - t)));
            float point = head + 0.08f * (1 - t);
            float wing = 0.045f * scale * (1 - 0.7f * t);
            float sideX = -(float)Math.sin(a) * wing, sideZ = (float)Math.cos(a) * wing;
            int tint = UiTheme.lerpColor(b.from, b.to, u);
            int ray = UiTheme.withAlpha(tint, alpha * 0.83f);
            int tip = UiTheme.withAlpha(UiTheme.lerpColor(tint, 0xFFFFFFFF, 0.45f), alpha * 0.40f);
            vc.addVertex(f.pose, x + dx * tail, y + dy * tail, z + dz * tail).setColor(ray & 0xFFFFFF);
            vc.addVertex(f.pose, x + dx * head - sideX, y + dy * head, z + dz * head - sideZ).setColor(ray);
            vc.addVertex(f.pose, x + dx * point, y + dy * point, z + dz * point).setColor(tip);
            vc.addVertex(f.pose, x + dx * head + sideX, y + dy * head, z + dz * head + sideZ).setColor(ray);
            if (tier == 2 && (i & 1) == 0) {
                glyphs.draw(f, vc, ImpactGlyphs.CRYSTAL, 0, x + dx * point, y + dy * point,
                        z + dz * point, 0.064f * (1 - t), a, tint, alpha * 0.75f);
            }
        }
    }

    private void dissolve(WorldDraw.Frame f, VertexConsumer vc, Burst b, int tier, int count,
                          float x, float y, float z, float t, float alpha) {
        for (int i = 0; i < count; i++) {
            float u = (i + 0.5f) / count;
            float q = (i * 11 % count) / (float)count;
            float a = b.turn + i * GOLDEN + t * (0.55f + q * 0.6f);
            float r = b.width * (0.27f + 0.14f * q)
                    + (0.28f + 0.55f * q) * ImpactGlyphs.easeOut(t);
            float px = x + r * (float)Math.cos(a), pz = z + r * (float)Math.sin(a);
            float py = y + (u - 0.5f) * b.height + t * (0.35f + 0.55f * q);
            float opacity = alpha * ImpactGlyphs.smooth((t - 0.12f * q) / 0.12f);
            float size = (0.075f + 0.075f * q) * (1 - 0.84f * t);
            int tint = UiTheme.lerpColor(b.from, b.to, u);
            glyphs.draw(f, vc, ImpactGlyphs.CRYSTAL, tier, px, py, pz, size, a, tint, opacity);
        }
    }

    private void ascend(WorldDraw.Frame f, VertexConsumer vc, Burst b, int tier, int count,
                        float x, float y, float z, float t, float alpha) {
        float lift = y - b.height * 0.45f + t * b.height * 0.57f;
        float height = b.height * (0.42f + 0.88f * ImpactGlyphs.easeOut(t));
        float radius = b.width * (0.80f - 0.24f * t);
        float turn = b.turn + t * 3.25f;
        float span = TAU * 1.30f;
        int segments = tier == 0 ? 12 : tier == 1 ? 18 : 24;
        helix(f, vc, segments, x, lift, z, radius, height, turn, span, alpha, b.from, b.to);
        helix(f, vc, segments, x, lift, z, radius, height, turn + TAU * 0.5f, span, alpha * 0.79f, b.to, b.from);

        if (tier > 0) {
            float crownAlpha = alpha * ImpactGlyphs.smooth((t - 0.15f) / 0.24f);
            ring(f, vc, 0, x, lift + height, z, radius * (0.42f + 0.15f * (1 - t)),
                    0.028f, 0.0f, turn, b.to, b.from, crownAlpha * 0.8f);
        }
        for (int i = 0; i < count; i++) {
            float u = (i + 0.5f) / count;
            float a = turn + span * u + (i & 1) * TAU * 0.5f;
            float r = radius * (1 - 0.78f * u);
            float size = 0.085f * (1 - 0.62f * t) * (1 - 0.45f * u);
            float py = lift + height * u;
            glyphs.draw(f, vc, i % 3 == 0 ? ImpactGlyphs.STAR : ImpactGlyphs.CRYSTAL,
                    tier, x + r * (float)Math.cos(a), py, z + r * (float)Math.sin(a),
                    size, a, UiTheme.lerpColor(b.from, b.to, u), alpha * 0.88f);
        }
    }

    private static void helix(WorldDraw.Frame f, VertexConsumer vc, int segments, float x, float y, float z,
                              float radius, float height, float start, float span, float opacity, int from, int to) {
        float px = 0, py = 0, pz = 0, pwx = 0, pwz = 0;
        int prior = 0;
        for (int i = 0; i <= segments; i++) {
            float u = i / (float)segments, a = start + span * u;
            float cs = (float)Math.cos(a), sn = (float)Math.sin(a);
            float r = radius * (1 - 0.78f * u), w = 0.045f * (1 - 0.65f * u);
            float cx = x + cs * r, cy = y + height * u, cz = z + sn * r;
            float wx = cs * w, wz = sn * w;
            int color = UiTheme.withAlpha(UiTheme.lerpColor(from, to, u),
                    opacity * (float)Math.sin(Math.PI * u));
            if (i > 0) {
                for (int side = -1; side <= 1; side += 2) {
                    vc.addVertex(f.pose, px, py, pz).setColor(prior);
                    vc.addVertex(f.pose, cx, cy, cz).setColor(color);
                    vc.addVertex(f.pose, cx + wx * side, cy, cz + wz * side).setColor(color & 0xFFFFFF);
                    vc.addVertex(f.pose, px + pwx * side, py, pz + pwz * side).setColor(prior & 0xFFFFFF);
                }
            }
            px = cx; py = cy; pz = cz; pwx = wx; pwz = wz; prior = color;
        }
    }

    private static void ring(WorldDraw.Frame f, VertexConsumer vc, int tier, float x, float y, float z,
                             float r, float width, float tilt, float angle, int from, int to, float alpha) {
        if (alpha <= 0.004f || r <= width) return;
        int step = tier == 0 ? 3 : tier == 1 ? 2 : 1;
        float cs = (float)Math.cos(angle), sn = (float)Math.sin(angle);
        float vh = (float)Math.sin(tilt), vz = (float)Math.cos(tilt);
        for (int i = 0; i < CIRCLE; i += step) {
            int j = i + step;
            int a = UiTheme.withAlpha(UiTheme.lerpColor(from, to, (1 + COS[i]) * 0.5f), alpha);
            int b = UiTheme.withAlpha(UiTheme.lerpColor(from, to, (1 + COS[j]) * 0.5f), alpha);
            for (int side = -1; side <= 1; side += 2) {
                ringVertex(f, vc, x, y, z, r, i, cs, sn, vh, vz, a);
                ringVertex(f, vc, x, y, z, r, j, cs, sn, vh, vz, b);
                ringVertex(f, vc, x, y, z, r + width * side, j, cs, sn, vh, vz, b & 0xFFFFFF);
                ringVertex(f, vc, x, y, z, r + width * side, i, cs, sn, vh, vz, a & 0xFFFFFF);
            }
        }
    }

    private static void ringVertex(WorldDraw.Frame f, VertexConsumer vc, float x, float y, float z,
                                   float r, int i, float cs, float sn, float vh, float vz, int color) {
        float u = r * COS[i], v = r * SIN[i];
        float depth = v * vz;
        vc.addVertex(f.pose, x + u * cs - depth * sn, y + v * vh, z + u * sn + depth * cs).setColor(color);
    }
}
