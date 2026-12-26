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

public final class ChromaPromoMotion implements FabricClientGameTest {
    public static final String SCENE=System.getenv("CV_SCENE");
    public static final int COUNT=Integer.parseInt(System.getenv("CV_FRAME_COUNT"));
    public static final boolean HALO=SCENE.equals("halos"), HAND=SCENE.equals("hand"), WISPS=SCENE.equals("wisps");
    @Override public void runTest(ClientGameTestContext ctx) {
        ctx.waitForScreen(TitleScreen.class);
        require(HALO||HAND||WISPS,"unknown QA scene "+SCENE);
        require(FabricLoader.getInstance().getModContainer("chromavisuals").orElseThrow().getMetadata()
            .getVersion().getFriendlyString().equals("1.0.0-beta.16-rc.5"),"wrong RC.5");
        ctx.getInput().resizeWindow(576,1024);
        try(TestSingleplayerContext world=ctx.worldBuilder().create()) {
            world.getClientLevel().waitForChunksRender();
            ctx.waitFor(mc->mc.level!=null&&mc.player!=null&&mc.screen==null,300);
            var s=world.getServer();
            s.runCommand("gamemode creative @a");
            s.runCommand("weather clear");
            s.runCommand("time set "+(HAND?14200:18000)); s.runCommand("time pause");
            String base=WISPS?"moss_block":HAND?"polished_blackstone":"deepslate_tiles";
            s.runCommand("fill -20 110 -32 20 110 23 minecraft:"+base);
            s.runCommand("fill -20 111 -32 20 120 23 minecraft:air");
            double startZ=HALO?0.5:18.5;
            if(HALO) {
                s.runCommand("fill -9 110 -9 9 110 9 minecraft:polished_deepslate");
                for(int x:new int[]{-8,8}) for(int z:new int[]{-8,8}) {
                    s.runCommand("fill "+x+" 111 "+z+" "+x+" 115 "+z+" minecraft:polished_blackstone_bricks");
                    s.runCommand("setblock "+x+" 116 "+z+" minecraft:amethyst_block");
                    s.runCommand("setblock "+x+" 115 "+(z-1)+" minecraft:sea_lantern");
                }
                for(int x:new int[]{-7,7}) for(int z=-6;z<=6;z+=3) s.runCommand("setblock "+x+" 110 "+z+" minecraft:amethyst_block");
                s.runCommand("setblock 0 114 0 minecraft:light[level=14]");
            } else if(HAND) {
                s.runCommand("fill -2 110 -31 2 110 22 minecraft:polished_deepslate");
                for(int x:new int[]{-4,4}) {
                    s.runCommand("fill "+x+" 111 -32 "+x+" 114 23 minecraft:polished_blackstone_bricks");
                    s.runCommand("fill "+x+" 115 -32 "+x+" 115 23 minecraft:oxidized_cut_copper");
                    for(int z=-30;z<22;z+=5) {
                        s.runCommand("setblock "+x+" 112 "+z+" minecraft:sea_lantern");
                        s.runCommand("setblock "+x+" 113 "+z+" minecraft:cyan_stained_glass");
                        s.runCommand("setblock "+(x<0?-2:2)+" 110 "+z+" minecraft:sea_lantern");
                    }
                }
                for(int z=-24;z<21;z+=5) s.runCommand("setblock 0 113 "+z+" minecraft:light[level=10]");
                s.runCommand("item replace entity @p weapon.mainhand with minecraft:diamond_sword");
            } else {
                s.runCommand("fill -2 110 -31 2 110 22 minecraft:dark_oak_planks");
                for(int x:new int[]{-5,5}) {
                    for(int z=-30;z<22;z+=5) {
                        s.runCommand("fill "+x+" 111 "+z+" "+x+" 115 "+z+" minecraft:dark_oak_log");
                        s.runCommand("fill "+(x-2)+" 115 "+(z-2)+" "+(x+2)+" 117 "+(z+2)+" minecraft:azalea_leaves[persistent=true]");
                        s.runCommand("setblock "+(x<0?-3:3)+" 111 "+z+" minecraft:soul_lantern");
                    }
                }
                for(int z=-22;z<21;z+=4) s.runCommand("setblock 0 113 "+z+" minecraft:light[level=10]");
            }
            s.runCommand("attribute @p minecraft:movement_speed base set "+(HAND?"0.022":"0.025"));
            s.runCommand("tp @a 0.5 111 "+startZ+" 180 "+(HALO?46:HAND?2:10));
            ctx.waitFor(mc->mc.player!=null&&Math.abs(mc.player.getY()-111)<0.05&&Math.abs(mc.player.getZ()-startZ)<.1,300);
            world.getClientLevel().waitForChunksRender();
            ctx.runOnClient(mc->{
                ModConfig.hudEnabled=false; ModConfig.battery=false; mc.options.hideGui=false;
                for(Module m:ModuleManager.all()) if(m.isEnabled()) m.setEnabled(false);
                if(HALO) {
                    set("Neon Studio","Neon Detail","3");
                    set("Neon Studio","Neon Palette","1");
                    set("Neon Studio","World Glow","100");
                    set("Neon Studio","Halo Style","2");
                    set("Neon Studio","Halo Radius","1.6");
                    enable("Neon Studio");
                } else if(HAND) {
                    set("Hand Shader","Color Mode","1");
                    set("Hand Shader","Strength","160");
                    set("Hand Shader","Speed","1.4");
                    set("Hand Shader","Glow","true");
                    set("Hand Shader","Glow Size","11");
                    set("Hand Shader","Glow Softness","3");
                    enable("Hand Shader");
                    set("Custom Hand","Offset X","-0.47");
                    set("Custom Hand","Offset Y","0.16");
                    set("Custom Hand","Offset Z","0.26");
                    set("Custom Hand","Scale","0.88");
                    set("Custom Hand","Turn Left/Right","32");
                    set("Custom Hand","Roll","22");
                    set("Custom Hand","No Cooldown Dip","true");
                    set("Custom Hand","Swing Style","1");
                    enable("Custom Hand");
                } else {
                    set("Neon Studio","Neon Detail","3");
                    set("Neon Studio","Neon Palette","2");
                    set("Neon Studio","World Glow","100");
                    enable("Neon Studio");
                    set("Ambient Mist","Mist Type","8");
                    set("Ambient Mist","Colors","4");
                    set("Ambient Mist","Radius","5");
                    set("Ambient Mist","Density","9");
                    set("Ambient Mist","Height","3.5");
                    set("Ambient Mist","Size","0.53");
                    enable("Ambient Mist");
                }
                mc.options.setCameraType(HAND?CameraType.FIRST_PERSON:CameraType.THIRD_PERSON_BACK);
                if(HAND)set("Free Look","View","1");
                set("Free Look","Distance",HALO?"7.6":"4.0");
                enable("Free Look"); FreeLookModule.INSTANCE.onActivationKey(true);
                require(FreeLookModule.INSTANCE.isActive(),"camera orbit inactive");
                FreeLookModule.resetOffsets();
                FreeLookModule.INSTANCE.addMouse((HALO?16:HAND?-13:24)/0.15,0);
            });
            ctx.waitTicks(250);
            double z0=ctx.computeOnClient(mc->mc.player.getZ());
            if(!HALO)ctx.getInput().holdKey(GLFW.GLFW_KEY_W);
            try {
                if(HALO)ctx.getInput().holdKeyFor(GLFW.GLFW_KEY_SPACE,2);
                ctx.runOnClient(mc->SmoothCapture.start());
                if(HALO) for(int n=36;n<COUNT;n+=36) {
                    final int idx=n;
                    ctx.waitFor(mc->SmoothCapture.readCount()>=idx||SmoothCapture.finished(),600);
                    if(idx==180)ctx.runOnClient(mc->{set("Neon Studio","Halo Style","1");set("Neon Studio","Neon Palette","3");});
                    ctx.getInput().holdKeyFor(GLFW.GLFW_KEY_SPACE,3);
                }
                ctx.waitFor(mc->SmoothCapture.finished(),1800);
                SmoothCapture.assertComplete();
            } finally {
                if(!HALO)ctx.getInput().releaseKey(GLFW.GLFW_KEY_W);
                ctx.runOnClient(mc->SmoothCapture.stop());
            }
            double z1=ctx.computeOnClient(mc -> mc.player.getZ());
            require(HALO?SmoothCapture.maxY()>111.55:(Math.abs(z1-z0)>1.0&&z1>-30),"motion outside scene");
            require(!HAND||SmoothCapture.swings()>=3,"hands did not swing");
            System.out.println("CV_SMOOTH_CAPTURE scene="+SCENE+" frames="+COUNT+" displacement="+(z1-z0)+" maxY="+SmoothCapture.maxY()+" swings="+SmoothCapture.swings());
            try{Files.writeString(Path.of(System.getenv("CV_CAPTURE_DIR")).resolve("complete"),"ok");}
            catch(Exception e){throw new AssertionError(e);}
        }
        ctx.waitFor(mc->mc.level==null&&mc.player==null,200);System.out.println("CV_SMOOTH_COMPLETE");
    }
    private static Module module(String n){return ModuleManager.all().stream().filter(m->m.name().equals(n)).findFirst().orElseThrow();}
    private static void enable(String n){module(n).setEnabled(true);}
    private static void set(String n,String key,String val){module(n).settings().stream().filter(s->s.name().equals(key)).findFirst().orElseThrow().deserialize(val);}
    private static void require(boolean ok,String r){if(!ok)throw new AssertionError(r);}
}
