package net.developer.chromavisuals.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.developer.chromavisuals.client.mixin.ItemStackRenderStateAccessor;
import net.developer.chromavisuals.client.mixin.LayerRenderStateAccessor;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import org.joml.Matrix4f;
import org.joml.Vector3fc;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Свечение вокруг предмета в руке (Hand Shader → Glow). По непрозрачным пикселям
 * текстуры предмета рисуются расширенные квадраты в аддитивном режиме: внутри их
 * закрывает сам предмет, а по краю остаётся мягкий ореол. Сетка пикселей кэшируется
 * для каждой текстуры, большие текстуры сводятся к сетке 32x32.
 */
public final class HandGlow {

    private static final int MAX_GRID = 32;
    private static final Map<SpriteContents, short[]> CACHE = new WeakHashMap<>();

    private HandGlow() {
    }

    /** Непрозрачные клетки: пары (x, y), сначала размер сетки. */
    private static short[] cells(SpriteContents contents) {
        return CACHE.computeIfAbsent(contents, c -> {
            int w = c.width();
            int h = c.height();
            int n = Math.min(MAX_GRID, Math.max(w, h));
            short[] tmp = new short[1 + n * n * 2];
            int k = 1;
            tmp[0] = (short) n;
            for (int gy = 0; gy < n; gy++) {
                for (int gx = 0; gx < n; gx++) {
                    boolean solid = false;
                    int x0 = gx * w / n;
                    int x1 = Math.max(x0 + 1, (gx + 1) * w / n);
                    int y0 = gy * h / n;
                    int y1 = Math.max(y0 + 1, (gy + 1) * h / n);
                    for (int y = y0; y < y1 && !solid; y++) {
                        for (int x = x0; x < x1 && !solid; x++) {
                            solid = !c.isTransparent(0, x, y);
                        }
                    }
                    if (solid) {
                        tmp[k++] = (short) gx;
                        tmp[k++] = (short) gy;
                    }
                }
            }
            return java.util.Arrays.copyOf(tmp, k);
        });
    }

    public static void submit(ItemStackRenderState state, PoseStack pose, SubmitNodeCollector collector,
                              int color, float size, int rings) {
        ItemStackRenderStateAccessor acc = (ItemStackRenderStateAccessor) state;
        ItemStackRenderState.LayerRenderState[] layers = acc.chromavisuals$layers();
        for (int i = 0; i < acc.chromavisuals$activeLayerCount() && i < layers.length; i++) {
            LayerRenderStateAccessor layer = (LayerRenderStateAccessor) layers[i];
            List<BakedQuad> quads = layer.chromavisuals$quads();
            if (quads == null || quads.isEmpty()) {
                continue;
            }
            float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE, minZ = Float.MAX_VALUE;
            float maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE, maxZ = -Float.MAX_VALUE;
            for (BakedQuad q : quads) {
                for (int v = 0; v < 4; v++) {
                    Vector3fc p = q.position(v);
                    minX = Math.min(minX, p.x());
                    minY = Math.min(minY, p.y());
                    minZ = Math.min(minZ, p.z());
                    maxX = Math.max(maxX, p.x());
                    maxY = Math.max(maxY, p.y());
                    maxZ = Math.max(maxZ, p.z());
                }
            }
            // только плоские предметы (мечи, инструменты); у блоков ореол не нужен
            if (maxZ - minZ > (maxX - minX) * 0.3f) {
                continue;
            }
            short[] cells = cells(quads.get(0).materialInfo().sprite().contents());
            int n = cells[0];
            if (cells.length < 3 || n <= 0) {
                continue;
            }
            final float fx = minX, fy = maxY, z = (minZ + maxZ) / 2f;
            final float cw = (maxX - minX) / n, ch = (maxY - minY) / n;
            final float ext = Math.max(cw, size * (maxX - minX));
            pose.pushPose();
            layer.chromavisuals$applyTransform(pose.last());
            collector.submitCustomGeometry(pose, WorldDraw.glowType(), (p, vc) -> draw(p, vc, cells, fx, fy, z, cw, ch, ext,
                    color, rings));
            pose.popPose();
        }
    }

    private static void draw(PoseStack.Pose p, VertexConsumer vc, short[] cells, float fx, float fy, float z,
                             float cw, float ch, float ext, int color, int rings) {
        Matrix4f m = p.pose();
        int r = (color >> 16) & 0xFF;
        int g = (color >> 8) & 0xFF;
        int b = color & 0xFF;
        for (int ring = 1; ring <= rings; ring++) {
            float e = ext * ring / rings;
            // сколько квадратов перекрывают точку у края: делим яркость, чтобы ореол не пересвечивался
            float overlap = (2f * e / cw + 1f);
            int a = Math.max(2, Math.min(255, Math.round(255f * 1.6f / (overlap * rings))));
            for (int i = 1; i + 1 < cells.length; i += 2) {
                float x0 = fx + cells[i] * cw - e;
                float x1 = fx + (cells[i] + 1) * cw + e;
                float y1 = fy - cells[i + 1] * ch + e;
                float y0 = fy - (cells[i + 1] + 1) * ch - e;
                vc.addVertex(m, x0, y0, z).setColor(r, g, b, a);
                vc.addVertex(m, x1, y0, z).setColor(r, g, b, a);
                vc.addVertex(m, x1, y1, z).setColor(r, g, b, a);
                vc.addVertex(m, x0, y1, z).setColor(r, g, b, a);
            }
        }
    }
}
