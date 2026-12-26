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
    public static final double ANGLE=AURA?-37:WINTER?19:SHAPE?-4:-5;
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
            s.runCommand("weather clear");s.runCommand("time set "+(AURA?13200:SHAPE?12500:WINTER?11800:11500));s.runCommand("time pause");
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
                // Hand-built garden around genuine cherry features; no repeated slab canopy.
                s.runCommand("fill -18 110 -23 18 110 23 minecraft:grass_block");
                for(int z=-18;z<23;z++){
                    int bend=(int)Math.round(1.5*Math.sin(z*0.22));
                    for(int x=-2;x<=2;x++)s.runCommand("setblock "+(x+bend)+" 110 "+z+" minecraft:"+(((x+z)&3)==0?"mossy_cobblestone":"gravel"));
                    for(int x:new int[]{-4,4})if((z+x)%3==0)s.runCommand("setblock "+(x+bend)+" 111 "+z+" minecraft:pink_petals[flower_amount=3]");
                }
                for(int[] pt:new int[][]{{-7,17},{6,13},{-6,6},{8,3},{-8,-4},{5,-9},{-11,-12},{12,-16}}){
                    int x=pt[0],z=pt[1];
                    s.runCommand("place feature minecraft:cherry "+x+" 111 "+z);
                }
                // Curving close-up boughs cross the walk. Give the actual leaf emitter
                // surfaces directly above and ahead of the moving camera.
                for(int[] b:new int[][]{{3,16,-1},{-3,10,1},{3,5,-1},{-3,-2,1},{4,-7,-1}}){
                    int x=b[0],z=b[1],d=b[2];
                    s.runCommand("fill "+x+" 111 "+z+" "+x+" 114 "+z+" minecraft:cherry_log");
                    s.runCommand("setblock "+(x+d)+" 115 "+z+" minecraft:cherry_log[axis=x]");
                    s.runCommand("setblock "+(x+2*d)+" 115 "+z+" minecraft:cherry_log[axis=x]");
                    int bx=x+2*d;
                    s.runCommand("fill "+(bx-2)+" 116 "+(z-2)+" "+(bx+2)+" 116 "+(z+2)+" minecraft:cherry_leaves[persistent=true]");
                    s.runCommand("fill "+(bx-1)+" 115 "+(z-1)+" "+(bx+2)+" 115 "+(z+1)+" minecraft:cherry_leaves[persistent=true]");
                    s.runCommand("fill "+(bx-1)+" 117 "+(z-1)+" "+(bx+1)+" 117 "+(z+1)+" minecraft:cherry_leaves[persistent=true]");
                    s.runCommand("setblock "+(bx-2)+" 115 "+(z-1)+" minecraft:cherry_leaves[persistent=true]");
                    s.runCommand("setblock "+(bx+2)+" 115 "+(z+1)+" minecraft:cherry_leaves[persistent=true]");
                }
                for(int x=-18;x<=18;x+=4){
                    int h=(int)(119+3*Math.cos(x*.3));
                    s.runCommand("fill "+x+" 110 -26 "+(x+3)+" "+h+" -24 minecraft:moss_block");
                    s.runCommand("fill "+x+" "+h+" -26 "+(x+3)+" "+(h+2)+" -25 minecraft:azalea_leaves[persistent=true]");
                }
                // Roofed pavilion at the end of the walk.
                s.runCommand("fill -7 110 -21 7 111 -13 minecraft:polished_andesite");
                s.runCommand("fill -6 112 -20 6 112 -14 minecraft:cherry_planks");
                for(int x:new int[]{-5,5})for(int z:new int[]{-19,-15}){
                    s.runCommand("fill "+x+" 113 "+z+" "+x+" 117 "+z+" minecraft:stripped_cherry_log");
                    s.runCommand("setblock "+(x<0?-4:4)+" 116 "+z+" minecraft:lantern[hanging=true]");
                }
                s.runCommand("fill -7 117 -21 7 117 -13 minecraft:deepslate_tiles");
                s.runCommand("fill -6 118 -20 6 118 -14 minecraft:polished_deepslate");
                s.runCommand("fill -5 119 -19 5 119 -15 minecraft:deepslate_tiles");
                s.runCommand("fill -4 120 -18 4 120 -16 minecraft:polished_deepslate");
                s.runCommand("fill -3 121 -17 3 121 -17 minecraft:deepslate_tile_slab");
                // Small water garden, rocky banks, low warm lamps.
                s.runCommand("fill 3 110 -4 12 110 7 minecraft:water");
                for(int[] pt:new int[][]{{3,3},{4,7},{8,8},{12,-2},{10,-4},{3,-4}}){
                    s.runCommand("setblock "+pt[0]+" 110 "+pt[1]+" minecraft:mossy_cobblestone");
                    s.runCommand("setblock "+pt[0]+" 111 "+pt[1]+" minecraft:moss_carpet");
                }
                for(int[] pt:new int[][]{{4,4},{6,1},{9,-2},{8,6}})s.runCommand("setblock "+pt[0]+" 111 "+pt[1]+" minecraft:lily_pad");
                for(int x:new int[]{-4,4})for(int z:new int[]{-11,9,18}){
                    s.runCommand("setblock "+x+" 111 "+z+" minecraft:stone_brick_wall");
                    s.runCommand("setblock "+x+" 112 "+z+" minecraft:lantern");
                }
            }
            for(int z=-20;z<22;z+=4)s.runCommand("setblock 0 114 "+z+" minecraft:light[level=13]");
            s.runCommand("attribute @p minecraft:movement_speed base set "+(WINTER?"0.019":"0.007"));
            if(SHAPE){s.runCommand("setblock 7 118 21 minecraft:polished_deepslate");s.runCommand("tp @a 7.5 119 21.5 164 18");}else s.runCommand("tp @a 0.5 111 17.5 180 "+(AURA?41:WINTER?31:-3));
            ctx.waitFor(mc->mc.player!=null&&Math.abs(mc.player.getY()-(SHAPE?119:111))<0.05&&Math.abs(mc.player.getZ()-(SHAPE?21.5:17.5))<.15,300);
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
                } else {set("Falling Leaves","Density","20");enable("Falling Leaves");}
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