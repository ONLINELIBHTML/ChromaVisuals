package net.developer.chromavisuals.client.render;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Модель существа в рамке на экране, как в инвентаре, но с заданными углами:
 * разворот тела, поворот головы относительно тела и наклон головы.
 */
public final class EntityPreview {

    private EntityPreview() {
    }

    /**
     * @param bodyYaw  разворот тела к зрителю (0 - лицом, плюс - вправо)
     * @param headYaw  поворот головы относительно тела, в градусах
     * @param pitch    наклон головы (минус - вверх)
     */
    public static void draw(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, float size,
                            LivingEntity entity, float bodyYaw, float headYaw, float pitch, float partial) {
        if (entity==null || !Float.isFinite(size) || size<=0 || x1<=x0 || y1<=y0) return;
        EntityRenderState state = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(entity)
                .createRenderState(entity, partial);
        if (state==null) return;
        state.shadowPieces.clear();
        state.outlineColor = 0;
        if (state instanceof LivingEntityRenderState living) {
            living.bodyRot = 180f + bodyYaw;
            living.yRot = headYaw;
            living.xRot = living.pose == Pose.FALL_FLYING ? 0f : pitch;
            float scale=Float.isFinite(living.scale) && living.scale>0f?living.scale:1f;
            living.boundingBoxWidth /= scale;
            living.boundingBoxHeight /= scale;
            living.scale = 1f;
        }
        Quaternionf rotation = new Quaternionf().rotateZ((float) Math.PI);
        Quaternionf camera = new Quaternionf();
        float h=Float.isFinite(state.boundingBoxHeight)?state.boundingBoxHeight:1f;
        Vector3f offset = new Vector3f(0f, h / 2f + 0.0625f, 0f);
        g.entity(state, size, offset, rotation, camera, x0, y0, x1, y1);
    }

    /** Подбирает масштаб так, чтобы существо целиком влезло в рамку. */
    public static float fitSize(LivingEntity entity, int w, int h) {
        float bw = Math.max(0.3f, entity.getBbWidth());
        float bh = Math.max(0.3f, entity.getBbHeight());
        return Math.max(2f, Math.min(h * 0.85f / bh, w * 0.85f / bw));
    }
}
