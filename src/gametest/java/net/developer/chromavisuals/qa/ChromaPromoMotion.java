package net.developer.chromavisuals.qa;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.client.Screenshot;
import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.ModuleManager;
import net.developer.chromavisuals.module.overview.FreeLookModule;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.CameraType;
import net.minecraft.client.gui.screens.TitleScreen;
import org.lwjgl.glfw.GLFW;

/** Production mod in a disposable original singleplayer scene; real render loop and key events.
 * Only used in the capture workflow. No external saves, skins, accounts, overlays, or audio. */
public final class ChromaPromoMotion implements FabricClientGameTest {
    private static final Path OUT = Path.of(System.getenv("CV_CAPTURE_DIR"));
    private final AtomicInteger pending=new AtomicInteger(), captured=new AtomicInteger();
    private final AtomicReference<Throwable> captureFailure=new AtomicReference<>();
    private final ExecutorService writers=Executors.newFixedThreadPool(2,r->{Thread t=new Thread(r,"Promo image writer");t.setDaemon(true);return t;});
    @Override public void runTest(ClientGameTestContext ctx) {
        ctx.waitForScreen(TitleScreen.class);
        require(FabricLoader.getInstance().getModContainer("chromavisuals").orElseThrow().getMetadata()
            .getVersion().getFriendlyString().equals("1.0.0-beta.16-rc.5"), "wrong production version");
        ctx.getInput().resizeWindow(1280,720);
        try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
            world.getClientLevel().waitForChunksRender();
            ctx.waitFor(mc -> mc.level != null && mc.player != null && mc.screen == null,300);
            var s=world.getServer();
            // Original small open-air dark-stone arena, with inlaid light stripes.
            s.runCommand("gamemode creative @a");
            s.runCommand("fill -28 110 -28 28 110 28 minecraft:polished_blackstone");
            s.runCommand("fill -28 111 -28 28 117 28 minecraft:air");
            s.runCommand("fill -5 110 -28 5 110 28 minecraft:polished_deepslate");
            for(int x : new int[]{-6,6}) {
                s.runCommand("fill "+x+" 110 -28 "+x+" 110 28 minecraft:purple_concrete");
                for(int z=-26; z<=26; z+=4)
                    s.runCommand("setblock "+x+" 110 "+z+" minecraft:sea_lantern");
            }
            for(int z : new int[]{-22,-8,8,22}) {
                for(int x : new int[]{-11,11}) {
                    s.runCommand("fill "+x+" 111 "+z+" "+x+" 114 "+z+" minecraft:polished_blackstone_bricks");
                    s.runCommand("setblock "+x+" 115 "+z+" minecraft:sea_lantern");
                }
            }
            // Invisible vanilla light blocks illuminate the actor without altering the mod renderer.
            for(int z=-24;z<=24;z+=6) s.runCommand("setblock 0 112 "+z+" minecraft:light[level=11]");
            s.runCommand("weather clear");
            s.runCommand("time set 18000");
            s.runCommand("time pause");
            s.runCommand("tp @a 0.5 111 15.5 180 -10");
            ctx.waitFor(mc -> mc.player != null && Math.abs(mc.player.getY()-111)<0.05
                && Math.abs(mc.player.getZ()-15.5)<0.2 && mc.level.getDefaultClockTime()%24000L>=17998L
                && mc.level.getDefaultClockTime()%24000L<18020L,250);
            world.getClientLevel().waitForChunksRender();
            ctx.runOnClient(mc -> {
                ModConfig.hudEnabled=false;
                ModConfig.battery=false;
                mc.options.hideGui=false; // These cosmetics intentionally honor F1; keep them visible.
                for (Module m: ModuleManager.all()) if(m.isEnabled()) m.setEnabled(false);
                set("Neon Studio","Neon Palette","0");
                set("Neon Studio","Neon Detail","3");
                set("Neon Studio","Halo Style","3");
                set("Neon Studio","World Glow","100");
                set("Neon Studio","Halo Radius","2.2");
                enable("Neon Studio");
                set("Custom Sky","Aurora Strength","100");
                set("Custom Sky","Star Count","1000");
                enable("Custom Sky");
                set("Aura","Shape","4");
                set("Aura","Aura Finish","1");
                set("Aura","Radius","1.25");
                enable("Aura");
                set("Trails","Style","5");
                set("Trails","Colors","4");
                set("Trails","Length","2.0");
                set("Trails","Trail Height","1.0");
                enable("Trails");
                set("Ground Aura","Style","6");
                set("Ground Aura","Color Mode","3");
                set("Ground Aura","Radius","1.45");
                enable("Ground Aura");
                set("Motion Art","Companion","2");
                enable("Motion Art");
                set("Glow Effects","Shape","3");
                enable("Glow Effects");
                enable("Jump Effect");
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                set("Free Look","Distance","4.5");
                enable("Free Look");
                FreeLookModule.INSTANCE.onActivationKey(true);
                require(FreeLookModule.INSTANCE.isActive(),"camera orbit inactive");
            });
            ctx.waitTicks(245); // Let vanilla command-feedback chat fully fade.
            mark("ready");
            System.out.println("CV_PROMO_READY real singleplayer render");
            try {Files.createDirectories(OUT.resolve("frames"));}catch(Exception e){throw new AssertionError(e);}
            System.out.println("CV_PROMO_RENDER_TARGET_CAPTURE begin");
            boolean walk=false, jumped1=false, jumped2=false;
            double angle=0;
            long start=System.nanoTime();
            double startZ=ctx.computeOnClient(mc -> mc.player.getZ());
            try {
                while (true) {
                    double t=(System.nanoTime()-start)/1e9;
                    if(t>12.2) break;
                    // Ease the real Free Look camera around a stationary-then-moving avatar.
                    double desired=65.0*Math.sin(Math.min(1.0,t/12.0)*Math.PI*0.82);
                    double delta=desired-angle;
                    angle=desired;
                    ctx.runOnClient(mc -> {
                        FreeLookModule.INSTANCE.addMouse(delta/0.15,0);
                        FreeLookModule.INSTANCE.distance.set((float)(4.5+0.55*Math.min(1,t/10)));
                    });
                    if(!walk && t>=2.8 && t<9.0) {
                        ctx.getInput().holdKey(GLFW.GLFW_KEY_W); walk=true;
                        System.out.println("CV_PROMO_WALK");
                    }
                    if(walk && t>=9.0) {ctx.getInput().releaseKey(GLFW.GLFW_KEY_W);walk=false;}
                    if(!jumped1 && t>=4.1) {ctx.getInput().holdKeyFor(GLFW.GLFW_KEY_SPACE,2);jumped1=true;}
                    if(!jumped2 && t>=7.0) {ctx.getInput().holdKeyFor(GLFW.GLFW_KEY_SPACE,2);jumped2=true;}
                    if(captureFailure.get()!=null) throw new AssertionError(captureFailure.get());
                    if(pending.get()<4) capture(ctx,start);
                    ctx.waitTicks(1);
                }
                double endZ=ctx.computeOnClient(mc -> mc.player.getZ());
                require(Math.abs(endZ-startZ)>3.0,"avatar failed to walk");
                require(jumped1 && jumped2,"jump script incomplete");
                System.out.println("CV_PROMO_MOTION_PASS displacement="+(endZ-startZ));
                ctx.waitFor(mc -> pending.get()==0,240);
                if(captureFailure.get()!=null) throw new AssertionError(captureFailure.get());
                require(captured.get()>=100,"insufficient original rendered frames "+captured.get());
                System.out.println("CV_PROMO_FRAME_COUNT "+captured.get());
                writers.shutdown();
                mark("complete");
            } finally {if(walk)ctx.getInput().releaseKey(GLFW.GLFW_KEY_W);}
        }
        ctx.waitFor(mc -> mc.level == null && mc.player == null,200);
        System.out.println("CV_PROMO_COMPLETE");
    }
    /** Official Minecraft readback, as in the earlier normal-frame QA tests.
     * Samples successive actual main target frames; never re-renders or paints synthetic frames. */
    private void capture(ClientGameTestContext ctx,long start) {
        final int index=captured.incrementAndGet();
        pending.incrementAndGet();
        ctx.runOnClient(mc -> {
            long micros=(System.nanoTime()-start)/1000L;
            Path target=OUT.resolve("frames").resolve(String.format(Locale.ROOT,"%09d-%05d.png",micros,index));
            Screenshot.takeScreenshot(mc.getMainRenderTarget(), image -> {
                try {
                    writers.execute(() -> {
                        try(image){image.writeToFile(target);}
                        catch(Throwable e){captureFailure.compareAndSet(null,e);}
                        finally{pending.decrementAndGet();}
                    });
                } catch(Throwable e){image.close();captureFailure.compareAndSet(null,e);pending.decrementAndGet();}
            });
        });
    }
    private static void mark(String name) {
        try {Files.createDirectories(OUT);Files.writeString(OUT.resolve(name),"ok");}
        catch(Exception e){throw new AssertionError(e);}
    }
    private static Module module(String name){return ModuleManager.all().stream().filter(m->m.name().equals(name)).findFirst().orElseThrow();}
    private static void enable(String name){module(name).setEnabled(true);}
    private static void set(String name,String key,String value){
        module(name).settings().stream().filter(setting->setting.name().equals(key)).findFirst().orElseThrow().deserialize(value);
    }
    private static void require(boolean ok,String reason){if(!ok)throw new AssertionError(reason);}
}
