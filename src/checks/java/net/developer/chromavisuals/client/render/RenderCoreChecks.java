package net.developer.chromavisuals.client.render;

import java.io.IOException;
import java.lang.classfile.ClassFile;
import java.lang.classfile.ClassModel;
import java.lang.classfile.CodeModel;
import java.lang.classfile.instruction.InvokeInstruction;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.regex.Pattern;

/** Headless regressions against the actual Minecraft bytecode and mod artifacts, not a GPU/driver test. */
public final class RenderCoreChecks {
    private static final String MC="net/minecraft/";
    private static final String MIXIN="net/developer/chromavisuals/client/mixin/";
    private static final String RENDER="net/developer/chromavisuals/client/render/";

    private static byte[] resource(String name) throws IOException {
        try (var in=RenderCoreChecks.class.getResourceAsStream("/"+name)) {
            if (in==null) throw new AssertionError("Missing resource: "+name);
            return in.readAllBytes();
        }
    }

    private static ClassModel model(String path) throws IOException {
        return ClassFile.of().parse(resource(path+".class"));
    }

    private static void method(String owner,String name,String desc) throws IOException {
        assert model(owner).methods().stream().anyMatch(m->m.methodName().equalsString(name)
                && (desc==null || m.methodType().equalsString(desc))) : owner+"."+name+desc;
    }

    private static void field(String owner,String name) throws IOException {
        assert model(owner).fields().stream().anyMatch(f->f.fieldName().equalsString(name)) : owner+"."+name;
    }

    private static List<String> calls(String owner,String method) throws IOException {
        return model(owner).methods().stream().filter(m->m.methodName().equalsString(method))
                .flatMap(m->m.code().stream()).flatMap(CodeModel::elementStream)
                .filter(InvokeInstruction.class::isInstance).map(InvokeInstruction.class::cast)
                .map(c->c.owner().asInternalName()+"."+c.name().stringValue()+c.type().stringValue()).toList();
    }

    private static void call(String owner,String method,String target) throws IOException {
        var found=calls(owner,method);
        assert found.stream().anyMatch(c->c.startsWith(target)):owner+"."+method+" missing "+target;
    }

    private static void hooks() throws IOException {
        String json=new String(resource("chromavisuals.mixins.json"),StandardCharsets.UTF_8);
        var list=Pattern.compile("\\\"client\\\"\\s*:\\s*\\[(.*?)\\]",Pattern.DOTALL).matcher(json);
        if (!list.find()) throw new AssertionError("Missing client mixin list");
        var names=Pattern.compile("\\\"([^\\\"]+)\\\"").matcher(list.group(1));
        int count=0;
        while (names.find()) {
            model(MIXIN+names.group(1));
            count++;
        }
        assert count>=60 : count;

        String r=MC+"client/renderer/";
        String game=r+"GameRenderer";
        method(r+"ItemInHandRenderer","renderArmWithItem",
                "(L"+MC+"client/player/AbstractClientPlayer;FFL"+MC+"world/InteractionHand;FL"+MC+
                "world/item/ItemStack;FLcom/mojang/blaze3d/vertex/PoseStack;L"+r+"SubmitNodeCollector;I)V");
        call(r+"ItemInHandRenderer","renderItem",r+"item/ItemStackRenderState.submit(Lcom/mojang/blaze3d/vertex/PoseStack;L"+r+"SubmitNodeCollector;III)V");
        field(r+"item/ItemStackRenderState","layers");
        field(r+"item/ItemStackRenderState","activeLayerCount");
        field(r+"item/ItemStackRenderState$LayerRenderState","foilType");
        field(r+"item/ItemStackRenderState$LayerRenderState","quads");
        method(r+"item/ItemStackRenderState$LayerRenderState","applyTransform",null);
        method(MC+"world/entity/LivingEntity","getCurrentSwingDuration","()I");
        method(r+"ScreenEffectRenderer","renderFire",
                "(Lcom/mojang/blaze3d/vertex/PoseStack;L"+r+"MultiBufferSource;L"+r+"texture/TextureAtlasSprite;)V");
        method(r+"ScreenEffectRenderer","renderWater",
                "(L"+MC+"client/Minecraft;Lcom/mojang/blaze3d/vertex/PoseStack;L"+r+"MultiBufferSource;)V");
        method(r+"ScreenEffectRenderer","renderItemActivationAnimation",
                "(Lcom/mojang/blaze3d/vertex/PoseStack;FL"+r+"SubmitNodeCollector;)V");

        var renderLevel=calls(game,"renderLevel");
        int projectionAt=renderLevel.indexOf(r+"ProjectionMatrixBuffer.getBuffer(Lorg/joml/Matrix4f;)Lcom/mojang/blaze3d/buffers/GpuBufferSlice;");
        int clearDepthAt=renderLevel.indexOf("com/mojang/blaze3d/systems/CommandEncoder.clearDepthTexture(Lcom/mojang/blaze3d/textures/GpuTexture;D)V");
        assert projectionAt>=0 && clearDepthAt>projectionAt : "WorldFX projection/depth hook missing or reordered: "+projectionAt+"/"+clearDepthAt;
        call(game,"render",r+"fog/FogRenderer.endFrame()V");
        method(r+"SkyRenderer","extractRenderState",null);
        method(r+"CloudRenderer","render",null);
        method(r+"LightmapRenderStateExtractor","extract",null);
        method(r+"fog/FogRenderer","computeFogColor",null);
        method(r+"fog/FogRenderer","setupFog",null);
        method(r+"fog/FogRenderer","getBuffer",null);
        field(r+"fog/FogRenderer","emptyBuffer");
        method(r+"entity/EntityRenderDispatcher","shouldRender",null);
        method(r+"blockentity/BlockEntityRenderDispatcher","tryExtractRenderState",null);
        method(MC+"client/Camera","calculateFov",null);
        method(MC+"client/Camera","getMaxZoom",null);
        call(MC+"client/Camera","alignWithEntity",MC+"world/entity/Entity.getViewYRot(F)F");
        call(MC+"client/Camera","alignWithEntity",MC+"world/entity/Entity.getViewXRot(F)F");
        method(game,"getNightVisionScale",null);
        method(MC+"world/level/Level","getRainLevel","(F)F");
        method(MC+"world/level/Level","getThunderLevel","(F)F");
        method("com/mojang/blaze3d/platform/FramerateLimitTracker","getFramerateLimit","()I");
        method(r+"entity/layers/CapeLayer","submit",null);

        call(MIXIN+"HandRenderMixin","chromavisuals$hand","com/mojang/blaze3d/vertex/PoseStack.popPose()");
        call(MIXIN+"HandRenderMixin","chromavisuals$hand","com/llamalad7/mixinextras/injector/wrapoperation/Operation.call");
        call(MIXIN+"ScreenEffectMixin","chromavisuals$fire","com/mojang/blaze3d/vertex/PoseStack.popPose()");
        call(MIXIN+"ScreenEffectMixin","chromavisuals$totem","com/mojang/blaze3d/vertex/PoseStack.popPose()");
        call(MIXIN+"HandShaderMixin","chromavisuals$shine","com/llamalad7/mixinextras/injector/wrapoperation/Operation.call");
        call(RENDER+"WorldDraw","source",r+"MultiBufferSource.immediate(");
        call(RENDER+"WorldDraw$Frame","bufferSource",RENDER+"WorldDraw.source(");
        call(RENDER+"WorldDraw$Frame","bufferSource",RENDER+"RenderIdleClock.used(");
        assert calls(RENDER+"WorldDraw","renderLayers").stream().noneMatch(c->c.startsWith(RENDER+"WorldDraw.source("))
                : "Empty callbacks must not eagerly allocate native vertex storage";
        call(RENDER+"WorldDraw","renderLayers",RENDER+"WorldDraw.retireIdle(");
        call(RENDER+"WorldDraw","retireIdle",RENDER+"RenderIdleClock.expired(");
        call(RENDER+"WorldDraw","discardSource","com/mojang/blaze3d/vertex/ByteBufferBuilder.close()");
        call(RENDER+"WorldDraw","discardSource","com/mojang/blaze3d/systems/RenderSystem.assertOnRenderThread()");
        call(RENDER+"WorldDraw","releaseDisconnected",RENDER+"RenderSessionOwner.disconnect(");
        call(RENDER+"WorldDraw","observeSession",RENDER+"RenderSessionOwner.observeConnected(");
        call(RENDER+"WorldDraw","source",RENDER+"RenderSessionOwner.active(");
        String handShader="net/developer/chromavisuals/module/visuals/HandShaderModule";
        call(handShader,"restore","com/mojang/blaze3d/systems/RenderSystem.assertOnRenderThread()");
        call(handShader,"releaseDisconnected",RENDER+"RenderSessionOwner.disconnect(");
        call(handShader,"observeSession",RENDER+"RenderSessionOwner.observeConnected(");
        call(handShader,"cleanupTick",handShader+".observeSession(");
        call(handShader,"onTick",handShader+".observeSession(");
        call(handShader,"updateGlint",handShader+".observeSession(");
        call(RENDER+"WorldFx","ensureResources",RENDER+"WorldFx.closeUniforms()");
        call(RENDER+"WorldFx","releaseSession",RENDER+"WorldFx.closeTextures()");
        call(RENDER+"WorldFx","releaseSession","com/mojang/blaze3d/systems/RenderSystem.assertOnRenderThread()");
        call(RENDER+"WorldFx","releaseDisconnected",RENDER+"RenderSessionOwner.disconnect(");
        call(RENDER+"WorldFx","observeSession",RENDER+"RenderSessionOwner.observe(");
        call(RENDER+"WorldFx","beginFrame",RENDER+"WorldFx.observeSession(");
        call(RENDER+"WorldFx","applyWorld",RENDER+"WorldFx.observeSession(");
        call(RENDER+"WorldFx","applyPost",RENDER+"WorldFx.observeSession(");
    }

    private static void pureChecks() {
        RenderIdleChecks.main(new String[0]);
        float decay=(float)(-20*Math.log(0.9f)),velocity=7f;
        float full=velocity*GlowMotion.travel(decay,0.25f),split=0f,remaining=velocity;
        for(int i=0;i<15;i++) {
            float travel=GlowMotion.travel(decay,0.25f/15f);
            split+=remaining*travel;
            remaining*=GlowMotion.retention(decay,travel);
        }
        assert Math.abs(full-split)<1e-5f : full+"/"+split;
        assert Math.abs(GlowMotion.travel(0f,0.25f)-0.25f)<1e-6f;
        assert Math.abs(GlowMotion.verticalTravel(5f,2f,0.5f)-1.5f)<1e-6f;
        assert GlowMotion.alphaColor(0xFFFF4422,0.25f)==0x40FF4422;
        assert GlowMotion.alphaColor(0xFFFFFFFF,0f)==0x00FFFFFF;

        assert HandContour.runs(new boolean[]{true,true,true,true,true,true},3,2).length/5==4;
        assert HandContour.runs(new boolean[]{true,true,true,true,false,true,true,true,true},3,3).length/5==8;
        assert HandContour.runs(new boolean[8],4,2).length==0;
        boolean[] checker=new boolean[16];
        for (int y=0;y<4;y++) for(int x=0;x<4;x++) checker[y*4+x]=(x+y)%2==0;
        assert HandContour.runs(checker,4,4).length/5==32;

        // Simulate a queued disconnect arriving after a world/connection switch.
        RenderSessionOwner session=new RenderSessionOwner();
        Object connectionA=new Object(), connectionB=new Object();
        Object worldA=new Object(), worldB=new Object(), dimensionB=new Object();
        assert !session.observe(connectionA,worldA);
        assert !session.observe(connectionA,worldA);
        assert session.observe(connectionB,worldB); // retire old resources before new draw
        assert !session.disconnect(connectionA); // stale Netty callback cannot touch B
        assert !session.observe(connectionB,worldB);
        assert session.observe(connectionB,dimensionB); // same connection, new level
        assert session.disconnect(connectionB); // current owner retired exactly once
        assert !session.disconnect(connectionB);
        assert !session.observe(null,null);
        assert !session.observe(connectionA,worldA);
        assert session.observe(connectionA,null); // no-world frame retires A if disconnect is late
        assert !session.disconnect(connectionA);
        session.clear();
        assert !session.observe(null,null);

        // Sodium can render the disconnected world one last time, then cease rendering.
        // A stale callback may not recreate the disposed allocator; a real new owner may.
        RenderSessionOwner strict=new RenderSessionOwner();
        assert !strict.observeConnected(null,worldA) && !strict.active();
        assert !strict.observeConnected(connectionA,null) && !strict.active();
        assert !strict.observeConnected(connectionA,worldA) && strict.active();
        assert strict.disconnect(connectionA) && !strict.active();
        assert !strict.observeConnected(connectionA,worldA) && !strict.active();
        assert !strict.observeConnected(connectionB,worldB) && strict.active();
        assert !strict.disconnect(connectionA) && strict.active();
        assert strict.observeConnected(connectionB,dimensionB) && strict.active();
        assert strict.observeConnected(null,dimensionB) && !strict.active(); // no connection: no ownership
        assert !strict.disconnect(connectionB); // can arrive after the title-screen tick
        assert !strict.observeConnected(connectionB,dimensionB) && !strict.active();
        assert !strict.disconnect(connectionA); // delayed old event does not forget B
        assert !strict.observeConnected(connectionB,dimensionB) && !strict.active();
        Object connectionC=new Object();
        assert !strict.observeConnected(connectionC,worldA) && strict.active();
        assert strict.observeConnected(connectionC,null) && !strict.active(); // no player/level
        strict.clear();

        int[] attempts={0},reports={0};
        boolean[] broken={true};
        LayerGuard<Integer> guard=new LayerGuard<>(frame->{
            attempts[0]++;
            if(broken[0])throw new IllegalStateException("partial vertex");
        },(error,seconds)->reports[0]++);
        assert !guard.render(0,0L);
        assert guard.render(1,100L) && attempts[0]==1; // skipped, no new damaged batch
        guard.reset();
        broken[0]=false;
        assert guard.render(2,101L) && attempts[0]==2 && reports[0]==1;
    }

    public static void main(String[] args) throws IOException {
        pureChecks();
        hooks();
        System.out.println("RenderCoreChecks: mixin target bytecode, ownership hooks, contour, motion and render-session ownership checks passed");
    }
}
