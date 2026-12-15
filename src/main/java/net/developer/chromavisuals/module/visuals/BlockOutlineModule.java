package net.developer.chromavisuals.module.visuals;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ColorSetting;
import net.developer.chromavisuals.api.module.ModeSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.client.render.WorldDraw;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.BlockOutlineRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Своя обводка блока под прицелом: цвет (или перелив), толщина, полупрозрачная заливка граней
 * и плавное "перетекание" рамки между блоками.
 */
public class BlockOutlineModule extends Module {

    public static BlockOutlineModule INSTANCE;

    private final ModeSetting colorMode = register(new ModeSetting("Color Mode",
            "Static color, rainbow that changes over time, or the HUD accent color",
            new String[]{"Static", "Chroma", "Accent"}, 0));
    private final ColorSetting color = register(new ColorSetting("Color", "Outline color", 255, 255, 255, 230));
    private final NumberSetting width = register(new NumberSetting("Width", "Line thickness", 1, 10, 0.5f, 3, " px"));
    private final BooleanSetting fill = register(new BooleanSetting("Fill", "Fill the block faces with a light tint", true));
    private final NumberSetting fillOpacity = register(new NumberSetting("Fill Opacity", "How visible the fill is", 2, 80, 1, 14, "%"));
    private final BooleanSetting smooth = register(new BooleanSetting("Smooth Move",
            "The outline glides to the next block instead of jumping", true));

    private AABB shown;
    private long lastNanos;

    public BlockOutlineModule() {
        super("Block Outline", "A custom outline for the block you look at: color, rainbow, thickness and fill",
                Category.VISUALS, false);
        INSTANCE = this;
        LevelRenderEvents.BEFORE_BLOCK_OUTLINE.register(this::onOutline);
    }

    private int outlineColor() {
        int a = this.color.a();
        return switch (this.colorMode.index()) {
            case 1 -> WorldDraw.chroma(1.5f, 0f, a);
            case 2 -> WorldDraw.withAlpha(net.developer.chromavisuals.client.gui.components.UiTheme.hudAccent(), a);
            default -> this.color.argb();
        };
    }

    private boolean onOutline(LevelRenderContext context, BlockOutlineRenderState state) {
        if (!this.isEnabled()) {
            return true;
        }

        PoseStack poseStack = context.poseStack();
        MultiBufferSource buffers = context.bufferSource();
        if (poseStack == null || !(buffers instanceof MultiBufferSource.BufferSource source) || state.shape().isEmpty()) {
            return true;
        }

        Vec3 cam = context.levelState().cameraRenderState.pos;
        BlockPos pos = state.pos();
        AABB target = state.shape().bounds().move(pos);

        long now = System.nanoTime();
        float dt = this.lastNanos == 0L ? 1f : Math.min(0.1f, (now - this.lastNanos) / 1e9f);
        this.lastNanos = now;
        if (!this.smooth.get() || this.shown == null || this.shown.getCenter().distanceToSqr(target.getCenter()) > 16) {
            this.shown = target;
        } else {
            float k = Math.min(1f, dt * 22f);
            this.shown = new AABB(
                    lerp(this.shown.minX, target.minX, k), lerp(this.shown.minY, target.minY, k), lerp(this.shown.minZ, target.minZ, k),
                    lerp(this.shown.maxX, target.maxX, k), lerp(this.shown.maxY, target.maxY, k), lerp(this.shown.maxZ, target.maxZ, k));
        }

        PoseStack.Pose pose = poseStack.last();
        int col = this.outlineColor();
        boolean exact = this.shown.equals(target);

        if (this.fill.get()) {
            VertexConsumer quads = source.getBuffer(RenderTypes.debugQuads());
            int fa = Math.round(this.fillOpacity.get() / 100f * 255f);
            WorldDraw.boxFaces(quads, pose, WorldDraw.rel(this.shown.inflate(0.002), cam), WorldDraw.withAlpha(col, fa));
            source.endBatch(RenderTypes.debugQuads());
        }

        VertexConsumer lines = source.getBuffer(RenderTypes.linesTranslucent());
        if (exact && state.shape().toAabbs().size() > 1) {
            // Сложная форма (ступени, забор...) - обводим каждую часть
            for (AABB part : state.shape().toAabbs()) {
                WorldDraw.boxEdges(lines, pose, WorldDraw.rel(part.move(pos).inflate(0.002), cam), col, this.width.get());
            }
        } else {
            WorldDraw.boxEdges(lines, pose, WorldDraw.rel(this.shown.inflate(0.002), cam), col, this.width.get());
        }
        source.endBatch(RenderTypes.linesTranslucent());
        return false;
    }

    private static double lerp(double a, double b, float t) {
        return a + (b - a) * t;
    }
}
