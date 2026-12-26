package net.developer.chromavisuals.qa;

import java.nio.file.Files;
import java.nio.file.Path;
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

/** Real RC.5 cosmetic in an isolated generated world, not a release source set. */
public final class ChromaPromoMotion implements FabricClientGameTest {
    @Override public void runTest(ClientGameTestContext ctx) {
        ctx.waitForScreen(TitleScreen.class);
        require(FabricLoader.getInstance().getModContainer("chromavisuals").orElseThrow().getMetadata()
            .getVersion().getFriendlyString().equals("1.0.0-beta.16-rc.5"),"wrong RC.5 production version");
        ctx.getInput().resizeWindow(720,900);
        try(TestSingleplayerContext world=ctx.worldBuilder().create()) {
            world.getClientLevel().waitForChunksRender();
            ctx.waitFor(mc->mc.level!=null&&mc.player!=null&&mc.screen==null,300);
            var s=world.getServer();
            s.runCommand("gamemode creative @a");
            s.runCommand("fill -23 110 -33 23 110 23 minecraft:moss_block");
            s.runCommand("fill -23 111 -33 23 120 23 minecraft:air");
            s.runCommand("fill -2 110 -31 2 110 22 minecraft:cherry_planks");
            for(int x:new int[]{-4,4}) {
                s.runCommand("fill "+x+" 110 -32 "+x+" 110 23 minecraft:water");
                for(int z=-30;z<22;z+=7) {
                    int tx=x<0?-8:8;
                    s.runCommand("fill "+tx+" 111 "+z+" "+tx+" 115 "+z+" minecraft:cherry_log");
                    s.runCommand("fill "+(tx-2)+" 115 "+(z-2)+" "+(tx+2)+" 116 "+(z+2)+" minecraft:cherry_leaves[persistent=true]");
                    s.runCommand("fill "+(tx-1)+" 117 "+(z-1)+" "+(tx+1)+" 117 "+(z+1)+" minecraft:cherry_leaves[persistent=true]");
                    s.runCommand("setblock "+(x<0?-3:3)+" 111 "+z+" minecraft:lantern");
                }
            }
            s.runCommand("weather clear");
            s.runCommand("time set 9500");
            s.runCommand("time pause");
            s.runCommand("attribute @a minecraft:movement_speed base set 0.025");
            s.runCommand("tp @a 0.5 111 18.5 180 5");
            ctx.waitFor(mc->mc.player!=null&&Math.abs(mc.player.getY()-111)<0.05&&Math.abs(mc.player.getZ()-18.5)<.1,300);
            world.getClientLevel().waitForChunksRender();
            ctx.runOnClient(mc->{
                ModConfig.hudEnabled=false; ModConfig.battery=false; mc.options.hideGui=false;
                for(Module m:ModuleManager.all()) if(m.isEnabled()) m.setEnabled(false);
                set("Neon Studio","Neon Detail","3");
                set("Neon Studio","Neon Palette","1");
                set("Neon Studio","World Glow","100");
                enable("Neon Studio");
                set("Motion Art","Companion","1");
                set("Motion Art","Season","1");
                set("Motion Art","Footprints","false");
                enable("Motion Art");
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                set("Free Look","Distance","3.1");
                enable("Free Look");
                FreeLookModule.INSTANCE.onActivationKey(true);
                require(FreeLookModule.INSTANCE.isActive(),"camera orbit inactive");
                FreeLookModule.resetOffsets();
                FreeLookModule.INSTANCE.addMouse(13.0/0.15,0);
            });
            ctx.waitTicks(250);
            double startZ=ctx.computeOnClient(mc->mc.player.getZ());
            ctx.getInput().holdKey(GLFW.GLFW_KEY_W);
            try {
                ctx.runOnClient(mc->SmoothCapture.start());
                ctx.waitFor(mc->SmoothCapture.finished(),1800);
                SmoothCapture.assertComplete();
            } finally { ctx.getInput().releaseKey(GLFW.GLFW_KEY_W); ctx.runOnClient(mc->SmoothCapture.stop()); }
            double endZ=ctx.computeOnClient(mc->mc.player.getZ());
            require(Math.abs(endZ-startZ)>1.0&&endZ>-32,"controlled gameplay movement out of set "+(endZ-startZ));
            System.out.println("CV_SMOOTH_CAPTURE frames=300 displacement="+(endZ-startZ)+" method=renderFrame no skipped samples");
            try {Files.writeString(Path.of(System.getenv("CV_CAPTURE_DIR")).resolve("complete"),"ok");}
            catch(Exception e){throw new AssertionError(e);}
        }
        ctx.waitFor(mc->mc.level==null&&mc.player==null,200);
        System.out.println("CV_SMOOTH_COMPLETE");
    }
    private static Module module(String name){return ModuleManager.all().stream().filter(m->m.name().equals(name)).findFirst().orElseThrow();}
    private static void enable(String name){module(name).setEnabled(true);}
    private static void set(String name,String key,String value){module(name).settings().stream().filter(setting->setting.name().equals(key)).findFirst().orElseThrow().deserialize(value);}
    private static void require(boolean ok,String reason){if(!ok)throw new AssertionError(reason);}
}
