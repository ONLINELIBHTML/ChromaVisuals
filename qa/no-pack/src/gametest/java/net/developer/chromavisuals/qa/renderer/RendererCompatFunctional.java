package net.developer.chromavisuals.qa.renderer;

import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.api.module.ModuleManager;
import net.developer.chromavisuals.client.gui.MyModMenuScreen;
import net.developer.chromavisuals.client.render.WorldDraw;
import net.developer.chromavisuals.client.render.WorldFx;
import net.developer.chromavisuals.compat.SodiumCompat;
import net.developer.chromavisuals.compat.IrisCompat;
import net.developer.chromavisuals.module.effects.OptimizationModule;
import net.developer.chromavisuals.module.effects.ShadersLiteModule;
import net.developer.chromavisuals.module.visuals.BloomModule;
import net.developer.chromavisuals.module.visuals.MotionBlurModule;
import net.developer.chromavisuals.module.visuals.CustomSkyModule;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import org.lwjgl.glfw.GLFW;

public final class RendererCompatFunctional implements FabricClientGameTest {
    private static final boolean TEST_IRIS="iris".equals(System.getenv("CV_RENDERER_MODE"));
    private static int skyFrames, worldFrames;
    private static boolean active;
    private static void require(boolean yes,String why){if(!yes)throw new AssertionError(why);}
    private static Object field(Class<?> type,Object obj,String name) {
        try {var f=type.getDeclaredField(name);f.setAccessible(true);return f.get(obj);}
        catch(ReflectiveOperationException e){throw new AssertionError(name,e);}
    }
    private static Object guard(String name){return field(WorldFx.class,null,name);}
    private static int count(String name){var g=guard(name);return (Integer)field(g.getClass(),g,"frames");}
    private static boolean failed(String name){var g=guard(name);return (Boolean)field(g.getClass(),g,"failed");}
    private static void checkOptions(Minecraft mc) {
        OptimizationModule opt=OptimizationModule.INSTANCE;
        require(SodiumCompat.SODIUM && !SodiumCompat.SODIUM_EXTRA,"Sodium absent or unrequested Extra loaded");
        String ver=SodiumCompat.version("sodium");
        require(ver.contains("0.9.2"),"unexpected Sodium "+ver);
        var targets=SodiumCompat.targets(3);
        require(targets.size()==5,"unexpected target set");
        Map<String,String> original=new LinkedHashMap<>(),fixture=new LinkedHashMap<>();
        for(var e:targets.entrySet()){
            String old=SodiumCompat.get(e.getKey());
            require(old!=null,"Sodium option unavailable "+e.getKey());
            original.put(e.getKey(),old);
            String different=e.getValue().equals("ALWAYS")?"ONE_FRAME":"false";
            require(SodiumCompat.set(e.getKey(),different) && different.equals(SodiumCompat.get(e.getKey())),"fixture set "+e.getKey());
            fixture.put(e.getKey(),different);
        }
        int oldRender=mc.options.renderDistance().get();
        try{
            require(!SodiumCompat.set("sodium:performance.useEntityCulling","invalid"),"invalid boolean accepted");
            opt.mode.setIndex(4);
            opt.setEnabled(true); opt.onTick();
            for(var e:targets.entrySet())require(e.getValue().equals(SodiumCompat.get(e.getKey())),"optimization did not apply "+e.getKey());
            opt.setEnabled(false);
            for(var e:fixture.entrySet())require(e.getValue().equals(SodiumCompat.get(e.getKey())),"didn't restore original "+e.getKey());
            require(mc.options.renderDistance().get()==oldRender,"render setting didn't restore");
        }finally{
            opt.setEnabled(false);
            original.forEach((k,v)->SodiumCompat.set(k,v));
        }
        System.out.println("CV_SODIUM_OPTIONS_PASS exact="+ver+" changed=5 restored=5");
    }

    @Override public void runTest(ClientGameTestContext ctx){
        ctx.waitForScreen(TitleScreen.class);
        require("1.0.0-beta.17-friends.11".equals(net.developer.chromavisuals.BuildInfo.VERSION),"wrong release version");
        System.out.println("CV_NOPACK_VERSION "+net.developer.chromavisuals.BuildInfo.VERSION);
        ctx.getInput().resizeWindow(720,480);
        require(ctx.computeOnClient(mc->FabricLoader.getInstance().isModLoaded("iris"))==TEST_IRIS,"unexpected Iris presence");
        if(TEST_IRIS)require(SodiumCompat.version("iris").contains("1.11.4"),"unexpected Iris version");
        try(TestSingleplayerContext world=ctx.worldBuilder().create()){
            world.getClientLevel().waitForChunksRender();
            ctx.waitFor(mc->mc.player!=null && mc.level!=null && mc.screen==null,300);
            ctx.runOnClient(mc->{
                ModConfig.battery=false;
                checkOptions(mc);
                mc.options.renderDistance().set(4);
                mc.options.simulationDistance().set(5);
                ModConfig.hudEnabled=true;
                ShadersLiteModule.INSTANCE.setEnabled(true);
                BloomModule.INSTANCE.setEnabled(true);
                MotionBlurModule.INSTANCE.setEnabled(true);
                CustomSkyModule.INSTANCE.setEnabled(true);
                ModuleManager.all().stream().filter(m->m.name().equals("Minimap")||m.name().equals("Trails")).forEach(m->m.setEnabled(true));
                WorldDraw.addSky(f->{
                    if(!active)return;
                    var v=f.skyGlow();
                    WorldDraw.quad(v,f.pose,-1,1,-20,1,1,-20,1,3,-20,-1,3,-20,0x80B070FF);
                    skyFrames++;
                });
                WorldDraw.add(f->{
                    if(!active)return;
                    WorldDraw.quad(f.glow(),f.pose,-.2f,0,-3,.2f,0,-3,.2f,.4f,-3,-.2f,.4f,-3,0x80FF44AA);
                    worldFrames++;
                });
                active=true;
            });
            // No downloaded pack. Verify the public API reports inactive, permitting Chroma's built-in effects.
            ctx.waitFor(mc->!IrisCompat.shaderActive(),150);
            if(TEST_IRIS)require(ctx.computeOnClient(mc->field(IrisCompat.class,null,"query")!=null),"Iris optional API unavailable");
            ctx.waitFor(mc->skyFrames>=10 && worldFrames>=10 && count("WORLD")>=4 && count("POST")>=4,300);
            for(int turn=0;turn<3;turn++){
                ctx.runOnClient(mc->mc.player.setYRot(mc.player.getYRot()+12f));
                ctx.waitTicks(4);
            }
            require(ctx.computeOnClient(mc->!failed("WORLD")&&!failed("POST")&&!failed("MOTION")),"a Chroma full-screen guard failed");
            require(ctx.computeOnClient(mc->count("MOTION")>0),"Motion Blur never rendered during sampled rotations");
            require(ctx.computeOnClient(mc->{
                var minimap=ModuleManager.all().stream().filter(m->m.name().equals("Minimap")).findFirst().orElseThrow();
                return field(minimap.getClass(),minimap,"texture")!=null;
            }),"minimap has no texture");
            System.out.println("CV_RENDER_PASS mode="+System.getenv("CV_RENDERER_MODE")+" sky="+skyFrames+" world="+worldFrames+" worldFX="+count("WORLD")+" postFX="+count("POST")+" motionFX="+count("MOTION")+" minimap=ok irisActive=false");
            // Read actual visible RGB, not a generated mock. Keep no image or world/account data.
            AtomicBoolean screenshot=new AtomicBoolean();
            ctx.runOnClient(mc->Screenshot.takeScreenshot(mc.getMainRenderTarget(),im->{
                try(im){
                    var samples=new HashSet<Integer>();
                    for(int y=0;y<im.getHeight();y+=4)for(int x=0;x<im.getWidth();x+=4)samples.add(im.getPixel(x,y)&0xffffff);
                    require(samples.size()>32,"unexpected uniform real frame");
                    System.out.println("CV_REAL_FRAME_PASS colors="+samples.size()+" size="+im.getWidth()+"x"+im.getHeight());
                    screenshot.set(true);
                }
            }));
            ctx.waitFor(mc->screenshot.get(),150);
            ctx.getInput().pressKey(GLFW.GLFW_KEY_J);
            ctx.waitForScreen(MyModMenuScreen.class);
            ctx.waitTicks(6);
            ctx.getInput().pressKey(GLFW.GLFW_KEY_J);
            ctx.waitFor(mc->mc.screen==null,100);
            ctx.runOnClient(mc->{
                active=false;
                ShadersLiteModule.INSTANCE.setEnabled(false);
                BloomModule.INSTANCE.setEnabled(false);
                MotionBlurModule.INSTANCE.setEnabled(false);
                CustomSkyModule.INSTANCE.setEnabled(false);
                ModuleManager.all().stream().filter(m->m.name().equals("Minimap")||m.name().equals("Trails")).forEach(m->m.setEnabled(false));
            });
            System.out.println("CV_RENDER_MENU_PASS");
        }
        ctx.waitFor(mc->mc.player==null&&mc.level==null,300);
        System.out.println("CV_RENDER_COMPAT_PASS mode="+System.getenv("CV_RENDERER_MODE")+" pack=none");
    }
}
