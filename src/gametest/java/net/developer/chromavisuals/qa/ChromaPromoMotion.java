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
        String scene=System.getenv("CV_SCENE");
        boolean koi="companions".equals(scene), block="outlines".equals(scene), jump="halos".equals(scene);
        require(koi||block||jump,"unknown scene");
        ctx.getInput().resizeWindow(864,1080);
        try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
            world.getClientLevel().waitForChunksRender();
            ctx.waitFor(mc -> mc.level != null && mc.player != null && mc.screen == null,300);
            var s=world.getServer();
            s.runCommand("gamemode creative @a");
            s.runCommand("weather clear");
            int tod=koi?9500:block?5500:13800;
            s.runCommand("time set "+tod);
            s.runCommand("time pause");
            String floor=koi?"moss_block":block?"smooth_sandstone":"deepslate_tiles";
            s.runCommand("fill -23 110 -33 23 110 23 minecraft:"+floor);
            s.runCommand("fill -23 111 -33 23 120 23 minecraft:air");
            if(koi) {
                s.runCommand("fill -2 110 -31 2 110 22 minecraft:cherry_planks");
                for(int x: new int[]{-4,4}) {
                    s.runCommand("fill "+x+" 110 -32 "+x+" 110 23 minecraft:water");
                    for(int z=-30;z<22;z+=7) {
                        int tx=x<0?-8:8;
                        s.runCommand("fill "+tx+" 111 "+z+" "+tx+" 115 "+z+" minecraft:cherry_log");
                        s.runCommand("fill "+(tx-2)+" 115 "+(z-2)+" "+(tx+2)+" 116 "+(z+2)+" minecraft:cherry_leaves[persistent=true]");
                        s.runCommand("fill "+(tx-1)+" 117 "+(z-1)+" "+(tx+1)+" 117 "+(z+1)+" minecraft:cherry_leaves[persistent=true]");
                        s.runCommand("setblock "+(x<0?-3:3)+" 111 "+z+" minecraft:lantern");
                    }
                }
            } else if(block) {
                s.runCommand("fill -18 111 -2 18 115 -2 minecraft:cut_sandstone");
                s.runCommand("fill -18 115 -2 18 115 -2 minecraft:oxidized_cut_copper");
                s.runCommand("fill -18 111 0 18 112 0 minecraft:chiseled_sandstone");
                s.runCommand("fill -18 113 0 18 113 0 minecraft:smooth_sandstone_slab");
                for(int x=-15;x<=15;x+=3) {
                    s.runCommand("setblock "+x+" 112 0 minecraft:waxed_oxidized_copper_grate");
                    s.runCommand("setblock "+(x+1)+" 112 0 minecraft:chiseled_tuff_bricks");
                    s.runCommand("setblock "+x+" 114 -2 minecraft:sea_lantern");
                }
                s.runCommand("item replace entity @a weapon.mainhand with minecraft:amethyst_shard");
            } else {
                s.runCommand("fill -3 110 -32 3 110 20 minecraft:polished_blackstone");
                for(int x:new int[]{-6,6}) {
                    for(int z=-30;z<=20;z+=6) {
                        s.runCommand("fill "+x+" 111 "+z+" "+x+" 114 "+z+" minecraft:chiseled_tuff_bricks");
                        s.runCommand("setblock "+x+" 115 "+z+" minecraft:ochre_froglight");
                        s.runCommand("setblock "+(x<0?-3:3)+" 110 "+z+" minecraft:sea_lantern");
                    }
                }
                for(int z=-22;z<21;z+=4) s.runCommand("setblock 0 113 "+z+" minecraft:light[level=14]");
            }
            double z0=block?4.48:13.5;
            s.runCommand("tp @a 0.5 111 "+z0+" 180 "+(block?4:koi?7:29));
            ctx.waitFor(mc -> mc.player!=null && Math.abs(mc.player.getY()-111)<0.1 && Math.abs(mc.player.getZ()-z0)<0.2,250);
            world.getClientLevel().waitForChunksRender();
            ctx.runOnClient(mc -> {
                ModConfig.hudEnabled=false;
                ModConfig.battery=false;
                mc.options.hideGui=false;
                for(Module m: ModuleManager.all()) if(m.isEnabled()) m.setEnabled(false);
                if(block) {
                    set("Block Outline","Color Mode","1");
                    set("Block Outline","Width","7");
                    set("Block Outline","Fill Opacity","45");
                    set("Block Outline","Smooth Move","true");
                    enable("Block Outline");
                    mc.options.setCameraType(CameraType.FIRST_PERSON);
                } else {
                    set("Neon Studio","Neon Detail","3");
                    set("Neon Studio","Neon Palette",koi?"1":"2");
                    set("Neon Studio","World Glow","100");
                    set("Neon Studio","Halo Style","3");
                    set("Neon Studio","Halo Radius","1.7");
                    enable("Neon Studio");
                    if(koi) {
                        set("Motion Art","Companion","3");
                        set("Motion Art","Season","1");
                        set("Motion Art","Footprints","false");
                        enable("Motion Art");
                    }
                    mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                    set("Free Look","Distance",koi?"3.6":"5.6");
                    enable("Free Look");
                    FreeLookModule.INSTANCE.onActivationKey(true);
                    require(FreeLookModule.INSTANCE.isActive(),"no camera orbit");
                    FreeLookModule.INSTANCE.addMouse((koi?30.0:28.0)/0.15,0);
                }
            });
            ctx.waitTicks(255); // Allow all vanilla command hints to fade before the first recorded frame.
            mark("ready");
            try {Files.createDirectories(OUT.resolve("frames"));}catch(Exception e){throw new AssertionError(e);}
            System.out.println("CV_PROMO_RENDER_TARGET_CAPTURE "+scene);
            boolean walk=false,switched=false,third=false;
            double angle=0,startZ=ctx.computeOnClient(mc -> mc.player.getZ());
            long start=System.nanoTime(); int jumps=0,targetHits=0;
            double maxHeight=111.0;
            try {
                while(true) {
                    double t=(System.nanoTime()-start)/1e9;
                    if(t>12.2) break;
                    if(block) {
                        float yaw=(float)(180+33*Math.sin(t*0.94-0.66));
                        float pitch=(float)(6.5+4.6*Math.sin(t*1.38));
                        ctx.runOnClient(mc->{mc.player.setYRot(yaw); mc.player.setXRot(pitch);});
                        if(ctx.computeOnClient(mc->mc.hitResult instanceof net.minecraft.world.phys.BlockHitResult h && h.getType()==net.minecraft.world.phys.HitResult.Type.BLOCK)) targetHits++;
                    } else {
                        double desired=koi?18*Math.sin(t*.74):13*Math.sin(t*.8);
                        double delta=desired-angle; angle=desired;
                        ctx.runOnClient(mc->FreeLookModule.INSTANCE.addMouse(delta/0.15,0));
                        boolean shouldWalk=koi?t>=1.2&&t<7.4:t>=.7&&t<10.0;
                        if(shouldWalk&&!walk) {ctx.getInput().holdKey(GLFW.GLFW_KEY_W);walk=true;}
                        if(!shouldWalk&&walk) {ctx.getInput().releaseKey(GLFW.GLFW_KEY_W);walk=false;}
                        if(koi && !switched && t>4.0) {ctx.runOnClient(mc->set("Motion Art","Companion","1"));switched=true;}
                        if(koi && !third && t>8.0) {ctx.runOnClient(mc->set("Motion Art","Companion","3"));third=true;}
                        if(jump) {
                            if(t>0.38+1.82*jumps && jumps<7) {
                                if(jumps==3) ctx.runOnClient(mc->{set("Neon Studio","Halo Style","4");set("Neon Studio","Neon Palette","3");});
                                ctx.getInput().holdKeyFor(GLFW.GLFW_KEY_SPACE,2); jumps++;
                            }
                            maxHeight=Math.max(maxHeight,ctx.computeOnClient(mc->mc.player.getY()));
                        }
                    }
                    if(captureFailure.get()!=null) throw new AssertionError(captureFailure.get());
                    if(pending.get()<4) capture(ctx,start);
                    ctx.waitTicks(1);
                }
                double endZ=ctx.computeOnClient(mc -> mc.player.getZ());
                require(block || Math.abs(endZ-startZ)>3.0,"no world displacement");
                require(!block || targetHits>60,"few aimed blocks: "+targetHits);
                require(!koi || (switched && third),"missing two companion selections");
                require(!jump || (jumps>=4 && maxHeight>111.55),"missing airborne jumps");
                System.out.println("CV_PROMO_MOTION_PASS scene="+scene+" displacement="+(endZ-startZ)+" outlineTargetTicks="+targetHits+" jumps="+jumps+" maxY="+maxHeight);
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
