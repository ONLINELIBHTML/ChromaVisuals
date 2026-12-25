package net.developer.chromavisuals.client.render;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.developer.chromavisuals.module.visuals.NeonStudioModule;

/** Относительные координаты камеры. Слои рисуются в одном буфере с проверкой глубины. */
public final class LightMesh {
    private LightMesh() {}

    public static int segments() {
        return switch (NeonStudioModule.detailLevel()) {
            case 0 -> 24;
            case 1 -> 36;
            default -> 60;
        };
    }

    public static void arc(WorldDraw.Frame f, float x, float y, float z, float r, float width,
                           float start, float span, float slope, float alpha, int from, int to) {
        if (alpha <= 0 || r < 0.01f) return;
        int count = Math.max(4, Math.round(segments() * Math.abs(span) / 6.283185f));
        VertexConsumer v = f.glow();
        float dx = (float)Math.cos(start), dz = (float)Math.sin(start);
        float cs = (float)Math.cos(span / count), sn = (float)Math.sin(span / count);
        float px = x, py = y, pz = z, nx = 0, nz = 0;
        int last = 0;
        boolean closed = Math.abs(span) > 6.28f;
        for (int i = 0; i <= count; i++) {
            float t = i / (float)count;
            float w = width * (closed ? 1f : 0.12f + 0.88f * t);
            float cx = x + r * dx, cy = y + slope * (t - 0.5f), cz = z + r * dz;
            float wx = w * dx, wz = w * dz;
            float blend = closed ? 1 - Math.abs(2*t - 1) : t;
            int c = UiTheme.withAlpha(UiTheme.lerpColor(from, to, blend), alpha * (closed ? 1f : t));
            if (i > 0) {
                for (int side = -1; side <= 1; side += 2) {
                    v.addVertex(f.pose, px, py, pz).setColor(last);
                    v.addVertex(f.pose, cx, cy, cz).setColor(c);
                    v.addVertex(f.pose, cx + side*wx, cy, cz + side*wz).setColor(c & 0xFFFFFF);
                    v.addVertex(f.pose, px + side*nx, py, pz + side*nz).setColor(last & 0xFFFFFF);
                }
            }
            px = cx; py = cy; pz = cz; nx = wx; nz = wz; last = c;
            float tmp = dx*cs - dz*sn;
            dz = dx*sn + dz*cs;
            dx = tmp;
        }
    }

    public static void crystal(WorldDraw.Frame f, float x, float y, float z, float s, int color) {
        VertexConsumer v = f.glow();
        WorldDraw.quad(v, f.pose, x-s,y,z, x,y+s*2,z, x+s,y,z, x,y-s*2,z, color);
        WorldDraw.quad(v, f.pose, x,y,z-s, x,y+s*2,z, x,y,z+s, x,y-s*2,z, color);
    }
}
