package net.developer.chromavisuals.client.gui;
import java.util.*;
import java.util.function.IntConsumer;
import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.ModuleManager;
import net.developer.chromavisuals.module.overview.FreeLookModule;
import net.developer.chromavisuals.module.hud.PotionRingsModule;
import net.developer.chromavisuals.qa.SmoothCapture;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.*;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.CameraType;
import net.minecraft.client.gui.screens.TitleScreen;

public final class NightDemo implements FabricClientGameTest {
    ClientGameTestContext ctx;
    static void req(boolean b,String why){if(!b)throw new AssertionError(why);}
    static Module module(String n){return ModuleManager.all().stream().filter(m->m.name().equals(n)).findFirst().orElseThrow();}
    static void set(String n,String k,String v){module(n).settings().stream().filter(s->s.name().equals(k)).findFirst().orElseThrow(()->new AssertionError(k)).deserialize(v);}
    static void enable(String n){module(n).setEnabled(true);}
    static Object field(Object o,String n){try{var f=o.getClass().getDeclaredField(n);f.setAccessible(true);return f.get(o);}catch(Exception e){throw new AssertionError(n,e);}}
    void capture(String scene,int frames,double from,double to,IntConsumer event){
        ctx.runOnClient(mc->SmoothCapture.start(scene,frames,from,to,event));
        ctx.waitFor(mc->SmoothCapture.finished(),3000);SmoothCapture.complete();
        System.out.println("CV_DEMO_COMPLETE "+scene+" "+frames);
    }
    @Override public void runTest(ClientGameTestContext c){
        ctx=c;ctx.waitForScreen(TitleScreen.class);
        req(FabricLoader.getInstance().getModContainer("chromavisuals").orElseThrow().getMetadata().getVersion().getFriendlyString().equals("1.0.0-beta.17-friends.4"),"wrong base");
        ctx.getInput().resizeWindow(864,1536);ctx.waitTicks(4);
        try(TestSingleplayerContext world=ctx.worldBuilder().create()){
            world.getClientLevel().waitForChunksRender();
            ctx.waitFor(mc->mc.level!=null&&mc.player!=null&&mc.screen==null,300);
            var s=world.getServer();
            s.runCommand("gamemode creative @a");s.runCommand("weather clear");s.runCommand("time set 12400");s.runCommand("time pause");
            s.runCommand("fill -19 109 -24 19 109 24 minecraft:stone");
            s.runCommand("fill -19 110 -24 19 123 24 minecraft:air");
            s.runCommand("fill -15 110 -18 15 110 18 minecraft:polished_blackstone_bricks");
            s.runCommand("fill -5 110 -16 5 110 17 minecraft:polished_deepslate");
            // Set-dressed treasure chamber. Distinct tiered pedestals and lamps, with clear sightlines.
            s.runCommand("fill -14 111 -16 14 122 -16 minecraft:chiseled_deepslate");
            for(int x=-10;x<=10;x+=5)for(int z:new int[]{-15,-7,3,14}){
                if(x==0&&z> -15)continue;
                s.runCommand("fill "+x+" 111 "+z+" "+x+" 118 "+z+" minecraft:cut_copper");
                s.runCommand("setblock "+x+" 116 "+(z+1)+" minecraft:ochre_froglight");
                s.runCommand("setblock "+x+" 119 "+z+" minecraft:gold_block");
            }
            for(int x:new int[]{-10,10})s.runCommand("fill "+x+" 118 -15 "+x+" 118 14 minecraft:chiseled_polished_blackstone");
            s.runCommand("fill -6 110 -11 -6 110 13 minecraft:gold_block");s.runCommand("fill 6 110 -11 6 110 13 minecraft:gold_block");
            for(int z=-10;z<14;z+=5)s.runCommand("setblock 0 117 "+z+" minecraft:light[level=13]");
            // Real separately located item entities, not screen annotations. Visible labels only.
            s.runCommand("fill -2 111 1 -2 111 2 minecraft:polished_blackstone");
            s.runCommand("fill 2 111 -1 2 112 -1 minecraft:polished_blackstone");
            s.runCommand("fill 0 111 -4 0 112 -4 minecraft:chiseled_polished_blackstone");
            s.runCommand("summon minecraft:item -1.5 112.13 1.5 {Item:{id:\"minecraft:diamond\",count:12},PickupDelay:32767s}");
            s.runCommand("summon minecraft:item 2.5 113.13 -0.5 {Item:{id:\"minecraft:enchanted_golden_apple\",count:2},PickupDelay:32767s}");
            s.runCommand("summon minecraft:item 0.5 113.13 -3.5 {Item:{id:\"minecraft:amethyst_shard\",count:16},PickupDelay:32767s}");
            s.runCommand("tp @a 0.5 111 8.7 180 2");
            ctx.waitFor(mc->mc.player!=null&&Math.abs(mc.player.getY()-111)<.1&&Math.abs(mc.player.getZ()-8.7)<.2,400);
            world.getClientLevel().waitForChunksRender();
            ctx.runOnClient(mc->{
                ModConfig.descriptionsRussian=true;ModConfig.hudEnabled=true;ModConfig.hudInMenu=false;ModConfig.battery=false;mc.options.hideGui=false;
                for(Module m:ModuleManager.all())if(m.isEnabled())m.setEnabled(false);
                mc.options.setCameraType(CameraType.FIRST_PERSON);set("Free Look","View","1");enable("Free Look");FreeLookModule.INSTANCE.onActivationKey(true);FreeLookModule.resetOffsets();
                set("Item Labels","Range","20");set("Item Labels","Despawn Timer","false");enable("Item Labels");
            });
            ctx.waitFor(mc->((java.util.List<?>)field(module("Item Labels"),"visible")).size()>=3,300);
            capture("item-labels",240,-6,7,i->{if(i==67)module("Item Labels").setEnabled(false);if(i==113)enable("Item Labels");});
            req(ctx.computeOnClient(mc->module("Item Labels").isEnabled()),"labels disabled");
            ctx.runOnClient(mc->module("Item Labels").setEnabled(false));
            // Different, uncluttered scene for a genuine potion timer display.
            s.runCommand("tp @a 0.5 111 14.5 180 -3");
            s.runCommand("time set 1000");
            s.runCommand("effect give @a minecraft:strength 130 1 true");
            s.runCommand("effect give @a minecraft:haste 180 0 true");
            s.runCommand("effect give @a minecraft:resistance 110 0 true");
            ctx.waitFor(mc->mc.player.getActiveEffects().size()>=3,200);
            ctx.runOnClient(mc->{
                set("Potion Rings","Scale","1.65");set("Potion Rings","Layout","0");set("Potion Rings","Hide Vanilla Icons","true");set("Potion Rings","Blink When Ending","false");
                enable("Potion Rings");PotionRingsModule.INSTANCE.setHudPosition(12,175);
            });
            capture("potion-rings",240,-11,12,i->{if(i==120)set("Potion Rings","Layout","1");});
            req(ctx.computeOnClient(mc->mc.player.getActiveEffects().size()>=2),"potions expired before proof");
        }
        ctx.waitFor(mc->mc.level==null&&mc.player==null,200);
        System.out.println("CV_ALL_NIGHT_DEMOS_COMPLETE");
    }
}
