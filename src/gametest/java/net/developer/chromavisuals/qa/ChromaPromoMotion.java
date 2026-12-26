package net.developer.chromavisuals.qa;
import java.nio.file.Files;
import java.nio.file.Path;
import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.ModuleManager;
import net.developer.chromavisuals.module.overview.FreeLookModule;
import net.developer.chromavisuals.waypoint.WaypointManager;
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
    static final boolean HAT="hat".equals(SCENE), CAPE="cape".equals(SCENE), ROUTE="route".equals(SCENE);
    static final double ANGLE=HAT?141:CAPE?-6:18;
    static boolean contrasted;
    static void contrast(){
        if(HAT){set("China Hat","Style","3");}
        if(CAPE){set("Chroma Cape","Style","2");}
        contrasted=true;
    }
    @Override public void runTest(ClientGameTestContext ctx) {
        ctx.waitForScreen(TitleScreen.class);
        require(HAT||CAPE||ROUTE,"unknown scene");
        require(FabricLoader.getInstance().getModContainer("chromavisuals").orElseThrow().getMetadata().getVersion().getFriendlyString().equals("1.0.0-beta.16-rc.5"),"wrong RC.5");
        ctx.getInput().resizeWindow(1024,1280);
        try(TestSingleplayerContext world=ctx.worldBuilder().create()) {
            world.getClientLevel().waitForChunksRender();
            ctx.waitFor(mc->mc.level!=null&&mc.player!=null&&mc.screen==null,300);
            var s=world.getServer();s.runCommand("gamemode creative @a");
            s.runCommand("weather clear");s.runCommand("time set "+(HAT?13800:CAPE?11900:2200));s.runCommand("time pause");
            s.runCommand("fill -18 109 -25 18 109 24 minecraft:"+(HAT?"polished_blackstone":CAPE?"smooth_quartz":"calcite"));
            s.runCommand("fill -18 110 -24 18 125 24 minecraft:air");
            s.runCommand("fill -18 110 -24 18 110 24 minecraft:"+(HAT?"polished_blackstone_bricks":CAPE?"water":"water"));
            s.runCommand("fill -2 110 -24 2 110 24 minecraft:"+(HAT?"smooth_basalt":CAPE?"polished_diorite":"spruce_planks"));
            if(HAT){
                for(int z=-19;z<=22;z+=5){
                    for(int x:new int[]{-8,8}){
                        s.runCommand("fill "+x+" 111 "+z+" "+x+" 115 "+z+" minecraft:purple_stained_glass");
                        s.runCommand("setblock "+x+" 111 "+z+" minecraft:sea_lantern");
                        s.runCommand("fill "+(x<0?x+1:x-1)+" 110 "+z+" "+(x<0?x+1:x-1)+" 110 "+(z+2)+" minecraft:magenta_glazed_terracotta");
                    }
                }
            } else if(CAPE){
                for(int z=-21;z<=20;z+=7){
                    for(int x:new int[]{-6,6}){
                        s.runCommand("fill "+x+" 111 "+z+" "+x+" 114 "+z+" minecraft:quartz_pillar");
                        s.runCommand("setblock "+x+" 115 "+z+" minecraft:pearlescent_froglight");
                        for(int dx:new int[]{-1,1}){s.runCommand("setblock "+(x+dx)+" 110 "+z+" minecraft:moss_block");s.runCommand("setblock "+(x+dx)+" 111 "+z+" minecraft:pink_petals");}
                    }
                }
            } else {
                s.runCommand("fill -4 110 -22 4 110 -13 minecraft:polished_diorite");
                s.runCommand("fill -2 111 -20 2 117 -16 minecraft:white_concrete");
                s.runCommand("fill -2 113 -20 2 114 -16 minecraft:red_concrete");
                s.runCommand("fill -1 118 -19 1 119 -17 minecraft:ochre_froglight");
                s.runCommand("fill -2 120 -20 2 120 -16 minecraft:cut_copper");
                for(int z=-12;z<=20;z+=4){
                    for(int x:new int[]{-3,3}){
                        s.runCommand("setblock "+x+" 111 "+z+" minecraft:stripped_spruce_log");
                        s.runCommand("setblock "+x+" 112 "+z+" minecraft:lantern");
                    }
                }
            }
            for(int z=-23;z<23;z+=5)s.runCommand("setblock 0 114 "+z+" minecraft:light[level=14]");
            s.runCommand("attribute @p minecraft:movement_speed base set 0.010");
            s.runCommand("tp @a 0.5 111 17.5 180 "+(HAT?8:CAPE?17:0));
            ctx.waitFor(mc->mc.player!=null&&Math.abs(mc.player.getY()-111)<0.05&&Math.abs(mc.player.getZ()-17.5)<.15,300);
            world.getClientLevel().waitForChunksRender();
            ctx.runOnClient(mc->{
                ModConfig.hudEnabled=ROUTE;ModConfig.battery=false;mc.options.hideGui=!ROUTE;
                for(Module m:ModuleManager.all()) if(m.isEnabled())m.setEnabled(false);
                if(HAT){
                    set("China Hat","Style","5");set("China Hat","Opacity","95");set("China Hat","Size","0.9");
                    set("China Hat","Height","0.36");set("China Hat","Speed","0.2");enable("China Hat");
                } else if(CAPE){
                    set("Chroma Cape","Style","0");set("Chroma Cape","Detail","2");set("Chroma Cape","Flutter","145");
                    set("Chroma Cape","Chroma Speed","0.4");enable("Chroma Cape");
                } else {
                    enable("Waypoints");var wp=WaypointManager.add("Маяк",0.5,117,-18.5,mc.level.dimension().identifier().toString(),252,188,85);WaypointManager.toggleTracked(wp);
                }
                mc.options.setCameraType(ROUTE?CameraType.FIRST_PERSON:CameraType.THIRD_PERSON_BACK);
                if(ROUTE)set("Free Look","View","1");
                set("Free Look","Distance",CAPE?"5.2":"3.4");enable("Free Look");FreeLookModule.INSTANCE.onActivationKey(true);
                require(FreeLookModule.INSTANCE.isActive(),"free look inactive");
                FreeLookModule.resetOffsets();FreeLookModule.INSTANCE.addMouse(ANGLE/.15,0);
            });
            ctx.waitTicks(240);
            double z0=ctx.computeOnClient(mc->mc.player.getZ());
            ctx.getInput().holdKey(GLFW.GLFW_KEY_W);
            try{ctx.runOnClient(mc->SmoothCapture.start());ctx.waitFor(mc->SmoothCapture.finished(),2400);SmoothCapture.assertComplete();}
            finally{ctx.getInput().releaseKey(GLFW.GLFW_KEY_W);ctx.runOnClient(mc->SmoothCapture.stop());}
            double z1=ctx.computeOnClient(mc->mc.player.getZ());
            require(z1<z0-.4&&z1>-20,"movement outside stage "+z0+" -> "+z1);
            require(contrasted,"timeline incomplete");
            require(ctx.computeOnClient(mc->module(HAT?"China Hat":CAPE?"Chroma Cape":"Waypoints").isEnabled()),"feature not active at wrap");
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