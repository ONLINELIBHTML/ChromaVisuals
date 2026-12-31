package net.developer.chromavisuals.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.developer.chromavisuals.module.visuals.ChromaCapeModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.equipment.Equippable;

/**
 * Плащ ChromaVisuals на модели игрока. Ткань собирается из сетки полос: каждая следующая
 * полоса отклоняется чуть сильнее предыдущей, сверху вниз бежит мягкая волна, а поперёк
 * идёт лёгкая рябь. Поэтому плащ гнётся и колышется, а не болтается доской.
 */
public class ChromaCapeLayer extends RenderLayer<AvatarRenderState, PlayerModel> {

    /** Длина плаща и половина ширины в блоках (как у обычного: 16 и 10 пикселей). */
    private static final float LENGTH = 1.0f;
    private static final float HALF_W = 0.3125f;
    /** Половина толщины ткани. */
    private static final float HALF_T = 0.03f;

    public ChromaCapeLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
        super(parent);
    }

    /** Рисовать ли наш плащ для этого игрока (только для себя). */
    public static boolean drawsFor(AvatarRenderState state) {
        Minecraft mc = Minecraft.getInstance();
        return ChromaCapeModule.active() && mc.player != null && state.id == mc.player.getId();
    }

    @Override
    public void submit(PoseStack pose, SubmitNodeCollector collector, int light, AvatarRenderState state, float yRot, float xRot) {
        if (!drawsFor(state) || state.isInvisible || state.isSpectator) {
            return;
        }
        ItemStack chest = state.chestEquipment;
        if (chest.has(DataComponents.GLIDER)) {
            // с элитрами плащ прячется, как обычный
            return;
        }
        ChromaCapeModule m = ChromaCapeModule.INSTANCE;
        m.ensureTextures();

        int rows = m.rows();
        int cols = m.cols();
        float flutter = m.flutter();
        int style = m.styleIndex();
        float[][] chain = m.simulate(rows);
        float time = m.simTime() * 20f;
        float motion = m.motion();
        float[] py = new float[rows + 1];
        float[] pz = new float[rows + 1];
        // в ang сначала углы полос, за ними боковые сдвиги
        float[] ang = new float[(rows + 1) * 2];
        for (int i = 0; i <= rows; i++) {
            py[i] = chain[i][0];
            pz[i] = chain[i][1];
            ang[i] = chain[i][3];
            ang[rows + 1 + i] = chain[i][2];
        }

        pose.pushPose();
        try {
        this.getParentModel().body.translateAndRotate(pose);
        pose.translate(0f, 0f, 0.125f);
        if (wearsChestArmor(chest)) {
            pose.translate(0f, -0.053125f, 0.06875f);
        }

        final int s = style;
        collector.submitCustomGeometry(pose, RenderTypes.entityCutout(s == 3 ? ChromaCapeModule.IMAGE : ChromaCapeModule.CLOTH),
                (p, vc) -> cloth(p, vc, m, py, pz, ang, rows, cols, time, flutter, motion, s, light));
        if (m.showLogo()) {
            collector.submitCustomGeometry(pose, m.glowingLogo()
                            ? RenderTypes.entityTranslucentEmissive(ChromaCapeModule.LOGO)
                            : RenderTypes.entityTranslucent(ChromaCapeModule.LOGO),
                    (p, vc) -> logo(p, vc, py, pz, ang, rows, cols, time, flutter, motion, light));
        }
        } finally {
            pose.popPose();
        }
    }

    private static boolean wearsChestArmor(ItemStack chest) {
        Equippable eq = chest.get(DataComponents.EQUIPPABLE);
        return eq != null && eq.slot() == EquipmentSlot.CHEST && eq.assetId().isPresent();
    }

    /** Рябь поперёк ткани: сдвиг по нормали в точке (t, u). */
    private static float ripple(float t, float u, float time, float flutter, float motion) {
        return (float) Math.sin(time * 0.35f + u * 5.5f + t * 6.0f) * 0.022f * t * flutter * (0.35f + motion);
    }

    private static void cloth(PoseStack.Pose p, VertexConsumer vc, ChromaCapeModule m, float[] py, float[] pz, float[] ang,
                              int rows, int cols, float time, float flutter, float motion, int style, int light) {
        for (int i = 0; i < rows; i++) {
            float t0 = i / (float) rows;
            float t1 = (i + 1) / (float) rows;
            for (int j = 0; j < cols; j++) {
                float u0 = j / (float) cols;
                float u1 = (j + 1) / (float) cols;
                // наружная сторона (её видно со спины)
                quad(p, vc, m, py, pz, ang, i, t0, t1, u0, u1, HALF_T, time, flutter, motion, style, light, 1f, false);
                // внутренняя сторона, к спине игрока, темнее
                quad(p, vc, m, py, pz, ang, i, t0, t1, u0, u1, -HALF_T, time, flutter, motion, style, light, 0.55f, true);
            }
        }
        // кромка: боковые края и низ
        for (int i = 0; i < rows; i++) {
            float t0 = i / (float) rows;
            float t1 = (i + 1) / (float) rows;
            edge(p, vc, m, py, pz, ang, i, t0, t1, 0f, time, flutter, motion, style, light);
            edge(p, vc, m, py, pz, ang, i, t0, t1, 1f, time, flutter, motion, style, light);
        }
        bottom(p, vc, m, py, pz, ang, rows, cols, time, flutter, motion, style, light);
    }

    private static void logo(PoseStack.Pose p, VertexConsumer vc, float[] py, float[] pz, float[] ang,
                             int rows, int cols, float time, float flutter, float motion, int light) {
        for (int i = 0; i < rows; i++) {
            float t0 = i / (float) rows;
            float t1 = (i + 1) / (float) rows;
            // логотип занимает середину спины, лишние полосы не рисуем
            if (t1 < 0.15f || t0 > 0.66f) {
                continue;
            }
            for (int j = 0; j < cols; j++) {
                float u0 = j / (float) cols;
                float u1 = (j + 1) / (float) cols;
                quad(p, vc, null, py, pz, ang, i, t0, t1, u0, u1, HALF_T + 0.004f, time, flutter, motion, -1, light, 1f, false);
            }
        }
    }

    /** Точка ткани: {x, y, z, nx, ny, nz}. */
    private static float[] point(float[] py, float[] pz, float[] ang, int row, float frac, float u, float t, float offset,
                                 float time, float flutter, float motion) {
        float a0 = ang[row];
        float a1 = ang[Math.min(py.length - 1, row + 1)];
        float a = a0 + (a1 - a0) * frac;
        float y = py[row] + (py[Math.min(py.length - 1, row + 1)] - py[row]) * frac;
        float z = pz[row] + (pz[Math.min(pz.length - 1, row + 1)] - pz[row]) * frac;
        // нормаль ткани смотрит назад (от спины)
        float ny = -(float) Math.sin(a);
        float nz = (float) Math.cos(a);
        float d = offset + ripple(t, u, time, flutter, motion);
        int n = py.length;
        int next = Math.min(n - 1, row + 1);
        float sx = ang[n + row] + (ang[n + next] - ang[n + row]) * frac;
        float x = (u * 2f - 1f) * HALF_W + sx;
        return new float[]{x, y + ny * d, z + nz * d, 0f, ny, nz};
    }

    private static void quad(PoseStack.Pose p, VertexConsumer vc, ChromaCapeModule m, float[] py, float[] pz, float[] ang, int row,
                             float t0, float t1, float u0, float u1, float offset, float time, float flutter, float motion,
                             int style, int light, float bright, boolean inner) {
        float[] a = point(py, pz, ang, row, 0f, u0, t0, offset, time, flutter, motion);
        float[] b = point(py, pz, ang, row, 0f, u1, t0, offset, time, flutter, motion);
        float[] c = point(py, pz, ang, row, 1f, u1, t1, offset, time, flutter, motion);
        float[] d = point(py, pz, ang, row, 1f, u0, t1, offset, time, flutter, motion);
        float sign = inner ? -1f : 1f;
        // на спине картинка смотрит на того, кто стоит сзади, поэтому u зеркалим
        if (inner) {
            // Opposite normals alone do not reverse face winding on a culling pipeline.
            vertex(p, vc, d, 1f - u0, t1, color(m, style, t1, u0, time, bright), light, sign);
            vertex(p, vc, c, 1f - u1, t1, color(m, style, t1, u1, time, bright), light, sign);
            vertex(p, vc, b, 1f - u1, t0, color(m, style, t0, u1, time, bright), light, sign);
            vertex(p, vc, a, 1f - u0, t0, color(m, style, t0, u0, time, bright), light, sign);
        } else {
            vertex(p, vc, a, 1f - u0, t0, color(m, style, t0, u0, time, bright), light, sign);
            vertex(p, vc, b, 1f - u1, t0, color(m, style, t0, u1, time, bright), light, sign);
            vertex(p, vc, c, 1f - u1, t1, color(m, style, t1, u1, time, bright), light, sign);
            vertex(p, vc, d, 1f - u0, t1, color(m, style, t1, u0, time, bright), light, sign);
        }
    }

    private static void edge(PoseStack.Pose p, VertexConsumer vc, ChromaCapeModule m, float[] py, float[] pz, float[] ang, int row,
                             float t0, float t1, float u, float time, float flutter, float motion, int style, int light) {
        float[] a = point(py, pz, ang, row, 0f, u, t0, HALF_T, time, flutter, motion);
        float[] b = point(py, pz, ang, row, 0f, u, t0, -HALF_T, time, flutter, motion);
        float[] c = point(py, pz, ang, row, 1f, u, t1, -HALF_T, time, flutter, motion);
        float[] d = point(py, pz, ang, row, 1f, u, t1, HALF_T, time, flutter, motion);
        float nx = u < 0.5f ? -1f : 1f;
        float tu = u < 0.5f ? 0.995f : 0.005f;
        int col0 = color(m, style, t0, u, time, 0.8f);
        int col1 = color(m, style, t1, u, time, 0.8f);
        for (float[] v : new float[][]{a, b, c, d}) {
            v[3] = nx;
            v[4] = 0f;
            v[5] = 0f;
        }
        vertex(p, vc, a, tu, t0, col0, light, 1f);
        if (u < 0.5f) {
            // The left edge faces -X. Reverse winding without changing the quad diagonal or UVs.
            vertex(p, vc, d, tu, t1, col1, light, 1f);
            vertex(p, vc, c, tu, t1, col1, light, 1f);
            vertex(p, vc, b, tu, t0, col0, light, 1f);
        } else {
            vertex(p, vc, b, tu, t0, col0, light, 1f);
            vertex(p, vc, c, tu, t1, col1, light, 1f);
            vertex(p, vc, d, tu, t1, col1, light, 1f);
        }
    }

    private static void bottom(PoseStack.Pose p, VertexConsumer vc, ChromaCapeModule m, float[] py, float[] pz, float[] ang,
                               int rows, int cols, float time, float flutter, float motion, int style, int light) {
        int row = rows - 1;
        for (int j = 0; j < cols; j++) {
            float u0 = j / (float) cols;
            float u1 = (j + 1) / (float) cols;
            float[] a = point(py, pz, ang, row, 1f, u0, 1f, HALF_T, time, flutter, motion);
            float[] b = point(py, pz, ang, row, 1f, u1, 1f, HALF_T, time, flutter, motion);
            float[] c = point(py, pz, ang, row, 1f, u1, 1f, -HALF_T, time, flutter, motion);
            float[] d = point(py, pz, ang, row, 1f, u0, 1f, -HALF_T, time, flutter, motion);
            int col = color(m, style, 1f, (u0 + u1) / 2f, time, 0.8f);
            for (float[] v : new float[][]{a, b, c, d}) {
                v[3] = 0f;
                v[4] = 1f;
                v[5] = 0f;
            }
            vertex(p, vc, a, 1f - u0, 0.995f, col, light, 1f);
            vertex(p, vc, b, 1f - u1, 0.995f, col, light, 1f);
            vertex(p, vc, c, 1f - u1, 0.995f, col, light, 1f);
            vertex(p, vc, d, 1f - u0, 0.995f, col, light, 1f);
        }
    }

    private static int color(ChromaCapeModule m, int style, float t, float u, float time, float bright) {
        int c = style < 0 || m == null ? 0xFFFFFFFF : m.clothColor(style, t, u, time);
        if (bright >= 0.999f) {
            return c;
        }
        int r = Math.round(((c >> 16) & 0xFF) * bright);
        int g = Math.round(((c >> 8) & 0xFF) * bright);
        int b = Math.round((c & 0xFF) * bright);
        return (c & 0xFF000000) | r << 16 | g << 8 | b;
    }

    private static void vertex(PoseStack.Pose p, VertexConsumer vc, float[] v, float u, float t, int argb, int light, float sign) {
        vc.addVertex(p, v[0], v[1], v[2])
                .setColor(argb)
                .setUv(u, t)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light)
                .setNormal(p, v[3] * sign, v[4] * sign, v[5] * sign);
    }
}
