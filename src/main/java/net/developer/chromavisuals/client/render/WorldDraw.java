package net.developer.chromavisuals.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;

/**
 * Общий помощник для рисования в мире: линии, рёбра и грани коробок, полупрозрачные квадраты.
 * Модули регистрируют {@link Layer}; слои вызываются раз в кадр после основного рендера мира.
 * Все координаты, которые получают методы, - относительно камеры (x - cam.x и т.д.).
 */
public final class WorldDraw {

    /** Слой рисования модуля. Вызывается каждый кадр - сам проверяет, включён ли модуль. */
    public interface Layer {
        void render(Frame frame);
    }

    /** Данные кадра для слоя. */
    public static final class Frame {
        public PoseStack.Pose pose;
        public MultiBufferSource.BufferSource buffers;
        public Vec3 cam;
        public float partial;

        // При смене RenderType общий буфер Minecraft может завершить предыдущий пакет.
        private VertexConsumer active;
        private VertexConsumer lines;
        private VertexConsumer quads;
        private VertexConsumer glow;

        /** Полупрозрачные линии (с проверкой глубины). */
        public VertexConsumer lines() {
            if (this.lines == null || active != this.lines) {
                active = this.lines = this.buffers.getBuffer(RenderTypes.linesTranslucent());
            }
            return this.lines;
        }

        /** Полупрозрачные цветные квадраты (POSITION_COLOR). */
        public VertexConsumer quads() {
            if (this.quads == null || active != this.quads) {
                active = this.quads = this.buffers.getBuffer(RenderTypes.debugQuads());
            }
            return this.quads;
        }

        /** Светящиеся (аддитивные) квадраты без тумана - для неба, сияния, визуализатора. */
        public VertexConsumer glow() {
            if (this.glow == null || active != this.glow) {
                active = this.glow = this.buffers.getBuffer(glowType());
            }
            return this.glow;
        }

        void finish() {
            try {
                end(RenderTypes.debugQuads(), this.quads);
                if (this.glow != null) end(glowType(), this.glow);
                end(RenderTypes.linesTranslucent(), this.lines);
            } finally {
                // Never carry a cached consumer or render context over into the next pass.
                active = lines = quads = glow = null;
                buffers = null;
                pose = null;
                cam = null;
            }
        }

        private void end(RenderType type, VertexConsumer used) {
            if (used != null) {
                this.buffers.endBatch(type);
            }
        }
    }

    private static RenderType glowType;

    /** Аддитивное свечение: цвет складывается с фоном, туман не применяется, глубина не пишется. */
    public static RenderType glowType() {
        if (glowType == null) {
            com.mojang.blaze3d.pipeline.RenderPipeline pipeline = com.mojang.blaze3d.pipeline.RenderPipeline
                    .builder(net.minecraft.client.renderer.RenderPipelines.MATRICES_PROJECTION_SNIPPET)
                    .withLocation(net.minecraft.resources.Identifier.fromNamespaceAndPath("chromavisuals", "pipeline/glow"))
                    .withVertexShader("core/position_color")
                    .withFragmentShader("core/position_color")
                    .withColorTargetState(new com.mojang.blaze3d.pipeline.ColorTargetState(
                            com.mojang.blaze3d.pipeline.BlendFunction.LIGHTNING))
                    .withVertexFormat(com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_COLOR,
                            com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS)
                    .withDepthStencilState(new com.mojang.blaze3d.pipeline.DepthStencilState(
                            com.mojang.blaze3d.platform.CompareOp.LESS_THAN_OR_EQUAL, false))
                    .withCull(false)
                    .build();
            glowType = RenderType.create("chromavisuals_glow",
                    net.minecraft.client.renderer.rendertype.RenderSetup.builder(pipeline).createRenderSetup());
        }
        return glowType;
    }

    private static final Logger LOG = LoggerFactory.getLogger("ChromaVisuals/WorldDraw");
    private static final List<LayerGuard<Frame>> LAYERS = new ArrayList<>();
    private static final List<LayerGuard<Frame>> SKY_LAYERS = new ArrayList<>();
    private static final Frame FRAME = new Frame();
    private static boolean registered;
    private static boolean skyRegistered;

    /**
     * Слой "неба": рисуется в начале кадра, до ландшафта, поэтому всё, что ближе, его закрывает.
     * Рисуйте на расстоянии 40-90 блоков - дальше уже начинается туман.
     */
    public static void addSky(Layer layer) {
        if (!skyRegistered) {
            skyRegistered = true;
            LevelRenderEvents.START_MAIN.register(context -> {
                Minecraft mc = Minecraft.getInstance();
                if (mc.level == null || mc.player == null) {
                    return;
                }
                PoseStack stack = new PoseStack();
                FRAME.pose = stack.last();
                FRAME.buffers = mc.renderBuffers().bufferSource();
                FRAME.cam = context.levelState().cameraRenderState.pos;
                FRAME.partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
                renderLayers(SKY_LAYERS);
            });
        }
        SKY_LAYERS.add(guard(layer, "sky", SKY_LAYERS.size()));
    }

    private WorldDraw() {
    }

    public static void add(Layer layer) {
        if (!registered) {
            registered = true;
            LevelRenderEvents.END_MAIN.register(WorldDraw::onRender);
        }
        LAYERS.add(guard(layer, "world", LAYERS.size()));
    }

    private static void onRender(LevelRenderContext context) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || LAYERS.isEmpty()) {
            return;
        }

        PoseStack poseStack = context.poseStack();
        MultiBufferSource buffers = context.bufferSource();
        if (poseStack == null || !(buffers instanceof MultiBufferSource.BufferSource source)) {
            return;
        }

        FRAME.pose = poseStack.last();
        FRAME.buffers = source;
        FRAME.cam = context.levelState().cameraRenderState.pos;
        FRAME.partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);

        renderLayers(LAYERS);
    }

    private static LayerGuard<Frame> guard(Layer layer, String pass, int index) {
        String name = pass + "[" + index + "] " + layer.getClass().getName();
        return new LayerGuard<>(layer::render, (ex, delay) ->
                LOG.warn("Render layer " + name + " failed; retry in " + delay + "s", ex));
    }

    private static void renderLayers(List<LayerGuard<Frame>> layers) {
        long now = System.nanoTime();
        for (int i = 0; i < layers.size(); i++) {
            layers.get(i).render(FRAME, now);
        }
        FRAME.finish();
    }

    // =========================================================== примитивы

    private static final Vector3f NORMAL = new Vector3f();

    /** Отрезок между двумя точками (координаты относительно камеры). */
    public static void line(VertexConsumer vc, PoseStack.Pose pose, float x1, float y1, float z1,
                            float x2, float y2, float z2, int argb, float width) {
        NORMAL.set(x2 - x1, y2 - y1, z2 - z1);
        if (NORMAL.lengthSquared() < 1e-8f) {
            return;
        }
        NORMAL.normalize();
        vc.addVertex(pose, x1, y1, z1).setColor(argb).setNormal(pose, NORMAL).setLineWidth(width);
        vc.addVertex(pose, x2, y2, z2).setColor(argb).setNormal(pose, NORMAL).setLineWidth(width);
    }

    /** 12 рёбер коробки (координаты относительно камеры). */
    public static void boxEdges(VertexConsumer vc, PoseStack.Pose pose, AABB b, int argb, float width) {
        float x0 = (float) b.minX, y0 = (float) b.minY, z0 = (float) b.minZ;
        float x1 = (float) b.maxX, y1 = (float) b.maxY, z1 = (float) b.maxZ;
        line(vc, pose, x0, y0, z0, x1, y0, z0, argb, width);
        line(vc, pose, x0, y0, z1, x1, y0, z1, argb, width);
        line(vc, pose, x0, y1, z0, x1, y1, z0, argb, width);
        line(vc, pose, x0, y1, z1, x1, y1, z1, argb, width);
        line(vc, pose, x0, y0, z0, x0, y1, z0, argb, width);
        line(vc, pose, x1, y0, z0, x1, y1, z0, argb, width);
        line(vc, pose, x0, y0, z1, x0, y1, z1, argb, width);
        line(vc, pose, x1, y0, z1, x1, y1, z1, argb, width);
        line(vc, pose, x0, y0, z0, x0, y0, z1, argb, width);
        line(vc, pose, x1, y0, z0, x1, y0, z1, argb, width);
        line(vc, pose, x0, y1, z0, x0, y1, z1, argb, width);
        line(vc, pose, x1, y1, z0, x1, y1, z1, argb, width);
    }

    /** Все 6 граней коробки, видны с обеих сторон. */
    public static void boxFaces(VertexConsumer vc, PoseStack.Pose pose, AABB b, int argb) {
        float x0 = (float) b.minX, y0 = (float) b.minY, z0 = (float) b.minZ;
        float x1 = (float) b.maxX, y1 = (float) b.maxY, z1 = (float) b.maxZ;
        quad(vc, pose, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, argb);
        quad(vc, pose, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, argb);
        quad(vc, pose, x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0, argb);
        quad(vc, pose, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, argb);
        quad(vc, pose, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, argb);
        quad(vc, pose, x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1, argb);
    }

    /** Четырёхугольник (у полупрозрачных типов отсечение граней выключено - виден с обеих сторон). */
    public static void quad(VertexConsumer vc, PoseStack.Pose pose,
                            float ax, float ay, float az, float bx, float by, float bz,
                            float cx, float cy, float cz, float dx, float dy, float dz, int argb) {
        vc.addVertex(pose, ax, ay, az).setColor(argb);
        vc.addVertex(pose, bx, by, bz).setColor(argb);
        vc.addVertex(pose, cx, cy, cz).setColor(argb);
        vc.addVertex(pose, dx, dy, dz).setColor(argb);
    }

    /** Коробка блока относительно камеры. */
    public static AABB rel(AABB world, Vec3 cam) {
        return world.move(-cam.x, -cam.y, -cam.z);
    }

    /** Переливающийся цвет (оттенок по времени), для режимов "Chroma". */
    public static int chroma(float speed, float offset, int alpha) {
        float hue = ((System.currentTimeMillis() % 100000L) / 1000f * speed * 0.1f + offset) % 1f;
        int rgb = java.awt.Color.HSBtoRGB(hue, 0.75f, 1f) & 0xFFFFFF;
        return (alpha << 24) | rgb;
    }

    public static int withAlpha(int argb, int alpha) {
        return (Math.max(0, Math.min(255, alpha)) << 24) | (argb & 0xFFFFFF);
    }
}
