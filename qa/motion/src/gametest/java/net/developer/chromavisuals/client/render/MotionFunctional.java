package net.developer.chromavisuals.client.render;

import java.lang.reflect.Field;
import org.joml.Matrix4f;
import net.developer.chromavisuals.module.effects.CloudsHazeModule;
import net.developer.chromavisuals.module.effects.OptimizationModule;
import net.developer.chromavisuals.module.effects.ShadersLiteModule;
import net.developer.chromavisuals.module.visuals.BloomModule;
import net.developer.chromavisuals.module.visuals.MotionBlurModule;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.TitleScreen;

/** Uses the real game framebuffer and renderer entry points. Only the frame interval and projection
 * are controlled, so a slow CI GPU cannot turn every transition into a dropped-frame reset. */
public final class MotionFunctional implements FabricClientGameTest {
    private static final boolean BASELINE = "baseline".equals(System.getenv("CV_MOTION_MODE"));
    private static Field field(Class<?> c, String name) {
        try {
            var f = c.getDeclaredField(name);
            f.setAccessible(true);
            return f;
        } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
    }
    private static Object read(String name) {
        try { return field(WorldFx.class, name).get(null); }
        catch (IllegalAccessException e) { throw new AssertionError(e); }
    }
    private static int drawn() {
        Object guard=read("MOTION");
        try { return field(guard.getClass(),"frames").getInt(guard); }
        catch (IllegalAccessException e) { throw new AssertionError(e); }
    }
    private static long clock() { return (Long)read("prevNanos"); }
    private static void render(Matrix4f projection, int gapMs) {
        try { field(WorldFx.class,"prevNanos").setLong(null,System.nanoTime() - 1_000_000L * gapMs); }
        catch (IllegalAccessException e) { throw new AssertionError(e); }
        long before=clock();
        WorldFx.beginFrame(); WorldFx.captureProjection(projection); WorldFx.applyWorld(); WorldFx.applyPost();
        if (MotionBlurModule.INSTANCE.isEnabled()) check(clock() != before,"current frame didn't advance motion history");
    }
    private static void check(boolean yes,String reason) { if (!yes) throw new AssertionError(reason); }

    @Override public void runTest(ClientGameTestContext ctx) {
        ctx.waitForScreen(TitleScreen.class);
        ctx.getInput().resizeWindow(720,480);
        try (TestSingleplayerContext world=ctx.worldBuilder().create()) {
            world.getClientLevel().waitForChunksRender();
            ctx.waitFor(mc -> mc.player!=null && mc.level!=null && mc.screen==null && !mc.isPaused(), 300);
            ctx.runOnClient(mc->{
                // All other fullscreen consumers off, so scratch texture ownership is observable.
                OptimizationModule.INSTANCE.setEnabled(false);
                CloudsHazeModule.INSTANCE.setEnabled(false);
                ShadersLiteModule.INSTANCE.setEnabled(false);
                BloomModule.INSTANCE.setEnabled(false);
                MotionBlurModule.INSTANCE.setEnabled(false);
                Matrix4f p=new Matrix4f().perspective(1.05f,1.5f,.05f,500f);
                Matrix4f zoom=new Matrix4f().perspective(.87f,1.5f,.05f,500f);
                Matrix4f jitter=new Matrix4f(zoom).m20(.003f);
                render(p,16);
                check(read("copy")==null,"disabled pass retained a full-size framebuffer copy");
                MotionBlurModule.INSTANCE.setEnabled(true);
                render(p,16);
                check(drawn()==0,"blurred first frame");
                for (int n=0;n<60;n++) render(p,16);
                int still=drawn();
                check(still==(BASELINE?60:0),"60 still frames, observed draws="+still);
                if(!BASELINE)check(read("copy")==null,"allocated a texture for untouched camera");
                render(zoom,16);
                check(drawn()==still+1,"did not render changed FOV");
                Object target=read("copy");
                check(target!=null,"real GPU draw did not allocate its source");
                render(zoom,16);
                check(read("copy")==target,"identical single pose thrashed the GPU texture");
                render(jitter,16);
                check(drawn()==still+(BASELINE?3:2),"did not render projection-only shift after still frame");
                check(read("copy")==target,"reallocated an unchanged-size texture");
                int last=drawn();
                render(p,300); // discontinuous; must reseed without drawing
                check(drawn()==last,"blurred across a long pause");
                render(zoom,16);
                check(drawn()==last+1,"first valid transition after reseed was missed");
                int beforeIdle=drawn();
                for(int n=0;n<12;n++)render(zoom,16);
                check(drawn()==beforeIdle+(BASELINE?12:0),"long static segment");
                if(!BASELINE)check(read("copy")==null,"long idle failed to release scratch texture");
                MotionBlurModule.INSTANCE.setEnabled(false);render(zoom,16);
                check(read("copy")==null && drawn()==0,"disable did not clear render guard and texture");
                System.out.println("CV_MOTION_PASS mode="+(BASELINE?"baseline":"candidate")+" stationaryFrames=60 stationaryDraws="+still+" zoom=ok jitter=ok idleRelease=ok reset=ok");
            });
        }
    }
}
