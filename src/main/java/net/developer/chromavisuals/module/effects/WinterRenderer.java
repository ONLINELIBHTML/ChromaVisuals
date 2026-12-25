package net.developer.chromavisuals.module.effects;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

/**
 * Рисует снежный покров и следы {@link WinterModule}: плоские полупрозрачные квадраты над землёй.
 *
 * Почему именно так (после исправления мерцания):
 * - тип отрисовки "beaconBeam" не применяет к слою направленное освещение по нормали - раньше
 *       яркость "плясала" при повороте камеры, из-за чего всё переливалось белым и серым;
 * - каждый квадрат выводится один раз (лицевой стороной вверх); раньше он дублировался
 *       в той же плоскости, и два слоя спорили друг с другом за пиксели;
 * - слой приподнят над землёй тем выше, чем дальше от камеры, - иначе из-за точности буфера глубины
 *       земля и снег "проедают" друг друга (Z-конфликт);
 * - яркость считается самим модом: уровень света клетки и время суток (ночью снег темнее).
 */
public final class WinterRenderer {

    private static final Identifier SNOW = Identifier.fromNamespaceAndPath("chromavisuals", "textures/effect/snow.png");
    private static final Identifier PRINT = Identifier.fromNamespaceAndPath("chromavisuals", "textures/effect/footprint.png");

    private static final float MAX_SNOW_ALPHA = 0.92f;
    private static final double MAX_DISTANCE = 40.0;

    private WinterRenderer() {
    }

    public static void register() {
        LevelRenderEvents.END_MAIN.register(WinterRenderer::onRender);
    }

    private static float brightness(int light, float daylight) {
        float block = ((light >> 4) & 0xF) / 15f;
        float sky = ((light >> 20) & 0xF) / 15f;
        return Math.max(0.16f, Math.min(1f, Math.max(block, sky * daylight)));
    }

    private static float daylight(Minecraft mc) {
        float t = (mc.level.getDefaultClockTime() % 24000L) / 24000f;
        float value = 0.5f + 0.75f * (float) Math.cos((t - 0.25f) * 2.0 * Math.PI);
        return Math.max(0.16f, Math.min(1f, value));
    }

    private static void onRender(LevelRenderContext context) {
        WinterModule module = WinterModule.INSTANCE;
        Minecraft mc = Minecraft.getInstance();

        if (module == null || !module.isEnabled() || mc.level == null || mc.player == null || !module.tracks(mc.level)) {
            return;
        }

        PoseStack poseStack = context.poseStack();
        MultiBufferSource buffers = context.bufferSource();

        if (poseStack == null || buffers == null) {
            return;
        }

        Vec3 cam = context.levelState().cameraRenderState.pos;
        PoseStack.Pose pose = poseStack.last();
        double maxDistSq = MAX_DISTANCE * MAX_DISTANCE;
        float daylight = daylight(mc);

        // ---- снежный покров ----
        RenderType snowType = RenderTypes.beaconBeam(SNOW, true);
        VertexConsumer snow = buffers.getBuffer(snowType);

        for (WinterModule.Patch patch : module.patches()) {
            double cx = patch.x + 0.5 - cam.x;
            double cz = patch.z + 0.5 - cam.z;
            double cy = patch.top - cam.y;
            double distSq = cx * cx + cz * cz + cy * cy;

            if (distSq > maxDistSq) {
                continue;
            }

            float alpha = module.depth(patch) * MAX_SNOW_ALPHA;

            if (alpha < 0.012f) {
                continue; // ещё совсем прозрачно - не рисуем
            }

            float bright = brightness(patch.light, daylight);
            float dist = (float) Math.sqrt(distSq);
            float lift = 0.02f + dist * 0.0016f;

            // Четыре варианта текстуры (по четвертям), чтобы покров не выглядел повторяющимся
            float u0 = (patch.variant & 1) * 0.5f;
            float v0 = ((patch.variant >> 1) & 1) * 0.5f;
            float x0 = (float) (patch.x - cam.x);
            float z0 = (float) (patch.z - cam.z);
            float y = (float) (cy + lift);

            // Углы по кругу так, чтобы лицевая сторона смотрела вверх
            quad(snow, pose,
                    x0, y, z0, x0, y, z0 + 1f, x0 + 1f, y, z0 + 1f, x0 + 1f, y, z0,
                    0.97f * bright, 0.98f * bright, bright, alpha,
                    u0, v0, u0 + 0.5f, v0 + 0.5f, patch.light);
        }

        flush(buffers, snowType);

        // ---- следы ----
        RenderType printType = RenderTypes.beaconBeam(PRINT, true);
        VertexConsumer prints = buffers.getBuffer(printType);
        float scale = module.printScale();
        float hw = 0.1f * scale;
        float hl = 0.2f * scale;

        for (WinterModule.Print print : module.prints()) {
            double dx = print.x - cam.x;
            double dz = print.z - cam.z;
            double dy = print.y - cam.y;
            double distSq = dx * dx + dz * dz + dy * dy;

            if (distSq > maxDistSq) {
                continue;
            }

            // Следы долго держатся и только в последней трети жизни медленно тают
            float age = (module.currentTick() - print.born) / (float) print.life;
            float fade = age < 0.66f ? 1f : Math.max(0f, 1f - (age - 0.66f) / 0.34f);
            float alpha = 0.66f * fade;

            if (alpha < 0.012f) {
                continue;
            }

            float bright = brightness(print.light, daylight);
            float dist = (float) Math.sqrt(distSq);
            // След лежит выше снега (иначе слои "слипаются"): тот же запас по расстоянию плюс отдельный зазор
            float lift = 0.02f + dist * 0.0016f + 0.02f + dist * 0.001f;

            double yaw = Math.toRadians(print.yaw);
            float fx = (float) -Math.sin(yaw);
            float fz = (float) Math.cos(yaw);
            float rx = (float) -Math.cos(yaw);
            float rz = (float) -Math.sin(yaw);

            float cx = (float) dx;
            float cz = (float) dz;
            float y = (float) (dy + lift);

            // Носок - "верх" текстуры (v = 0). Текстура нарисована как левая стопа (большой палец справа),
            // поэтому для правой ноги её зеркалим.
            float ul = print.left ? 0f : 1f;
            float ur = print.left ? 1f : 0f;

            // Обход: носок-лево, пятка-лево, пятка-право, носок-право - лицевая сторона вверх
            quad(prints, pose,
                    cx + fx * hl - rx * hw, y, cz + fz * hl - rz * hw,
                    cx - fx * hl - rx * hw, y, cz - fz * hl - rz * hw,
                    cx - fx * hl + rx * hw, y, cz - fz * hl + rz * hw,
                    cx + fx * hl + rx * hw, y, cz + fz * hl + rz * hw,
                    0.28f * bright, 0.36f * bright, 0.50f * bright, alpha,
                    ul, 0f, ur, 1f, print.light);
        }

        flush(buffers, printType);
    }

    private static void flush(MultiBufferSource buffers, RenderType type) {
        if (buffers instanceof MultiBufferSource.BufferSource source) {
            source.endBatch(type);
        }
    }

    private static void quad(VertexConsumer vc, PoseStack.Pose pose,
                             float ax, float ay, float az, float bx, float by, float bz,
                             float cx, float cy, float cz, float dx, float dy, float dz,
                             float r, float g, float b, float a,
                             float u0, float v0, float u1, float v1, int light) {
        vertex(vc, pose, ax, ay, az, r, g, b, a, u0, v0, light);
        vertex(vc, pose, bx, by, bz, r, g, b, a, u0, v1, light);
        vertex(vc, pose, cx, cy, cz, r, g, b, a, u1, v1, light);
        vertex(vc, pose, dx, dy, dz, r, g, b, a, u1, v0, light);
    }

    private static void vertex(VertexConsumer vc, PoseStack.Pose pose, float x, float y, float z,
                               float r, float g, float b, float a, float u, float v, int light) {
        // Лишние элементы (overlay/normal) формат игнорирует, а недостающих у "луча" нет
        vc.addVertex(pose, x, y, z)
                .setColor(r, g, b, a)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light)
                .setNormal(pose, 0f, 1f, 0f);
    }
}
