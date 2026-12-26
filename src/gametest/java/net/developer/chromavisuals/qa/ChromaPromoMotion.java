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
    public static final int COUNT=Integer.parseInt(System.getenv("CV_FRAME_COUNT"));
    @Override public void runTest(ClientGameTestContext ctx) {
        ctx.waitForScreen(TitleScreen.class);
        require(FabricLoader.getInstance().getModContainer("chromavisuals").orElseThrow().getMetadata().getVersion().getFriendlyString().equals("1.0.0-beta.16-rc.5"),"wrong RC.5");
        ctx.getInput().resizeWindow(720,1280);
        try(TestSingleplayerContext world=ctx.worldBuilder().create()){
            world.getClientLevel().waitForChunksRender();
            ctx.waitFor(mc->mc.level!=null&&mc.player!=null&&mc.screen==null,300);
            var s=world.getServer();
            s.runCommand("gamemode creative @a");
            s.runCommand("weather clear");s.runCommand("time set 17800");s.runCommand("time pause");
            // A purpose-built empty overlook, frozen lake and a winding timber jetty. No real player/world data.
            s.runCommand("fill -23 138 -45 23 138 17 minecraft:packed_ice");
            s.runCommand("fill -23 139 -45 23 151 -23 minecraft:air");
            s.runCommand("fill -23 139 -22 23 151 0 minecraft:air");
            s.runCommand("fill -23 139 1 23 151 17 minecraft:air");
            s.runCommand("fill -5 138 4 5 138 16 minecraft:snow_block");
            s.runCommand("fill -2 139 -6 2 139 15 minecraft:spruce_planks");
            s.runCommand("fill -2 139 -8 6 139 -6 minecraft:spruce_planks");
            for(int z : new int[]{-7,0,7})for(int x : new int[]{-3,3}){
                s.runCommand("fill "+x+" 138 "+z+" "+x+" 140 "+z+" minecraft:stripped_spruce_log");
                s.runCommand("setblock "+x+" 141 "+z+" minecraft:lantern");
            }
            int[][] trees={{-8,0,6},{10,-3,8},{-14,-9,8},{-8,-16,6},{13,-18,8},{-20,-25,10},{-13,-33,8},{-6,-42,6},{4,-43,8},{16,-36,10},{21,-24,9},{20,-11,7}};
            for(int[] tree:trees){
                int x=tree[0],z=tree[1],h=tree[2];
                s.runCommand("fill "+(x-2)+" 138 "+(z-2)+" "+(x+2)+" 138 "+(z+2)+" minecraft:snow_block");
                s.runCommand("fill "+x+" 139 "+z+" "+x+" "+(138+h)+" "+z+" minecraft:spruce_log");
                for(int tier=0;tier<3;tier++){
                    int y=139+h-5+tier*2,r=3-tier;
                    s.runCommand("fill "+(x-r)+" "+y+" "+(z-r+1)+" "+(x+r)+" "+y+" "+(z+r-1)+" minecraft:spruce_leaves[persistent=true]");
                    s.runCommand("fill "+(x-r+1)+" "+y+" "+(z-r)+" "+(x+r-1)+" "+y+" "+(z+r)+" minecraft:spruce_leaves[persistent=true]");
                    s.runCommand("fill "+(x-r+1)+" "+(y+1)+" "+(z-r+1)+" "+(x+r-1)+" "+(y+1)+" "+(z+r-1)+" minecraft:spruce_leaves[persistent=true]");
                    s.runCommand("setblock "+(x+r-1)+" "+(y+1)+" "+z+" minecraft:snow");
                }
                s.runCommand("setblock "+x+" "+(139+h)+" "+z+" minecraft:snow");
            }
            s.runCommand("tp @a 0.5 140 10.5 180 -12");
            ctx.waitFor(mc->mc.player!=null&&Math.abs(mc.player.getY()-140)<.05,300);
            world.getClientLevel().waitForChunksRender();
            ctx.runOnClient(mc->{
                ModConfig.hudEnabled=false;ModConfig.battery=false;mc.options.hideGui=true;
                for(Module m:ModuleManager.all())if(m.isEnabled())m.setEnabled(false);
                set("Neon Studio","Neon Detail","3");enable("Neon Studio");
                set("Custom Sky","Aurora","true");set("Custom Sky","Aurora Strength","100");
                set("Custom Sky","Extra Stars","true");set("Custom Sky","Star Count","1500");
                set("Custom Sky","Aurora Color 1","40,255,171,255");set("Custom Sky","Aurora Color 2","80,122,255,255");
                enable("Custom Sky");
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                set("Free Look","View","1");enable("Free Look");FreeLookModule.INSTANCE.onActivationKey(true);
                require(FreeLookModule.INSTANCE.isActive(),"camera pan inactive");
                FreeLookModule.resetOffsets(); FreeLookModule.INSTANCE.addMouse(-13/0.15,0);
            });
            ctx.waitTicks(85);
            ctx.runOnClient(mc->SmoothCapture.start());
            try {
                ctx.waitFor(mc->SmoothCapture.finished(),2400);
                SmoothCapture.assertComplete();
            } finally {ctx.runOnClient(mc->SmoothCapture.stop());}
            System.out.println("CV_SMOOTH_CAPTURE scene=aurora frames="+COUNT+" native=720x1280 subject=CustomSkyModule.AuroraCurtains");
            try{Files.writeString(Path.of(System.getenv("CV_CAPTURE_DIR")).resolve("complete"),"ok");}catch(Exception e){throw new AssertionError(e);}
        }
        ctx.waitFor(mc->mc.level==null&&mc.player==null,200);System.out.println("CV_SMOOTH_COMPLETE");
    }
    static void changePalette() {
        set("Custom Sky","Aurora Color 1","124,144,255,255");set("Custom Sky","Aurora Color 2","255,78,196,255");
    }
    private static Module module(String n){return ModuleManager.all().stream().filter(m->m.name().equals(n)).findFirst().orElseThrow();}
    private static void enable(String n){module(n).setEnabled(true);}
    private static void set(String n,String key,String val){module(n).settings().stream().filter(s->s.name().equals(key)).findFirst().orElseThrow().deserialize(val);}
    private static void require(boolean ok,String r){if(!ok)throw new AssertionError(r);}
}
