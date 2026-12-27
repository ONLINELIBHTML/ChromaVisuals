package net.developer.chromavisuals.module.visuals;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicBoolean;
import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.ModuleManager;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;

public final class AtmosphereFunctional implements FabricClientGameTest {
    private static final Path OUT=Path.of(System.getenv("CV_ATMOS_DIR"));
    private static final boolean OLD="baseline".equals(System.getenv("CV_ATMOS_MODE"));
    private static void require(boolean ok,String reason){if(!ok)throw new AssertionError(reason);}
    private static Module module(String name){return ModuleManager.all().stream().filter(m->m.name().equals(name)).findFirst().orElseThrow();}
    private static void set(String module,String key,String value){module(module).settings().stream().filter(s->s.name().equals(key)).findFirst().orElseThrow().deserialize(value);}
    private static void sky(String key,String value){set("Custom Sky",key,value);}
    private static void fog(String key,String value){set("Fog",key,value);}
    private static void enable(String name,boolean enabled){module(name).setEnabled(enabled);}
    private static void shot(ClientGameTestContext ctx,String name) {
        ctx.waitTicks(12);
        var done=new AtomicBoolean();
        ctx.runOnClient(mc->Screenshot.takeScreenshot(mc.getMainRenderTarget(),img->{
            try(img){Files.createDirectories(OUT);img.writeToFile(OUT.resolve(name+".png"));done.set(true);}
            catch(Exception e){throw new AssertionError(e);}
        }));
        ctx.waitFor(mc->done.get(),150);
        System.out.println("CV_ATMOS_CAPTURE "+name);
    }

    // Deterministic replay of the very same geometry producer under the game's actual renderer API.
    // Unlike normal screenshot readbacks, these rows do not move with the 64-second system clock.
    private static long[] vertices(int low,int high,float strength,int tier){
        long[] out={0,0,0x1f2e3d4cL};
        VertexConsumer vc=(VertexConsumer)Proxy.newProxyInstance(AtmosphereFunctional.class.getClassLoader(),new Class<?>[]{VertexConsumer.class},(proxy,m,args)->{
            if(m.getName().equals("setColor") && args.length==1 && args[0] instanceof Integer c){
                out[0]++;out[1]+=c>>>24;
                out[2]=out[2]*31+Integer.toUnsignedLong(c);
            }else if(m.getName().equals("addVertex") && args.length==4){
                for(int a=1;a<=3;a++)out[2]=out[2]*31+Float.floatToRawIntBits((Float)args[a]);
            }
            return proxy;
        });
        new AuroraCurtains().render(vc,new PoseStack().last(),64f,strength,0.75f,low,high,tier);
        return out;
    }
    private static void geometry(){
        for(int t=0;t<3;t++){
            int lo=0x22bb91,hi=0xec51d4;float strength=.55f;
            long[] opaque=vertices(0xff000000|lo,0xff000000|hi,strength,t);
            long[] zero=vertices(lo,hi,strength,t);
            long[] half=vertices(0x80000000|lo,0x80000000|hi,strength,t);
            long[] quarter=vertices(0x80000000|lo,0x80000000|hi,strength*.5f,t);
            long[] lower=vertices(lo,0xff000000|hi,strength,t);
            long[] lower2=vertices(0x004466aa,0xff000000|hi,strength,t);
            long[] upper=vertices(0xff000000|lo,hi,strength,t);
            long[] upper2=vertices(0xff000000|lo,0x004466aa,strength,t);
            require(opaque[0]==new int[]{192,576,1296}[t] && opaque[1]>200,"bad tier vertex payload");
            if(OLD)require(zero[1]==opaque[1] && half[1]==opaque[1],"original regression not reproduced");
            else{
                require(zero[1]==0 && Math.abs(half[1]/(double)opaque[1]-.5)<.018,"combined alpha");
                require(Math.abs(quarter[1]/(double)opaque[1]-.25)<.018,"intensity stacks");
                require(lower[1]>0 && lower[1]<opaque[1] && upper[1]>0 && upper[1]<opaque[1],"independent stops");
                require(lower[2]==lower2[2] && upper[2]==upper2[2],"invisible stop RGB bleed");
            }
            System.out.printf("CV_ATMOS_GEOM tier=%d vertices=%d opaque=%d fullHash=%s zero=%d half=%d halfStrengthHalfAlpha=%d%n",t,opaque[0],opaque[1],Long.toUnsignedString(opaque[2],16),zero[1],half[1],quarter[1]);
        }
    }
    @Override public void runTest(ClientGameTestContext ctx){
        ctx.waitForScreen(TitleScreen.class);ctx.getInput().resizeWindow(960,540);
        try(TestSingleplayerContext w=ctx.worldBuilder().create()){
            var s=w.getServer();w.getClientLevel().waitForChunksRender();
            ctx.waitFor(mc->mc.level!=null && mc.player!=null && mc.screen==null,300);
            s.runCommand("gamemode creative @a");s.runCommand("weather clear");s.runCommand("time set 6000");s.runCommand("time pause");
            // Face north over a deterministic elevated colonnade. It gives both depth cues under fog
            // and stable, opaque silhouettes against the sky; images are native game readbacks.
            s.runCommand("fill -18 224 -38 18 224 12 minecraft:smooth_stone");
            s.runCommand("fill -16 224 -37 16 224 10 minecraft:deepslate_tiles");
            for(int z=-34;z<=4;z+=7) for(int x:new int[]{-6,6}){
                s.runCommand("fill "+(x-1)+" 225 "+z+" "+(x+1)+" 231 "+(z+1)+" minecraft:quartz_pillar");
                s.runCommand("fill "+(x-1)+" 232 "+z+" "+(x+1)+" 232 "+(z+1)+" minecraft:sea_lantern");
            }
            s.runCommand("tp @a 0.5 225 10.5 180 -13");
            ctx.waitFor(mc->mc.player!=null&&Math.abs(mc.player.getY()-225)<.05&&Math.abs(mc.player.getZ()-10.5)<.1,300);
            ctx.runOnClient(mc->{
                geometry();
                ModConfig.hudEnabled=false; mc.options.hideGui=true;
                for(Module m:ModuleManager.all()) if(m.isEnabled())m.setEnabled(false);
                set("Clouds & Haze","Cloud Style","3");set("Clouds & Haze","Distant Haze","false");enable("Clouds & Haze",true);
                sky("Extra Stars","false");sky("Aurora","false");sky("Night Horizon Glow","false");sky("Custom Sunset","false");
            });
            w.getClientLevel().waitForChunksRender();ctx.waitTicks(60);shot(ctx,"day-native");
            for(int a:new int[]{0,128,255}){
                ctx.runOnClient(mc->{sky("Custom Sky Color","true");sky("Sky Color","255,80,144,"+a+",c");enable("Custom Sky",true);});shot(ctx,"day-"+a);
            }
            ctx.runOnClient(mc->{enable("Custom Sky",false);fog("Remove Fog","false");fog("Custom Distances","true");fog("Fog Start","1");fog("Fog End","28");fog("Custom Fog Color","false");enable("Fog",true);});
            shot(ctx,"fog-native");
            for(int a:new int[]{0,128,255}){
                ctx.runOnClient(mc->{fog("Custom Fog Color","true");fog("Fog Color","245,104,76,"+a+",c");});shot(ctx,"fog-"+a);
            }
            s.runCommand("time resume");s.runCommand("time set 18000");s.runCommand("time pause");
            ctx.runOnClient(mc->{enable("Fog",false);sky("Custom Sky Color","false");enable("Custom Sky",true);});
            ctx.waitFor(mc->Math.abs(Math.floorMod(mc.level.getDefaultClockTime(),24000L)-18000)<100,300);
            ctx.waitTicks(45);shot(ctx,"night-native");
            for(int a:new int[]{0,128,255}){
                ctx.runOnClient(mc->{sky("Night Horizon Glow","true");sky("Horizon Color","40,180,255,"+a+",c");});shot(ctx,"horizon-"+a);
            }
            for(int a:new int[]{0,128,255}){
                ctx.runOnClient(mc->{sky("Night Horizon Glow","false");sky("Aurora","true");sky("Aurora Strength","70");sky("Aurora Color 1","46,240,150,"+a+",c");sky("Aurora Color 2","174,91,244,"+a+",c");});shot(ctx,"aurora-"+a);
            }
            ctx.runOnClient(mc->{sky("Night Horizon Glow","true");sky("Horizon Color","90,70,200,255,c");sky("Aurora Strength","55");sky("Aurora Color 1","60,255,160,255,c");sky("Aurora Color 2","150,90,255,255,c");sky("Custom Sky Color","true");sky("Sky Color","96,140,255,255,c");sky("Extra Stars","true");});shot(ctx,"default-night");
        }
        System.out.println("CV_ATMOSPHERE_GAME_PASS "+System.getenv("CV_ATMOS_MODE"));
    }
}
