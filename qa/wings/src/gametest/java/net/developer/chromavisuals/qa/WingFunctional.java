package net.developer.chromavisuals.qa;

import java.nio.file.*;
import java.lang.reflect.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import com.mojang.blaze3d.vertex.*;
import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.ModuleManager;
import net.developer.chromavisuals.client.render.WorldDraw;
import net.developer.chromavisuals.module.effects.AuraModule;
import net.developer.chromavisuals.module.visuals.NeonStudioModule;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.*;
import net.minecraft.client.*;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.Vec3;

public final class WingFunctional implements FabricClientGameTest {
    public static boolean stage;public static float look,body;
    private static final boolean OLD="baseline".equals(System.getenv("CV_WING_MODE"));
    private ClientGameTestContext ctx;private Module aura,neon;
    private static void set(Module m,String k,String v){m.settings().stream().filter(x->x.name().equals(k)).findFirst().orElseThrow().deserialize(v);}
    private static void req(boolean b,String why){if(!b)throw new AssertionError(why);}
    private static Field field(Class<?> c,String k)throws ReflectiveOperationException {var f=c.getDeclaredField(k);f.setAccessible(true);return f;}
    /** Observe the vertices from the production layer, before OpenGL projection; no duplicate implementation. */
    private List<Vec3> vertices(Minecraft mc,float prevBody,float bodyYaw,float eyeYaw,float partial) throws ReflectiveOperationException {
        var p=mc.player;
        float oldLook=p.getYRot(),old0=p.yBodyRotO,old1=p.yBodyRot;
        var out=new ArrayList<Vec3>();
        var vc=(VertexConsumer) Proxy.newProxyInstance(VertexConsumer.class.getClassLoader(),new Class[]{VertexConsumer.class},
          (obj,m,a)->{if(m.getName().equals("addVertex")&&a!=null){
              int end=a.length;if(end==3||end==4)out.add(new Vec3(((Number)a[end-3]).doubleValue(),((Number)a[end-2]).doubleValue(),((Number)a[end-1]).doubleValue()));
          }return obj;});
        var frame=new WorldDraw.Frame();frame.cam=p.getPosition(partial);frame.pose=new PoseStack().last();frame.partial=partial;
        field(WorldDraw.Frame.class,"active").set(frame,vc);field(WorldDraw.Frame.class,"glow").set(frame,vc);
        Method render=AuraModule.class.getDeclaredMethod("render",WorldDraw.Frame.class);render.setAccessible(true);
        try {p.setYRot(eyeYaw);p.yBodyRotO=prevBody;p.yBodyRot=bodyYaw;render.invoke(aura,frame);}
        finally{p.setYRot(oldLook);p.yBodyRotO=old0;p.yBodyRot=old1;}
        req(out.size()>=32,"no real wing vertices, got "+out.size());return out;
    }
    private static double max(List<Vec3> a,List<Vec3> b){
        req(a.size()==b.size(),"geometry count changed");double d=0;
        for(int i=0;i<a.size();i++)d=Math.max(d,a.get(i).distanceTo(b.get(i)));return d;
    }
    private void geometry(Minecraft mc){
        var p=mc.player;Pose saved=p.getPose();
        try{
            for(int tier=0;tier<3;tier++){
                set(neon,"Neon Detail",""+(tier+1));req(NeonStudioModule.detailLevel()==tier,"tier clamp");
                for(Pose pose:new Pose[]{Pose.STANDING,Pose.CROUCHING,Pose.FALL_FLYING}){
                    p.setPose(pose);float h=p.getBbHeight();
                    req(pose==Pose.STANDING?h>1.7f:pose==Pose.CROUCHING?h>1.0f&&h<1.7f:h>0.3f&&h<1.0f,"pose dimensions: "+pose+"/"+h);
                    for(int finish:new int[]{1,2}){
                        set(aura,"Aura Finish",""+finish);
                        var straight=vertices(mc,0,0,0,.5f);var head=vertices(mc,0,0,72,.5f);
                        double turn=max(straight,head);
                        req(OLD&&finish==2?turn>.3:turn<1e-5,"head-only rotation moved wrong vertices: "+turn);
                        var both=vertices(mc,72,72,72,.5f);
                        req(max(straight,both)>.3,"body did not turn");
                        var seam=vertices(mc,179,-179,100,.5f);var mid=vertices(mc,180,180,100,.5f);
                        req(max(seam,mid)<.0001,"long-way torso interpolation");
                        if(!OLD||finish==1){
                            var first=vertices(mc,0,90,45,0);var middle=vertices(mc,0,90,45,.5f);
                            var last=vertices(mc,0,90,45,1);
                            req(max(first,middle)>.15&&max(middle,last)>.15,"no continuous between-tick movement");
                        }
                        System.out.printf(Locale.ROOT,"CV_WING_POSE tier=%d pose=%s h=%.3f finish=%d vertices=%d headDelta=%.8f%n",tier,pose,h,finish,straight.size(),turn);
                    }
                }
            }
        }catch(ReflectiveOperationException e){throw new AssertionError(e);}
        finally{p.setPose(saved);}
    }
    private void capture(String name){
        var done=new AtomicBoolean();ctx.waitTicks(5);
        ctx.runOnClient(mc->Screenshot.takeScreenshot(mc.getMainRenderTarget(),image->{
            try(image){var p=Path.of("wing-proof");Files.createDirectories(p);image.writeToFile(p.resolve(name+".png"));done.set(true);}
            catch(Exception e){throw new AssertionError(e);}
        }));ctx.waitFor(mc->done.get(),120);
    }
    @Override public void runTest(ClientGameTestContext context){
        ctx=context;ctx.waitForScreen(TitleScreen.class);ctx.getInput().resizeWindow(900,600);ctx.waitTicks(4);
        try(TestSingleplayerContext world=ctx.worldBuilder().create()){
            world.getClientLevel().waitForChunksRender();ctx.waitFor(mc->mc.player!=null&&mc.level!=null&&mc.screen==null,300);
            var s=world.getServer();s.runCommand("gamemode creative @a");s.runCommand("time set 6000");s.runCommand("time pause");s.runCommand("weather clear");
            s.runCommand("fill -11 104 -11 11 118 11 minecraft:gray_concrete hollow");s.runCommand("fill -10 104 -10 10 104 10 minecraft:polished_andesite");
            s.runCommand("fill -10 117 -10 10 117 10 minecraft:sea_lantern");s.runCommand("tp @a 0.5 105 0.5 0 4");
            ctx.waitFor(mc->Math.abs(mc.player.getY()-105)<.1,300);world.getClientLevel().waitForChunksRender();
            ctx.runOnClient(mc->{
                ModConfig.hudEnabled=false;ModConfig.battery=false;mc.options.hideGui=false;mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);mc.options.fov().set(48);
                for(Module m:ModuleManager.all())if(m.isEnabled())m.setEnabled(false);
                aura=ModuleManager.all().stream().filter(m->m instanceof AuraModule).findFirst().orElseThrow();neon=NeonStudioModule.get();neon.setEnabled(true);
                set(neon,"World Glow","0");set(aura,"Shape","4");set(aura,"Radius","1.1");aura.setEnabled(true);
                geometry(mc);set(neon,"Neon Detail","2");set(aura,"Aura Finish","2");aura.setEnabled(false);
                stage=true;look=body=0;
            });
            capture("off");ctx.runOnClient(mc->aura.setEnabled(true));capture("jewels-straight");
            ctx.runOnClient(mc->look=72);capture("jewels-head-only");
            ctx.runOnClient(mc->body=72);capture("jewels-body-turned");
            ctx.runOnClient(mc->{body=look=0;set(aura,"Aura Finish","1");});capture("silk-straight");
            ctx.runOnClient(mc->look=72);capture("silk-head-only");
            ctx.runOnClient(mc->stage=false);
            System.out.println("CV_WING_PROOF_COMPLETE mode="+(OLD?"baseline":"candidate"));
        }
    }
}
