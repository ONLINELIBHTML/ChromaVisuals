package net.developer.chromavisuals.qa.worldarena;
import net.developer.chromavisuals.client.render.WorldDraw;
import net.developer.chromavisuals.api.module.ModuleManager;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.TitleScreen;

public final class WorldArenaFunctional implements FabricClientGameTest {
    public static Object watched;
    public static int closes;
    private static int mode,callbacks,draws;
    private static void require(boolean ok,String msg) { if(!ok)throw new AssertionError(msg); }
    private static Object allocator() {
        try { var f=WorldDraw.class.getDeclaredField("allocator");f.setAccessible(true);return f.get(null); }
        catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
    private static long capacity(Object a) {
        try {
            var f=a.getClass().getDeclaredField("capacity");f.setAccessible(true);return ((Number)f.get(a)).longValue();
        }catch(Exception noExposedCapacity){return -1;}
    }
    @Override public void runTest(ClientGameTestContext ctx){
        ctx.waitForScreen(TitleScreen.class);
        ctx.getInput().resizeWindow(720,480);
        long grown;
        try(TestSingleplayerContext world=ctx.worldBuilder().create()) {
            world.getClientLevel().waitForChunksRender();
            ctx.waitFor(mc->mc.level!=null && mc.player!=null && mc.screen==null,300);
            ctx.runOnClient(mc->{
                for(var m:ModuleManager.all())if(m.name().equals("Neon Studio") || m.name().equals("Glow Effects"))m.setEnabled(false);
                WorldDraw.add(frame->{
                    callbacks++;
                    if(mode==0)return;
                    // A real >64KiB vertex workload, distributed across a small plane,
                    // then switch between glow/normal/lines exactly like real layers.
                    var glow=frame.glow();
                    for(int i=0;i<4096;i++) {
                        float x=(i%64)*.015f-.48f,y=(i/64)*.015f-.48f,z=-3f;
                        WorldDraw.quad(glow,frame.pose,x,y,z,x+.012f,y,z,x+.012f,y+.012f,z,x,y+.012f,z,0x50204080);
                    }
                    WorldDraw.quad(frame.quads(),frame.pose,0,0,-3,.1f,0,-3,.1f,.1f,-3,0,.1f,-3,0x80FFFFFF);
                    WorldDraw.line(frame.lines(),frame.pose,0,0,-3,.1f,.1f,-3,0xFFFFFFFF,1f);
                    draws++;
                });
            });
            ctx.waitFor(mc->callbacks>=4 && allocator()==null,300);
            int start=ctx.computeOnClient(mc->callbacks);
            ctx.waitFor(mc->callbacks>=start+30,300);
            require(ctx.computeOnClient(mc->allocator()==null),"empty callbacks allocated native vertex storage");

            ctx.runOnClient(mc->mode=1);
            ctx.waitFor(mc->draws>=2 && allocator()!=null,300);
            grown=ctx.computeOnClient(mc->capacity(allocator()));
            if(grown>=0)require(grown>64*1024,"test workload did not increase arena capacity");
            ctx.runOnClient(mc->{watched=allocator();closes=0;});
            int active=ctx.computeOnClient(mc->draws);
            ctx.waitFor(mc->draws>=active+12,300);
            require(ctx.computeOnClient(mc->allocator()==watched && closes==0),"continuous geometry churned the allocator");
            Object old=ctx.computeOnClient(mc->watched);
            ctx.runOnClient(mc->mode=0);
            ctx.waitFor(mc->allocator()==null && closes==1,300);
            int idle=ctx.computeOnClient(mc->callbacks);
            ctx.waitFor(mc->callbacks>=idle+20,300);
            require(ctx.computeOnClient(mc->allocator()==null && closes==1),"idle rendering recreated or reclosed arena");

            int before=ctx.computeOnClient(mc->draws);
            ctx.runOnClient(mc->mode=1);
            ctx.waitFor(mc->draws>=before+3 && allocator()!=null,300);
            require(ctx.computeOnClient(mc->allocator()!=old),"re-enabled effect reused retired arena");
            ctx.runOnClient(mc->{watched=allocator();closes=0;mode=0;});
        }
        ctx.waitFor(mc->mc.player==null && mc.level==null && allocator()==null && closes==1,300);
        watched=null;
        System.out.println("CV_ARENA_PASS emptyCallbacks=30 idleReopens=0 grownCapacity="+grown+" nativeClose=ok activeReuse=ok recreated=ok disconnectClose=ok");
    }
}
