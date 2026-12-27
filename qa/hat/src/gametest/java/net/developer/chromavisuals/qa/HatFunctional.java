package net.developer.chromavisuals.qa;

import java.nio.file.*;
import java.lang.reflect.*;
import java.util.concurrent.atomic.AtomicBoolean;
import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.ModuleManager;
import net.developer.chromavisuals.module.visuals.ChinaHatModule;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.*;
import net.minecraft.client.CameraType;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;

public final class HatFunctional implements FabricClientGameTest {
    public static int stagedTicks=-1;
    private ClientGameTestContext ctx;
    private Module hat;
    private static final Path OUT=Path.of("hat-proof").toAbsolutePath();
    private static final boolean OLD=false;
    private static void req(boolean b,String why){if(!b)throw new AssertionError(why);}
    private static void set(Module m,String key,String value){m.settings().stream().filter(s->s.name().equals(key)).findFirst().orElseThrow().deserialize(value);}
    private void capture(String name){
        var done=new AtomicBoolean();
        ctx.waitTicks(5);
        ctx.runOnClient(mc->Screenshot.takeScreenshot(mc.getMainRenderTarget(),image->{
            try(image){Files.createDirectories(OUT);image.writeToFile(OUT.resolve(name+".png"));done.set(true);}
            catch(Exception e){throw new AssertionError(e);}
        }));
        ctx.waitFor(mc->done.get(),120);
    }
    private static int gap(int a,int b) {
        int max=0;for(int i=0;i<4;i++)max=Math.max(max,Math.abs((a>>>(i*8)&255)-(b>>>(i*8)&255)));return max;
    }
    private int sample(Method m,int style,int col,int row,double t) throws ReflectiveOperationException {
        if(OLD)return (int)m.invoke(hat,col/32f,row/6f,(float)t);
        if(col==32){ Class<?> helper=Class.forName("net.developer.chromavisuals.module.visuals.HatPattern");
            Method next=helper.getDeclaredMethod("next",int.class);next.setAccessible(true);col=(int)next.invoke(null,31); }
        return (int)m.invoke(hat,style,col,row,row/6f,t,153);
    }
    private void materials(){
        try{
            Method m=OLD?ChinaHatModule.class.getDeclaredMethod("colorAt",float.class,float.class,float.class):
                ChinaHatModule.class.getDeclaredMethod("colorAt",int.class,int.class,int.class,float.class,double.class,int.class);
            m.setAccessible(true);int[] seams=new int[7];int oldCuts=0;
            for(int mode=0;mode<7;mode++){
                set(hat,"Style",Integer.toString(mode));
                for(int frame=0;frame<25;frame++)for(int row=1;row<=6;row++){
                    double t=frame*0.127;
                    if(gap(sample(m,mode,0,row,t),sample(m,mode,32,row,t))>1)seams[mode]++;
                }
                if(mode==4){
                    for(int col=0;col<32;col++)for(int row=1;row<=6;row++){
                        int prev=sample(m,4,col,row,0);
                        for(int f=1;f<=120;f++){
                            int cur=sample(m,4,col,row,f/60.0);
                            if(gap(prev,cur)>32)oldCuts++;
                            prev=cur;
                        }
                    }
                }
            }
            System.out.println("CV_HAT_SAMPLES "+java.util.Arrays.toString(seams)+" abruptGalaxyVertexChanges="+oldCuts);
            if(OLD)req(seams[3]>0&&seams[4]>0&&oldCuts>0,"baseline flaw was not reproduced");
            else {for(int n:seams)req(n==0,"new seam");req(oldCuts==0,"new abrupt Galaxy flash");}
        }catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
    @Override public void runTest(ClientGameTestContext ctx){
        this.ctx=ctx;ctx.waitForScreen(TitleScreen.class);
        ctx.getInput().resizeWindow(900,600);ctx.waitTicks(4);
        try(TestSingleplayerContext world=ctx.worldBuilder().create()){
            world.getClientLevel().waitForChunksRender();
            ctx.waitFor(mc->mc.level!=null&&mc.player!=null&&mc.screen==null,300);
            var srv=world.getServer();
            srv.runCommand("gamemode creative @a");srv.runCommand("weather clear");srv.runCommand("time set 6000");srv.runCommand("time pause");
            srv.runCommand("fill -11 104 -11 11 118 11 minecraft:gray_concrete hollow");
            srv.runCommand("fill -10 104 -10 10 104 10 minecraft:polished_andesite");
            srv.runCommand("fill -10 117 -10 10 117 10 minecraft:sea_lantern");
            srv.runCommand("tp @a 0.5 105 0.5 0 9");
            ctx.waitFor(mc->Math.abs(mc.player.getY()-105)<.1 && Math.abs(mc.player.getZ()-.5)<.1,300);
            world.getClientLevel().waitForChunksRender();
            ctx.runOnClient(mc->{
                ModConfig.hudEnabled=false;mc.options.hideGui=true;
                for(Module m:ModuleManager.all())if(m.isEnabled())m.setEnabled(false);
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);mc.options.fov().set(42);
                hat=ModuleManager.all().stream().filter(m->m instanceof ChinaHatModule).findFirst().orElseThrow();
                set(hat,"Spin","false");set(hat,"Glowing Edge","true");set(hat,"Size","1.0");
                set(hat,"Height","0.46");set(hat,"Opacity","80");materials();
            });
            ctx.waitTicks(16);ctx.runOnClient(mc->stagedTicks=60);capture("off");
            for(int mode=0;mode<7;mode++){
                final int id=mode;
                ctx.runOnClient(mc->{hat.setEnabled(true);set(hat,"Style",""+id);});
                capture("style-"+mode);
            }
            ctx.runOnClient(mc->{set(hat,"Style","4");set(hat,"Glowing Edge","false");set(hat,"Spin","true");});capture("galaxy-spin");
            for(int i=0;i<6;i++){int pose=i;
                ctx.runOnClient(mc->{stagedTicks=pose*13;set(hat,"Glowing Edge","true");});
                capture("stars-"+i);
            }
            ctx.runOnClient(mc->{mc.options.setCameraType(CameraType.FIRST_PERSON);set(hat,"In First Person","false");});capture("first-hidden");
            ctx.runOnClient(mc->hat.setEnabled(false));capture("first-off");
            ctx.runOnClient(mc->stagedTicks=-1);System.out.println("CV_HAT_PROOF_COMPLETE mode="+System.getenv("CV_HAT_MODE"));
        }
    }
}
