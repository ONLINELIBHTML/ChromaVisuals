package net.developer.chromavisuals.module.visuals;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.developer.chromavisuals.client.render.WorldDraw;
import net.minecraft.client.Camera;

/** Camera-facing geometric silhouettes shared only by the local combat effects. */
final class ImpactGlyphs {
    static final int CRYSTAL = 0, STAR = 1, HEART = 2, CROSS = 3;

    private float rightX, rightY, rightZ, upX, upY, upZ;
    private float x, y, z, ux, uy, uz, vx, vy, vz;

    void camera(Camera camera) {
        var up = camera.upVector();
        var left = camera.leftVector();
        rightX = -left.x(); rightY = -left.y(); rightZ = -left.z();
        upX = up.x(); upY = up.y(); upZ = up.z();
    }

    void draw(WorldDraw.Frame f, VertexConsumer out, int shape, int tier,
              float x, float y, float z, float size, float angle, int color, float opacity) {
        if (!(size > 0.001f && opacity > 0.004f)) return;
        this.x = x; this.y = y; this.z = z;
        float cs = (float)Math.cos(angle) * size, sn = (float)Math.sin(angle) * size;
        ux = rightX * cs + upX * sn; uy = rightY * cs + upY * sn; uz = rightZ * cs + upZ * sn;
        vx = upX * cs - rightX * sn; vy = upY * cs - rightY * sn; vz = upZ * cs - rightZ * sn;
        int main = UiTheme.withAlpha(color, opacity * 0.88f);
        int shade = UiTheme.withAlpha(color, opacity * 0.48f);
        int bright = UiTheme.withAlpha(UiTheme.lerpColor(color, 0xFFFFFFFF, 0.42f), opacity);
        int clear = main & 0xFFFFFF;
        if (tier > 0 && shape != HEART) {
            // A compact, soft halo. Eco keeps only the readable silhouette.
            diamond(f, out, 1.65f, 1.8f, clear, shade);
        }
        switch (shape) {
            case STAR -> {
                diamond(f, out, 1.45f, 0.28f, clear, bright);
                diamond(f, out, 0.28f, 1.7f, bright, clear);
                diamond(f, out, 0.49f, 0.49f, main, bright);
            }
            case HEART -> {
                // Two faceted lobes, a central notch and a pointed lower silhouette.
                quad(f, out, -0.50f, 0.95f, bright, -1, 0.38f, main,
                        0, -1, shade, 0, 0.48f, bright);
                quad(f, out, 0.50f, 0.95f, bright, 1, 0.38f, main,
                        0, -1, shade, 0, 0.48f, bright);
            }
            case CROSS -> {
                quad(f, out, -1.1f, 0.25f, shade, 1.1f, 0.25f, bright,
                        1.1f, -0.25f, main, -1.1f, -0.25f, main);
                quad(f, out, -0.25f, 1.2f, shade, 0.25f, 1.2f, main,
                        0.25f, -1.2f, main, -0.25f, -1.2f, bright);
            }
            default -> {
                diamond(f, out, 0.78f, 1.30f, shade, bright);
                if (tier > 0) {
                    quad(f, out, 0, 1.3f, bright, 0.18f, 0, bright,
                            0, -1.3f, clear, -0.15f, 0, main);
                }
            }
        }
    }

    private void diamond(WorldDraw.Frame f, VertexConsumer out, float w, float h, int a, int b) {
        quad(f, out, -w, 0, a, 0, h, b, w, 0, a, 0, -h, b);
    }

    private void quad(WorldDraw.Frame f, VertexConsumer out,
                      float ax, float ay, int a, float bx, float by, int b,
                      float cx, float cy, int c, float dx, float dy, int d) {
        vertex(f, out, ax, ay, a); vertex(f, out, bx, by, b);
        vertex(f, out, cx, cy, c); vertex(f, out, dx, dy, d);
    }

    private void vertex(WorldDraw.Frame f, VertexConsumer out, float u, float v, int color) {
        out.addVertex(f.pose, x + ux * u + vx * v, y + uy * u + vy * v, z + uz * u + vz * v)
                .setColor(color);
    }

    static float smooth(float x) {
        x = Math.max(0, Math.min(1, x));
        return x * x * (3 - 2 * x);
    }

    static float easeOut(float t) {
        float u = 1 - Math.max(0, Math.min(1, t));
        return 1 - u * u * u;
    }

    static float envelope(float t, float attack, float release) {
        if (!(t > 0 && t < 1)) return 0;
        return smooth(t / attack) * (1 - smooth((t - release) / (1 - release)));
    }
}
