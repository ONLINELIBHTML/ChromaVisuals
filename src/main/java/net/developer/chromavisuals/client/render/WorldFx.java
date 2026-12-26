package net.developer.chromavisuals.client.render;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuSampler;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.textures.TextureFormat;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.developer.chromavisuals.module.effects.OptimizationModule;
import net.developer.chromavisuals.module.effects.CloudsHazeModule;
import net.developer.chromavisuals.module.effects.ShadersLiteModule;
import net.developer.chromavisuals.module.hud.NotificationsModule;
import net.developer.chromavisuals.module.visuals.BloomModule;
import net.developer.chromavisuals.module.visuals.MotionBlurModule;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.ByteBuffer;
import java.util.OptionalInt;
import java.util.function.Supplier;

/**
 * Все полноэкранные эффекты мода в одном месте (без OptiFine/Iris и без ванильных post-цепочек):
 * - world - после мира, до руки: мягкие тени (AO), лучи солнца, дымка вдали;
 * - motion - после мира, до руки: размытие движения камеры по глубине (рука не размывается);
 * - post - после руки, до интерфейса: Bloom (в 1/4 разрешения - дёшево) и цветофильтр одним проходом.
 *
 * Каждый этап проверяется "сторожем": если после него кадр стал почти чёрным (так бывает на редких
 * драйверах), этап отключается сам и игрок видит уведомление вместо чёрного экрана.
 */
public final class WorldFx {

    private static final int WORLD_UBO = 2 * 64 + 7 * 16;
    private static final int MOTION_UBO = 3 * 64 + 2 * 16;
    private static final int VEC4_UBO = 16;
    private static final int FINAL_UBO = 4 * 16;

    private static final Logger LOG=LoggerFactory.getLogger("ChromaVisuals/WorldFx");
    private static final RenderSessionOwner SESSION = new RenderSessionOwner();
    private static final Matrix4f projection = new Matrix4f();
    private static boolean haveProjection;
    private static boolean keepWorldCopy;

    private static RenderPipeline worldPipeline;
    private static RenderPipeline motionPipeline;
    private static RenderPipeline downPipeline;
    private static RenderPipeline blurPipeline;
    private static RenderPipeline finalPipeline;
    private static RenderPipeline probePipeline;

    private static GpuTexture copy;
    private static GpuTextureView copyView;
    private static GpuTexture bloomA;
    private static GpuTextureView bloomAView;
    private static GpuTexture bloomB;
    private static GpuTextureView bloomBView;

    private static GpuBuffer worldUbo;
    private static GpuBuffer motionUbo;
    private static GpuBuffer downUbo;
    private static final GpuBuffer[] blurUbo = new GpuBuffer[4];
    private static GpuBuffer finalUbo;

    private static final Guard WORLD = new Guard("Shaders Lite / Haze");
    private static final Guard MOTION = new Guard("Motion Blur");
    private static final Guard POST = new Guard("Bloom / Color Filter");

    // прошлый кадр для Motion Blur
    private static final Matrix4f prevProj = new Matrix4f();
    private static final Quaternionf prevRot = new Quaternionf();
    private static Vec3 prevCam = Vec3.ZERO;
    private static long prevNanos;
    private static boolean havePrev;
    // Avoid allocation thrash for individual identical camera frames between moves.
    // A sustained idle camera gives its full-size scratch texture back to the driver.
    private static int motionCopyGrace;
    private static ClientLevel prevLevel;
    private static Entity prevEntity;
    private static int prevWidth,prevHeight;

    static {
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register(
                (handler, client) -> client.execute(() -> releaseDisconnected(handler)));
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STOPPING.register(
                client -> {
                    RenderSystem.assertOnRenderThread();
                    SESSION.clear();
                    releaseSession();
                });
    }

    private WorldFx() {
    }

    /** A missing or skipped projection hook must not reuse the matrix from an earlier frame. */
    public static void beginFrame() {
        observeSession(Minecraft.getInstance());
        resetFrame();
    }

    private static void resetFrame() {
        haveProjection=false;
        keepWorldCopy=false;
    }

    private static void observeSession(Minecraft client) {
        RenderSystem.assertOnRenderThread();
        // The render thread retires the old resources before the next world's first draw.
        if (SESSION.observe(client.getConnection(), client.level)) releaseSession();
    }

    private static void releaseDisconnected(Object handler) {
        RenderSystem.assertOnRenderThread();
        // A late Netty event for the previous connection must not close the new world's resources.
        if (SESSION.disconnect(handler)) releaseSession();
    }

    private static void clearMotion() {
        havePrev=false;
        motionCopyGrace=0;
        prevLevel=null;
        prevEntity=null;
        prevCam=Vec3.ZERO;
    }

    private static void suspend() {
        clearMotion();
        WORLD.idle();
        MOTION.idle();
        POST.idle();
        if (copy!=null || bloomA!=null || bloomB!=null) closeTextures();
    }

    private static void releaseSession() {
        RenderSystem.assertOnRenderThread();
        resetFrame();
        clearMotion();
        WORLD.release();
        MOTION.release();
        POST.release();
        closeTextures();
        closeUniforms();
    }

    /** Из миксина: матрица проекции мира текущего кадра (с FOV, покачиванием и тошнотой). */
    public static void captureProjection(Matrix4f m) {
        if (m != null && m.isFinite() && Math.abs(m.determinant()) > 1.0e-8f) {
            projection.set(m);
            haveProjection = true;
        } else {
            haveProjection = false;
        }
    }

    /** Повторить попытку после включения функции или смены настроек. */
    public static void retry() {
        WORLD.reset();
        MOTION.reset();
        POST.reset();
        clearMotion();
    }

    private static GpuSampler linear() {
        return RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
    }

    private static GpuSampler nearest() {
        return RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
    }

    /** Мир уже нарисован, руки ещё нет. */
    public static void applyWorld() {
        Minecraft mc = Minecraft.getInstance();
        observeSession(mc);
        if (OptimizationModule.skipHeavyPasses() || net.developer.chromavisuals.compat.IrisCompat.shaderActive()) {
            suspend();
            return;
        }
        if (!haveProjection || mc.level == null) {
            clearMotion(); WORLD.idle(); MOTION.idle();
            return;
        }
        RenderTarget main = mc.getMainRenderTarget();
        if (main.getDepthTextureView() == null || main.getColorTexture() == null || main.getColorTextureView()==null
                || main.width<=0 || main.height<=0) {
            clearMotion(); WORLD.idle(); MOTION.idle();
            return;
        }
        applyWorldFx(mc, main);
        applyMotion(mc, main);
    }

    private static void applyWorldFx(Minecraft mc, RenderTarget main) {
        if (WORLD.off()) {
            return;
        }
        ShadersLiteModule fx = ShadersLiteModule.INSTANCE;
        CloudsHazeModule haze = CloudsHazeModule.INSTANCE;
        boolean ao = fx != null && fx.isEnabled() && fx.aoEnabled();
        boolean rays = fx != null && fx.isEnabled() && fx.raysEnabled();
        boolean hz = haze != null && haze.isEnabled() && haze.hazeEnabled();
        if (!ao && !rays && !hz) {
            WORLD.idle();
            return;
        }
        try {
            Camera camera = mc.gameRenderer.getMainCamera();
            float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
            Quaternionf rot = new Quaternionf(camera.rotation());
            // солнце на экране
            float raysStrength = 0f;
            float su = -10f;
            float sv = -10f;
            if (rays && mc.level.dimension() == Level.OVERWORLD) {
                float angle = camera.attributeProbe().getValue(EnvironmentAttributes.SUN_ANGLE, partial);
                Vector3f sun = new Vector3f((float) -Math.sin(angle), (float) Math.cos(angle), 0f);
                Vector3f view = new Quaternionf(rot).conjugate().transform(new Vector3f(sun).mul(100f));
                Vector4f clip = projection.transform(new Vector4f(view, 1f));
                if (clip.w > 0.01f) {
                    su = clip.x / clip.w * 0.5f + 0.5f;
                    sv = clip.y / clip.w * 0.5f + 0.5f;
                    float edge = Math.max(Math.abs(su - 0.5f), Math.abs(sv - 0.5f)) * 2f;
                    float onScreen = 1f - smooth(0.9f, 1.6f, edge);
                    float day = smooth(-0.05f, 0.2f, sun.y);
                    float rain = 1f - mc.level.getRainLevel(partial) * 0.85f;
                    raysStrength = fx.raysStrength() * onScreen * day * rain;
                }
            }
            boolean raysOn = rays && raysStrength > 0.001f;
            if (!ao && !raysOn && !hz) {
                WORLD.idle();
                return; // No visible effect: don't copy the full frame or allocate GPU targets.
            }

            ensureResources(main,false);
            copyFrame(main);
            keepWorldCopy=true;
            Matrix4f invProj = new Matrix4f(projection).invert();
            Matrix4f invViewRot = new Matrix4f().rotation(rot);
            int hazeRgb = hz ? haze.hazeColor(camera, partial) : 0;
            int w = main.width;
            int h = main.height;
            try (MemoryStack stack = MemoryStack.stackPush()) {
                Std140Builder b = Std140Builder.onStack(stack, WORLD_UBO);
                b.putMat4f(invProj);
                b.putMat4f(invViewRot);
                b.putVec4(w, h, fx != null && fx.highQuality() ? 1f : 0f, (System.currentTimeMillis() % 100000L) / 1000f);
                b.putVec4(ao ? fx.aoStrength() : 0f, ao ? fx.aoRadius() : 1f, ao ? 1f : 0f, 0f);
                b.putVec4(su, sv, raysStrength, raysOn ? 1f : 0f);
                int rc = rays ? fx.raysColor() : 0xFFFFFF;
                b.putVec4(((rc >> 16) & 0xFF) / 255f, ((rc >> 8) & 0xFF) / 255f, (rc & 0xFF) / 255f, rays ? fx.raysLength() : 0.8f);
                b.putVec4(((hazeRgb >> 16) & 0xFF) / 255f, ((hazeRgb >> 8) & 0xFF) / 255f, (hazeRgb & 0xFF) / 255f,
                        hz ? haze.hazeDensity() : 0f);
                b.putVec4(hz ? haze.hazeStart() : 0f, hz ? haze.hazeFalloff() : 0f, (float) camera.position().y,
                        hz ? haze.hazeMaxOpacity() : 0f);
                b.putVec4(hz ? haze.horizonGlow() : 0f, mc.level.getSeaLevel(), hz ? 1f : 0f, 0f);
                RenderSystem.getDevice().createCommandEncoder().writeToBuffer(worldUbo.slice(), b.get());
            }

            CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
            try (RenderPass pass = encoder.createRenderPass(label("world fx"), main.getColorTextureView(), OptionalInt.empty())) {
                pass.setPipeline(worldPipeline);
                pass.bindTexture("InSampler", copyView, linear());
                pass.bindTexture("DepthSampler", main.getDepthTextureView(), nearest());
                pass.setUniform("WorldFx", worldUbo);
                pass.draw(0, 3);
            }
            WORLD.afterPass(main);
        } catch (RuntimeException e) {
            WORLD.fail("world fx: " + e);
        }
    }

    private static void applyMotion(Minecraft mc, RenderTarget main) {
        MotionBlurModule mb = MotionBlurModule.INSTANCE;
        if (mb == null || !mb.isEnabled() || MOTION.off() || mc.isPaused()) {
            clearMotion();
            MOTION.idle();
            return;
        }
        Camera camera = mc.gameRenderer.getMainCamera();
        var rot = camera.rotation(); // read synchronously; prevRot is our own copy
        Vec3 cam = camera.position();
        long now = System.nanoTime();
        try {
            if (havePrev && prevLevel==mc.level && prevEntity==mc.getCameraEntity()
                    && prevWidth==main.width && prevHeight==main.height) {
                long gap = now - prevNanos;
                double dx = cam.x - prevCam.x, dy = cam.y - prevCam.y, dz = cam.z - prevCam.z;
                MotionPass path = MotionPass.select(gap, dx, dy, dz, rot, prevRot, projection, prevProj);
                if (path == MotionPass.STILL) {
                    if (motionCopyGrace > 0) {
                        motionCopyGrace--;
                        keepWorldCopy = true;
                    }
                    // No return: a later move must compare against this frame's time and camera.
                } else if (path == MotionPass.DRAW) {
                    double dt = gap / 1.0e9;
                    float exposure = (float) (mb.shutter() / (60.0 * Math.max(dt, 1.0 / 500.0)));
                    exposure = Math.min(exposure, 4f);
                    ensureResources(main,false);
                    copyFrame(main);
                    keepWorldCopy=true;
                    Matrix4f invProj = new Matrix4f(projection).invert();
                    Matrix4f invViewRot = new Matrix4f().rotation(rot);
                    Matrix4f prevViewProj = new Matrix4f(prevProj).mul(new Matrix4f().rotation(new Quaternionf(prevRot).conjugate()));
                    try (MemoryStack stack = MemoryStack.stackPush()) {
                        Std140Builder b = Std140Builder.onStack(stack, MOTION_UBO);
                        b.putMat4f(invProj);
                        b.putMat4f(invViewRot);
                        b.putMat4f(prevViewProj);
                        b.putVec4((float) dx, (float) dy, (float) dz, exposure);
                        b.putVec4(main.width, main.height, mb.samples(), 0.06f);
                        RenderSystem.getDevice().createCommandEncoder().writeToBuffer(motionUbo.slice(), b.get());
                    }
                    CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
                    try (RenderPass pass = encoder.createRenderPass(label("motion blur"), main.getColorTextureView(), OptionalInt.empty())) {
                        pass.setPipeline(motionPipeline);
                        pass.bindTexture("InSampler", copyView, linear());
                        pass.bindTexture("DepthSampler", main.getDepthTextureView(), nearest());
                        pass.setUniform("Motion", motionUbo);
                        pass.draw(0, 3);
                    }
                    motionCopyGrace = 8;
                    MOTION.afterPass(main);
                } else {
                    motionCopyGrace = 0;
                }
            }
        } catch (RuntimeException e) {
            MOTION.fail("motion blur: " + e);
            clearMotion();
            return;
        }
        prevProj.set(projection);
        prevRot.set(rot);
        prevCam = cam;
        prevNanos = now;
        prevLevel=mc.level;
        prevEntity=mc.getCameraEntity();
        prevWidth=main.width;prevHeight=main.height;
        havePrev = true;
    }

    /** Рука нарисована, интерфейса ещё нет: свечение и цветокоррекция всего кадра. */
    public static void applyPost() {
        Minecraft mc = Minecraft.getInstance();
        observeSession(mc);
        if (OptimizationModule.skipHeavyPasses() || net.developer.chromavisuals.compat.IrisCompat.shaderActive()) {
            suspend();
            return;
        }
        if (mc.level == null || POST.off()) {
            POST.idle();
            if (!keepWorldCopy) closeTextures();
            else closeBloom();
            return;
        }
        BloomModule bloom = BloomModule.INSTANCE;
        ShadersLiteModule fx = ShadersLiteModule.INSTANCE;
        boolean doBloom = bloom != null && bloom.isEnabled();
        boolean doGrade = fx != null && fx.isEnabled() && fx.gradeEnabled();
        if (!doBloom && !doGrade) {
            POST.idle();
            if (!keepWorldCopy) closeTextures();
            else closeBloom();
            return;
        }
        if (!doBloom) closeBloom();
        RenderTarget main = mc.getMainRenderTarget();
        if (main.getColorTexture() == null || main.getColorTextureView()==null || main.width<=0 || main.height<=0) {
            POST.idle();
            return;
        }
        try {
            ensureResources(main,doBloom);
            copyFrame(main);
            CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
            if (doBloom) {
                int w = main.width;
                int h = main.height;
                int qw = bloomA.getWidth(0);
                int qh = bloomA.getHeight(0);
                // 1) уменьшение + яркие места
                writeVec4(downUbo, 1f / w, 1f / h, bloom.threshold(), 0.15f);
                try (RenderPass pass = encoder.createRenderPass(label("bloom down"), bloomAView, OptionalInt.empty())) {
                    pass.setPipeline(downPipeline);
                    pass.bindTexture("InSampler", copyView, linear());
                    pass.setUniform("BloomDown", downUbo);
                    pass.draw(0, 3);
                }
                // 2) размытие: один или два круга (второй шире)
                int rounds = Math.max(1,Math.min(blurUbo.length/2,bloom.rounds()));
                for (int r = 0; r < rounds; r++) {
                    float spread = 1f + r * 1.5f;
                    writeVec4(blurUbo[r * 2], spread / qw, 0f, 0f, 0f);
                    blur(encoder, bloomAView, bloomBView, blurUbo[r * 2]);
                    writeVec4(blurUbo[r * 2 + 1], 0f, spread / qh, 0f, 0f);
                    blur(encoder, bloomBView, bloomAView, blurUbo[r * 2 + 1]);
                }
            }
            float[] p = doGrade ? fx.gradeParams() : new float[]{1f, 1f, 1f, 0f, 0.5f, 0.5f, 0.5f, 0f, 1f, 1f, 1f, 0f};
            try (MemoryStack stack = MemoryStack.stackPush()) {
                ByteBuffer data = Std140Builder.onStack(stack, FINAL_UBO)
                        .putVec4(doBloom ? bloom.intensity() : 0f, doBloom ? 1f : 0f, 0f, 0f)
                        .putVec4(p[0], p[1], p[2], doGrade ? p[3] : 0f)
                        .putVec4(p[4], p[5], p[6], p[7])
                        .putVec4(p[8], p[9], p[10], p[11])
                        .get();
                encoder.writeToBuffer(finalUbo.slice(), data);
            }
            try (RenderPass pass = encoder.createRenderPass(label("final"), main.getColorTextureView(), OptionalInt.empty())) {
                pass.setPipeline(finalPipeline);
                pass.bindTexture("InSampler", copyView, nearest());
                pass.bindTexture("BloomSampler", doBloom ? bloomAView : copyView, linear());
                pass.setUniform("Final", finalUbo);
                pass.draw(0, 3);
            }
            POST.afterPass(main);
        } catch (RuntimeException e) {
            POST.fail("bloom/grade: " + e);
        }
    }

    private static void blur(CommandEncoder encoder, GpuTextureView from, GpuTextureView to, GpuBuffer ubo) {
        try (RenderPass pass = encoder.createRenderPass(label("bloom blur"), to, OptionalInt.empty())) {
            pass.setPipeline(blurPipeline);
            pass.bindTexture("InSampler", from, linear());
            pass.setUniform("BloomBlur", ubo);
            pass.draw(0, 3);
        }
    }

    private static void writeVec4(GpuBuffer buffer, float x, float y, float z, float w) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            RenderSystem.getDevice().createCommandEncoder().writeToBuffer(buffer.slice(),
                    Std140Builder.onStack(stack, VEC4_UBO).putVec4(x, y, z, w).get());
        }
    }

    private static Supplier<String> label(String name) {
        return () -> "ChromaVisuals " + name;
    }

    private static void copyFrame(RenderTarget main) {
        GpuTexture color = main.getColorTexture();
        RenderSystem.getDevice().createCommandEncoder().copyTextureToTexture(color, copy, 0, 0, 0, 0, 0,
                color.getWidth(0), color.getHeight(0));
    }

    private static void ensureResources(RenderTarget main, boolean needBloom) {
        // A partially created set is never considered initialized.
        if (worldPipeline==null || worldUbo==null || motionUbo==null || downUbo==null || finalUbo==null
                || blurUbo[0]==null || blurUbo[1]==null || blurUbo[2]==null || blurUbo[3]==null) {
            closeUniforms();
            try {
                worldPipeline=pipeline("worldfx","WorldFx","InSampler","DepthSampler");
                motionPipeline=pipeline("motion","Motion","InSampler","DepthSampler");
                downPipeline=pipeline("bloom_down","BloomDown","InSampler");
                blurPipeline=pipeline("bloom_blur","BloomBlur","InSampler");
                finalPipeline=pipeline("final","Final","InSampler","BloomSampler");
                probePipeline=pipeline("probe",null,"InSampler","OutSampler");
                worldUbo=ubo("world fx",WORLD_UBO);
                motionUbo=ubo("motion blur",MOTION_UBO);
                downUbo=ubo("bloom down",VEC4_UBO);
                for (int i=0;i<blurUbo.length;i++) blurUbo[i]=ubo("bloom blur",VEC4_UBO);
                finalUbo=ubo("final",FINAL_UBO);
            } catch (RuntimeException failure) {
                closeUniforms();
                throw failure;
            }
        }
        GpuTexture color=main.getColorTexture();
        int w=color.getWidth(0),h=color.getHeight(0);
        var device=RenderSystem.getDevice();
        if (copy==null || copyView==null || copy.getWidth(0)!=w || copy.getHeight(0)!=h || copy.getFormat()!=color.getFormat()) {
            closeTextures();
            try {
                copy=device.createTexture(label("fx copy"),GpuTexture.USAGE_COPY_DST|GpuTexture.USAGE_TEXTURE_BINDING,
                        color.getFormat(),w,h,1,1);
                copyView=device.createTextureView(copy);
            } catch (RuntimeException failure) {
                closeTextures();
                throw failure;
            }
        }
        if (needBloom && (bloomA==null || bloomB==null || bloomAView==null || bloomBView==null)) {
            closeBloom();
            try {
                int qw=Math.max(1,w/4),qh=Math.max(1,h/4);
                int usage=GpuTexture.USAGE_RENDER_ATTACHMENT|GpuTexture.USAGE_TEXTURE_BINDING;
                bloomA=device.createTexture(label("bloom A"),usage,TextureFormat.RGBA8,qw,qh,1,1);
                bloomAView=device.createTextureView(bloomA);
                bloomB=device.createTexture(label("bloom B"),usage,TextureFormat.RGBA8,qw,qh,1,1);
                bloomBView=device.createTextureView(bloomB);
            } catch (RuntimeException failure) {
                closeBloom();
                throw failure;
            }
        }
    }

    private static void closeResource(AutoCloseable resource) {
        if (resource!=null) {
            RenderSystem.assertOnRenderThread();
            try { resource.close(); }
            catch (Exception e) { LOG.warn("Could not close a ChromaVisuals GPU resource",e); }
        }
    }

    private static void closeBloom() {
        closeResource(bloomAView); closeResource(bloomA);
        closeResource(bloomBView); closeResource(bloomB);
        bloomAView=bloomBView=null;
        bloomA=bloomB=null;
    }

    private static void closeTextures() {
        closeResource(copyView); closeResource(copy);
        copyView=null; copy=null;
        closeBloom();
    }

    private static void closeUniforms() {
        closeResource(worldUbo); closeResource(motionUbo); closeResource(downUbo); closeResource(finalUbo);
        worldUbo=motionUbo=downUbo=finalUbo=null;
        for (int i=0;i<blurUbo.length;i++) { closeResource(blurUbo[i]); blurUbo[i]=null; }
        worldPipeline=motionPipeline=downPipeline=blurPipeline=finalPipeline=probePipeline=null;
    }

    private static RenderPipeline pipeline(String name, String uniform, String... samplers) {
        RenderPipeline.Builder b = RenderPipeline.builder()
                .withLocation(Identifier.fromNamespaceAndPath("chromavisuals", "pipeline/" + name))
                .withVertexShader("core/screenquad")
                .withFragmentShader(Identifier.fromNamespaceAndPath("chromavisuals", "core/" + name))
                .withVertexFormat(DefaultVertexFormat.EMPTY, VertexFormat.Mode.TRIANGLES);
        for (String s : samplers) {
            b.withSampler(s);
        }
        if (uniform != null) {
            b.withUniform(uniform, UniformType.UNIFORM_BUFFER);
        }
        return b.build();
    }

    private static GpuBuffer ubo(String name, int size) {
        return RenderSystem.getDevice().createBuffer(label(name), GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, size);
    }

    private static float smooth(float a, float b, float x) {
        float t = Math.max(0f, Math.min(1f, (x - a) / (b - a)));
        return t * t * (3f - 2f * t);
    }

    private static final class Guard {
        private final String name;
        private boolean failed;
        private int frames;
        private long nextProbe;
        private boolean inFlight;
        private int strikes;
        private long generation, request;
        private GpuTexture probe;
        private GpuTextureView probeView;
        private GpuBuffer probeBuffer;

        Guard(String name) {
            this.name = name;
        }

        boolean off() {
            return this.failed;
        }

        void reset() {
            this.failed = false;
            this.frames = 0;
            this.strikes = 0;
            this.nextProbe = 0;
            generation++; // ignore an older in-flight readback after settings changed
        }

        /** Этап сейчас не нужен: следующее включение снова проверим с первых кадров. */
        void idle() {
            if (frames!=0 || strikes!=0) {
                frames=0;strikes=0;nextProbe=0;generation++;
            }
        }

        void fail(String why) {
            this.failed = true;
            generation++;
            LOG.warn("{} turned off: {}",this.name,why);
        }

        private void closeProbe() {
            generation++; request++; inFlight=false;
            closeResource(probeView); closeResource(probe); closeResource(probeBuffer);
            probeView=null; probe=null; probeBuffer=null;
        }

        void release() {
            closeProbe();
            reset();
        }

        /** После прохода: иногда сравниваем яркость кадра до и после (копия = "до", основной буфер = "после"). */
        void afterPass(RenderTarget main) {
            this.frames++;
            long now = System.nanoTime();
            boolean due = this.frames == 5 || this.frames == 30 || (this.frames > 30 && (nextProbe==0 || now-nextProbe>=0));
            if (!due || this.inFlight) {
                return;
            }
            this.nextProbe = now + 4_000_000_000L;
            try {
                var device = RenderSystem.getDevice();
                if (this.probe == null || this.probeView==null || this.probeBuffer==null) {
                    closeProbe();
                    try {
                        this.probe=device.createTexture(label("probe"),GpuTexture.USAGE_RENDER_ATTACHMENT|GpuTexture.USAGE_COPY_SRC,
                                TextureFormat.RGBA8,2,1,1,1);
                        this.probeView=device.createTextureView(this.probe);
                        this.probeBuffer=device.createBuffer(label("probe"),GpuBuffer.USAGE_MAP_READ|GpuBuffer.USAGE_COPY_DST,8);
                    } catch (RuntimeException failure) {
                        closeProbe();
                        throw failure;
                    }
                }
                CommandEncoder encoder = device.createCommandEncoder();
                try (RenderPass pass = encoder.createRenderPass(label("probe"), this.probeView, OptionalInt.empty())) {
                    pass.setPipeline(probePipeline);
                    pass.bindTexture("InSampler", copyView, linear());
                    pass.bindTexture("OutSampler", main.getColorTextureView(), linear());
                    pass.draw(0, 3);
                }
                long ticket=++request,epoch=generation;
                GpuBuffer buffer=probeBuffer;
                this.inFlight=true;
                encoder.copyTextureToBuffer(this.probe,buffer,0L,() -> readProbe(buffer,epoch,ticket),0);
            } catch (RuntimeException e) {
                this.inFlight = false; // проверка не удалась - сам эффект не трогаем
            }
        }

        private void readProbe(GpuBuffer buffer,long epoch,long ticket) {
            if (ticket!=request) return; // resources were released/recreated
            if (epoch!=generation || failed) { inFlight=false; return; }
            try (GpuBuffer.MappedView view = RenderSystem.getDevice().createCommandEncoder().mapBuffer(buffer, true, false)) {
                ByteBuffer d = view.data();
                float before = (d.get(0) & 0xFF) / 255f;
                float after = (d.get(4) & 0xFF) / 255f;
                float broken = (d.get(5) & 0xFF) / 255f;
                boolean black = before > 0.06f && after < before * 0.2f;
                if (black || broken > 0.3f) {
                    this.strikes++;
                    if (this.strikes >= 2 && !this.failed) {
                        this.disable(before, after);
                    }
                } else {
                    this.strikes = 0;
                }
            } catch (RuntimeException ignored) {
            } finally {
                if (ticket==request) this.inFlight = false;
            }
        }

        private void disable(float before, float after) {
            String gpu;
            try {
                gpu = RenderSystem.getDevice().getRenderer() + " / " + RenderSystem.getDevice().getVersion();
            } catch (RuntimeException e) {
                gpu = "?";
            }
            this.fail(String.format("picture went black (%.2f -> %.2f) on %s", before, after, gpu));
            NotificationsModule.push(this.name + " turned off", "Your graphics driver drew a black picture", 0xFFE5484D, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BARRIER));
            Minecraft mc = Minecraft.getInstance();
            if (mc.gui != null) {
                mc.gui.getChat().addClientSystemMessage(Component.literal(
                        "§d[ChromaVisuals]§r " + this.name + ": видеодрайвер выдал чёрный кадр, эффект отключён. "
                                + "Обновите драйвер видеокарты и включите функцию снова (GPU: " + gpu + ")"));
            }
        }
    }
}
