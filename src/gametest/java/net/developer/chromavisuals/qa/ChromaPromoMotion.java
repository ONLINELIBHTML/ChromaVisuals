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
    public static final boolean KOI="koi".equals(SCENE);
    public static final double ANGLE=KOI?97:-9;
    static void crosshair(boolean second) {
        CustomCrosshairModule m=CustomCrosshairModule.INSTANCE;
        m.size.set(second?9:8);m.thickness.set(second?2:3);m.gap.set(second?5:2);
        m.lenLeft.set(second?12:6);m.lenRight.set(second?12:6);
        m.lenUp.set(second?0:6);m.lenDown.set(second?9:6);
        m.color.setRgb(second?0xFF987A:0x66F9F1);
        m.outline.set(true);m.dynamic.set(false);
        System.out.println("CV_STYLE "+(second?"coral-open":"aqua-cross")+" rgb="+Integer.toHexString(m.color.rgbHex()));
    }
    @Override public void runTest(ClientGameTestContext ctx) {
        ctx.waitForScreen(TitleScreen.class);
        require(KOI||"crosshair".equals(SCENE),"unknown scene");
        require(FabricLoader.getInstance().getModContainer("chromavisuals").orElseThrow().getMetadata().getVersion().getFriendlyString().equals("1.0.0-beta.16-rc.5"),"wrong RC.5");
        ctx.getInput().resizeWindow(1024,1280);
        try(TestSingleplayerContext world=ctx.worldBuilder().create()) {
            world.getClientLevel().waitForChunksRender();
            ctx.waitFor(mc->mc.level!=null&&mc.player!=null&&mc.screen==null,300);
            var s=world.getServer();s.runCommand("gamemode creative @a");
            s.runCommand("weather clear");s.runCommand("time set "+(KOI?13100:12200));s.runCommand("time pause");
            s.runCommand("fill -19 109 -24 19 109 24 minecraft:"+(KOI?"dark_prismarine":"polished_tuff"));
            s.runCommand("fill -19 110 -24 19 123 24 minecraft:air");
            if(KOI) {
                s.runCommand("fill -16 110 -23 16 110 23 minecraft:water");
                s.runCommand("fill 0 110 -23 0 110 23 minecraft:polished_blackstone");
                for(int x:new int[]{-12,12}) {
                    s.runCommand("fill "+x+" 110 -23 "+x+" 111 23 minecraft:polished_blackstone_bricks");
                    for(int z=-20;z<=20;z+=5) {
                        s.runCommand("setblock "+x+" 112 "+z+" minecraft:amethyst_block");
                        s.runCommand("setblock "+x+" 113 "+z+" minecraft:large_amethyst_bud[facing=up]");
                        s.runCommand("setblock "+(x<0?-10:10)+" 109 "+z+" minecraft:sea_lantern");
                        s.runCommand("setblock "+(x<0?-7:7)+" 111 "+z+" minecraft:lily_pad");
                        s.runCommand("setblock "+(x<0?-6:6)+" 109 "+(z+2)+" minecraft:sea_lantern");
                    }
                }
                for(int z=-20;z<21;z+=4)s.runCommand("setblock 0 114 "+z+" minecraft:light[level=13]");
            } else {
                s.runCommand("fill -15 110 -23 15 110 23 minecraft:gray_terracotta");
                s.runCommand("fill -2 110 -18 2 110 20 minecraft:polished_andesite");
                // Two-colour arcade. Receding archways give a visible camera-motion reference.
                for(int z=-18;z<=8;z+=8){
                    for(int x:new int[]{-5,5}) {
                        s.runCommand("fill "+x+" 111 "+z+" "+x+" 117 "+z+" minecraft:"+(x<0?"oxidized_copper":"waxed_chiseled_copper"));
                        s.runCommand("fill "+x+" 112 "+(z+1)+" "+x+" 114 "+(z+1)+" minecraft:ochre_froglight");
                    }
                    s.runCommand("fill -5 117 "+z+" 5 117 "+z+" minecraft:cut_copper");
                }
                s.runCommand("fill -13 111 -20 13 120 -20 minecraft:cyan_terracotta");
                for(int i=-10;i<=10;i+=5){
                    s.runCommand("fill "+i+" 112 -19 "+(i+2)+" 115 -19 minecraft:oxidized_cut_copper");
                    s.runCommand("setblock "+(i+1)+" 113 -18 minecraft:pearlescent_froglight");
                }
                for(int z=-19;z<21;z+=5)s.runCommand("setblock 0 114 "+z+" minecraft:light[level=13]");
            }
            s.runCommand("attribute @p minecraft:movement_speed base set 0.010");
            s.runCommand("tp @a 0.5 111 17.5 180 "+(KOI?19:0));
            ctx.waitFor(mc->mc.player!=null&&Math.abs(mc.player.getY()-111)<0.05&&Math.abs(mc.player.getZ()-17.5)<.15,300);
            world.getClientLevel().waitForChunksRender();
            ctx.runOnClient(mc->{
                ModConfig.hudEnabled=!KOI;ModConfig.battery=false;mc.options.hideGui=false;
                for(Module m:ModuleManager.all()) if(m.isEnabled())m.setEnabled(false);
                if(KOI){
                    set("Neon Studio","Neon Detail","3");set("Neon Studio","Neon Palette","3");set("Neon Studio","World Glow","85");enable("Neon Studio");
                    set("Motion Art","Companion","3");set("Motion Art","Footprints","false");set("Motion Art","Season","0");enable("Motion Art");
                } else {crosshair(false);enable("Custom Crosshair");}
                mc.options.setCameraType(KOI?CameraType.THIRD_PERSON_BACK:CameraType.FIRST_PERSON);
                if(!KOI)set("Free Look","View","1");
                set("Free Look","Distance","4.6");enable("Free Look");FreeLookModule.INSTANCE.onActivationKey(true);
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
            require(KOI||CustomCrosshairModule.INSTANCE.color.rgbHex()==0xFF987A,"second crosshair missing");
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