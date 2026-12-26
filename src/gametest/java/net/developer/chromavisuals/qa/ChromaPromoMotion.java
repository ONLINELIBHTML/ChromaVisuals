package net.developer.chromavisuals.qa;
import java.nio.file.Files;
import java.nio.file.Path;
import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.ModuleManager;
import net.developer.chromavisuals.module.overview.FreeLookModule;
import net.developer.chromavisuals.module.visuals.CustomCrosshairModule;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.CameraType;
import net.minecraft.client.gui.screens.TitleScreen;
import org.lwjgl.glfw.GLFW;

/** Offline QA only. All imagery comes from an isolated generated game world. */
public final class ChromaPromoMotion implements FabricClientGameTest {
    public static final String SCENE=System.getenv("CV_SCENE");
    public static final int COUNT=Integer.parseInt(System.getenv("CV_FRAME_COUNT"));
    public static final boolean AURA="astrolabe".equals(SCENE), WINTER="winter".equals(SCENE), SHAPE="dome".equals(SCENE), LEAF="leaves".equals(SCENE);
    public static final double ANGLE=AURA?-37:WINTER?19:SHAPE?-6:-5;
    public static final float DISTANCE=AURA?9f:WINTER?4.5f:4f;
    static boolean second;
    static void change() {
        if(AURA) set("Ground Aura","Style","3");
        if(SHAPE) set("Shape Guide","Shape","2");
        second=true;
    }
    private static void seedGuide(){
        try{
            Module m=module("Shape Guide");
            var v=m.getClass().getDeclaredField("center");v.setAccessible(true);
            v.set(m,new net.minecraft.core.BlockPos(0,111,-3));
        }catch(Exception e){throw new AssertionError("fixture origin",e);}
    }
    @Override public void runTest(ClientGameTestContext ctx) {
        ctx.waitForScreen(TitleScreen.class);
        require(AURA||WINTER||SHAPE||LEAF,"unknown scene");
        require(FabricLoader.getInstance().getModContainer("chromavisuals").orElseThrow().getMetadata().getVersion().getFriendlyString().equals("1.0.0-beta.16-rc.5"),"wrong RC.5");
        ctx.getInput().resizeWindow(1024,1280);
        try(TestSingleplayerContext world=ctx.worldBuilder().create()) {
            world.getClientLevel().waitForChunksRender();
            ctx.waitFor(mc->mc.level!=null&&mc.player!=null&&mc.screen==null,300);
            var s=world.getServer();s.runCommand("gamemode creative @a");
            s.runCommand("weather clear");s.runCommand("time set "+(AURA?13200:SHAPE?12500:WINTER?11800:5800));s.runCommand("time pause");
            s.runCommand("fill -19 109 -24 19 109 24 minecraft:stone");
            s.runCommand("fill -19 110 -24 19 123 24 minecraft:air");
            String stone=AURA?"polished_blackstone":SHAPE?"polished_deepslate":WINTER?"stone_bricks":"moss_block";
            s.runCommand("fill -18 110 -23 18 110 23 minecraft:"+stone);
            if(AURA || SHAPE){
                for(int x:new int[]{-10,10})for(int z=-19;z<20;z+=6){
                    s.runCommand("fill "+x+" 111 "+z+" "+x+" 114 "+z+" minecraft:"+(AURA?"chiseled_polished_blackstone":"waxed_oxidized_cut_copper"));
                    s.runCommand("setblock "+x+" 115 "+z+" minecraft:"+(AURA?"pearlescent_froglight":"ochre_froglight"));
                    s.runCommand("fill "+(x<0?-8:8)+" 110 "+z+" "+(x<0?-8:8)+" 110 "+(z+2)+" minecraft:"+(AURA?"purple_stained_glass":"oxidized_copper"));
                }
                s.runCommand("fill -17 111 -20 17 122 -20 minecraft:"+(AURA?"polished_blackstone_bricks":"gray_terracotta"));
                for(int x=-12;x<=12;x+=4){
                    s.runCommand("fill "+x+" 111 -19 "+x+" 120 -19 minecraft:"+(AURA?"crying_obsidian":"chiseled_copper"));
                    s.runCommand("setblock "+x+" 121 -19 minecraft:sea_lantern");
                }
            } else if(WINTER) {
                for(int x:new int[]{-6,6})for(int z=-19;z<21;z+=8){
                    s.runCommand("fill "+x+" 111 "+z+" "+x+" 115 "+z+" minecraft:spruce_log");
                    s.runCommand("fill "+(x-2)+" 114 "+(z-2)+" "+(x+2)+" 115 "+(z+2)+" minecraft:spruce_leaves[persistent=true]");
                    s.runCommand("fill "+(x-1)+" 116 "+(z-1)+" "+(x+1)+" 117 "+(z+1)+" minecraft:spruce_leaves[persistent=true]");
                    s.runCommand("setblock "+x+" 118 "+z+" minecraft:spruce_leaves[persistent=true]");
                    s.runCommand("setblock "+(x<0?-4:4)+" 111 "+(z+2)+" minecraft:lantern");
                }
            } else {
                for(int x:new int[]{-6,6})for(int z=-19;z<21;z+=7){
                    s.runCommand("fill "+x+" 111 "+z+" "+x+" 116 "+z+" minecraft:cherry_log");
                    s.runCommand("fill "+(x-4)+" 116 "+(z-3)+" "+(x+4)+" 117 "+(z+3)+" minecraft:cherry_leaves[persistent=true]");
                    s.runCommand("fill "+(x-3)+" 118 "+(z-2)+" "+(x+3)+" 118 "+(z+2)+" minecraft:cherry_leaves[persistent=true]");
                    s.runCommand("setblock "+(x<0?-4:4)+" 115 "+z+" minecraft:lantern[hanging=true]");
                }
                s.runCommand("fill -2 110 -21 2 110 22 minecraft:rooted_dirt");
            }
            for(int z=-20;z<22;z+=4)s.runCommand("setblock 0 114 "+z+" minecraft:light[level=13]");
            s.runCommand("attribute @p minecraft:movement_speed base set "+(WINTER?"0.019":"0.007"));
            s.runCommand("tp @a 0.5 111 17.5 180 "+(AURA?41:WINTER?31:SHAPE?0:-3));
            ctx.waitFor(mc->mc.player!=null&&Math.abs(mc.player.getY()-111)<0.05&&Math.abs(mc.player.getZ()-17.5)<.15,300);
            world.getClientLevel().waitForChunksRender();
            ctx.runOnClient(mc->{
                ModConfig.hudEnabled=false;ModConfig.battery=false;mc.options.hideGui=false;
                for(Module m:ModuleManager.all())if(m.isEnabled())m.setEnabled(false);
                if(AURA){
                    set("Ground Aura","Style","6");set("Ground Aura","Radius","1.35");set("Ground Aura","Speed","0.6");set("Ground Aura","Brightness","100");set("Ground Aura","Color Mode","1");set("Ground Aura","Color","255,192,95,255,c");set("Ground Aura","Second Color","124,225,255,255,c");enable("Ground Aura");
                } else if(WINTER) {
                    set("Winter","Snowfall Density","9");set("Winter","Accumulation Time","2");set("Winter","Snow Speed","40");set("Winter","Footprint Size","1.6");enable("Winter");
                } else if(SHAPE){
                    set("Shape Guide","Shape","0");set("Shape Guide","Radius","3.5");set("Shape Guide","Color","106,238,206,255,c");enable("Shape Guide");
                } else {set("Falling Leaves","Density","10");enable("Falling Leaves");}
                mc.options.setCameraType((AURA||WINTER)?CameraType.THIRD_PERSON_BACK:CameraType.FIRST_PERSON);
                if(SHAPE||LEAF)set("Free Look","View","1");
                set("Free Look","Distance",Float.toString(DISTANCE));enable("Free Look");FreeLookModule.INSTANCE.onActivationKey(true);
                require(FreeLookModule.INSTANCE.isActive(),"free look inactive");
                FreeLookModule.resetOffsets();FreeLookModule.INSTANCE.addMouse(ANGLE/.15,0);
            });
            ctx.waitTicks(240); if(SHAPE){ctx.runOnClient(mc->seedGuide()); ctx.waitTicks(12);}
            double z0=ctx.computeOnClient(mc->mc.player.getZ());
            if(!SHAPE)ctx.getInput().holdKey(GLFW.GLFW_KEY_W);
            try{ctx.runOnClient(mc->SmoothCapture.start());ctx.waitFor(mc->SmoothCapture.finished(),2400);SmoothCapture.assertComplete();}
            finally{if(!SHAPE)ctx.getInput().releaseKey(GLFW.GLFW_KEY_W);ctx.runOnClient(mc->SmoothCapture.stop());}
            double z1=ctx.computeOnClient(mc->mc.player.getZ());
            require(SHAPE||(z1<z0-.4&&z1>-22),"movement outside stage "+z0+" -> "+z1);
            require(second,"capture incomplete");
            System.out.println("CV_SMOOTH_CAPTURE "+SCENE+" frames="+COUNT+" displacement="+(z1-z0));
            try{Files.writeString(Path.of(System.getenv("CV_CAPTURE_DIR")).resolve("complete"),"ok");}catch(Exception e){throw new AssertionError(e);}
        }
        ctx.waitFor(mc->mc.level==null&&mc.player==null,200);System.out.println("CV_SMOOTH_COMPLETE");
    }
    private static Module module(String n){return ModuleManager.all().stream().filter(m->m.name().equals(n)).findFirst().orElseThrow();}
    private static void enable(String n){module(n).setEnabled(true);}
    private static void set(String n,String key,String val){module(n).settings().stream().filter(s->s.name().equals(key)).findFirst().orElseThrow().deserialize(val);}
    private static void require(boolean ok,String r){if(!ok)throw new AssertionError(r);}
}