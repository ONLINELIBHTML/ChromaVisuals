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
    static final boolean MAP="map".equals(SCENE), FOG="fog".equals(SCENE), BLADE="blade".equals(SCENE);
    static final double ANGLE=MAP?-12:FOG?-8:-8;
    static boolean contrasted;
    static void contrast(){
        if(FOG)set("Fog","Fog Color","246,164,139,255,c");
        if(MAP)set("Minimap","Zoom","1.25");
        contrasted=true;
    }
    @Override public void runTest(ClientGameTestContext ctx) {
        ctx.waitForScreen(TitleScreen.class);
        require(MAP||FOG||BLADE,"unknown scene");
        require(FabricLoader.getInstance().getModContainer("chromavisuals").orElseThrow().getMetadata().getVersion().getFriendlyString().equals("1.0.0-beta.16-rc.5"),"wrong RC.5");
        ctx.getInput().resizeWindow(1024,1280);
        try(TestSingleplayerContext world=ctx.worldBuilder().create()) {
            world.getClientLevel().waitForChunksRender();
            ctx.waitFor(mc->mc.level!=null&&mc.player!=null&&mc.screen==null,300);
            var s=world.getServer();s.runCommand("gamemode creative @a");
            s.runCommand("weather clear");s.runCommand("time set "+(MAP?2300:FOG?12200:11100));s.runCommand("time pause");
            s.runCommand("fill -21 109 -24 21 109 24 minecraft:smooth_stone");
            s.runCommand("fill -21 110 -22 21 123 22 minecraft:air");
            s.runCommand("fill -21 110 -23 21 110 23 minecraft:"+(MAP?"mud_bricks":FOG?"polished_andesite":"smooth_sandstone"));
            if(MAP){
                String[] wools={"red","orange","yellow","lime","cyan","blue","purple","magenta"};
                for(int j=0;j<4;j++)for(int k=0;k<2;k++){
                    int x=k==0?-19:4;int z=-21+j*10;
                    s.runCommand("fill "+x+" 110 "+z+" "+(x+14)+" 110 "+(z+7)+" minecraft:"+wools[j*2+k]+"_wool");
                    for(int a=0;a<4;a++)s.runCommand("fill "+(x+2+a*3)+" 111 "+z+" "+(x+2+a*3)+" 111 "+(z+7)+" minecraft:"+wools[j*2+k]+"_carpet");
                }
                s.runCommand("fill -1 110 -23 1 110 23 minecraft:white_terracotta");
            } else if(FOG){
                for(int z=-21;z<=20;z+=6)for(int x:new int[]{-5,5}){
                    int h=116+((z+21)%5);
                    s.runCommand("fill "+(x-1)+" 111 "+z+" "+(x+1)+" "+h+" "+(z+1)+" minecraft:polished_basalt");
                    s.runCommand("fill "+(x-1)+" "+h+" "+z+" "+(x+1)+" "+h+" "+(z+1)+" minecraft:sea_lantern");
                }
                s.runCommand("fill -1 110 -23 1 110 23 minecraft:deepslate_tiles");
            } else {
                for(int z=-18;z<=20;z+=6)for(int x:new int[]{-5,5}){
                    s.runCommand("fill "+x+" 110 "+z+" "+x+" 115 "+z+" minecraft:smooth_red_sandstone");
                    s.runCommand("fill "+x+" 115 "+z+" "+(x<0?x+1:x-1)+" 115 "+z+" minecraft:cut_copper");
                    s.runCommand("setblock "+x+" 114 "+(z+1)+" minecraft:ochre_froglight");
                }
                s.runCommand("item replace entity @p hotbar.0 with minecraft:diamond_sword");
                s.runCommand("item replace entity @p hotbar.1 with minecraft:netherite_sword");
            }
            for(int z=-21;z<22;z+=5)s.runCommand("setblock 0 117 "+z+" minecraft:light[level=14]");
            s.runCommand("attribute @p minecraft:movement_speed base set "+(BLADE?"0.0025":"0.010")+"");
            double origin=BLADE?8.5:17.5; s.runCommand("tp @a 0.5 111 "+origin+" 180 "+(BLADE?2:MAP?7:-1));
            ctx.waitFor(mc->mc.player!=null&&Math.abs(mc.player.getY()-111)<0.05&&Math.abs(mc.player.getZ()-origin)<.15,300);
            world.getClientLevel().waitForChunksRender();
            ctx.runOnClient(mc->{
                ModConfig.hudEnabled=MAP;ModConfig.battery=false;mc.options.hideGui=FOG;
                for(Module m:ModuleManager.all()) if(m.isEnabled())m.setEnabled(false);
                if(MAP){
                    set("Minimap","Size","86");set("Minimap","X",""+(mc.getWindow().getGuiScaledWidth()/2-43));
                    set("Minimap","Y",""+(mc.getWindow().getGuiScaledHeight()/2+15));set("Minimap","Zoom","0.5");enable("Minimap");
                } else if(FOG){
                    set("Fog","Remove Fog","false");set("Fog","Custom Fog Color","true");set("Fog","Fog Color","150,184,250,255,c");
                    set("Fog","Custom Distances","true");set("Fog","Fog Start","1");set("Fog","Fog End","26");enable("Fog");
                } else {
                    set("Custom Swords","Diamond Sword","1");set("Custom Swords","Diamond Colors","3");
                    set("Custom Swords","Netherite Sword","7");set("Custom Swords","Netherite Colors","5");
                    set("Custom Swords","Resolution","1");enable("Custom Swords");
                }
                if(BLADE){
                    set("Custom Hand","Offset X","-0.42");set("Custom Hand","Offset Y","0.14");
                    set("Custom Hand","Offset Z","0.24");set("Custom Hand","Scale","0.86");set("Custom Hand","Turn Left/Right","-50");
                    set("Custom Hand","Roll","-8");set("Custom Hand","No Cooldown Dip","true");enable("Custom Hand");
                }
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                set("Free Look","View","1");enable("Free Look");FreeLookModule.INSTANCE.onActivationKey(true);
                require(FreeLookModule.INSTANCE.isActive(),"free look inactive");
                FreeLookModule.resetOffsets();FreeLookModule.INSTANCE.addMouse(ANGLE/.15,0);
            });
            if(BLADE)ctx.getInput().pressKey(GLFW.GLFW_KEY_1);
            ctx.waitTicks(240);
            if(BLADE)ctx.waitFor(mc->((net.developer.chromavisuals.module.visuals.CustomSwordsModule)module("Custom Swords")).status().equals("Active"),800);
            ctx.runOnClient(mc->mc.gui.getChat().clearMessages(false));
            double z0=ctx.computeOnClient(mc->mc.player.getZ());
            ctx.getInput().holdKey(GLFW.GLFW_KEY_W);
            if(BLADE)require(ctx.computeOnClient(mc->mc.player.getMainHandItem().is(net.minecraft.world.item.Items.DIAMOND_SWORD)),"wrong first sword");
            try{ctx.runOnClient(mc->SmoothCapture.start());
            if(BLADE){ctx.waitFor(mc->SmoothCapture.readCount()>=118,1000);ctx.getInput().pressKey(GLFW.GLFW_KEY_2);}
            ctx.waitFor(mc->SmoothCapture.finished(),2400);SmoothCapture.assertComplete();}
            finally{ctx.getInput().releaseKey(GLFW.GLFW_KEY_W);ctx.runOnClient(mc->SmoothCapture.stop());}
            double z1=ctx.computeOnClient(mc->mc.player.getZ());
            require(z1<z0-.08&&z1>-20,"movement outside stage "+z0+" -> "+z1);
            if(BLADE)require(ctx.computeOnClient(mc->mc.player.getMainHandItem().is(net.minecraft.world.item.Items.NETHERITE_SWORD)),"wrong second sword");
            require(contrasted,"timeline incomplete");
            require(ctx.computeOnClient(mc->module(MAP?"Minimap":FOG?"Fog":"Custom Swords").isEnabled()),"feature not active at wrap");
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