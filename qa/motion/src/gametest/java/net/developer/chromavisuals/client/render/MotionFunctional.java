package net.developer.chromavisuals.client.render;

import java.lang.reflect.Field;
import java.util.HashSet;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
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

    private record Rgb(int w,int h,int[] pixels) {}
    private static void readRgb(Minecraft mc,AtomicReference<Rgb> destination) {
        // Capture commands are submitted before and after the tested pass sequence on one render
        // thread. No advancing world time, GUI text or natural render is interleaved.
        Screenshot.takeScreenshot(mc.getMainRenderTarget(),image->{
            try(image) {
                int w=image.getWidth(), h=image.getHeight(), i=0;
                int[] rgb=new int[w*h];
                for(int y=0;y<h;y++)for(int x=0;x<w;x++)rgb[i++]=image.getPixel(x,y)&0xFFFFFF;
                destination.set(new Rgb(w,h,rgb));
            }
        });
    }
    private static void compareRgb(Rgb a,Rgb b) {
        check(a.w==b.w && a.h==b.h && a.w*a.h>4096,"capture size");
        HashSet<Integer> seen=new HashSet<>();int changed=0,maxDelta=0;
        for(int i=0;i<a.pixels.length;i++) {
            int old=a.pixels[i], actual=b.pixels[i];
            if(seen.size()<64)seen.add(old);
            if(old!=actual)changed++;
            for(int shift=0;shift<=16;shift+=8)maxDelta=Math.max(maxDelta,Math.abs(((old>>shift)&255)-((actual>>shift)&255)));
        }
        System.out.printf("CV_MOTION_RGB mode=%s width=%d height=%d samples=%d inputColorsAtLeast=%d changed=%d maxChannelDelta=%d%n",
                BASELINE?"baseline":"candidate",a.w,a.h,a.pixels.length,seen.size(),changed,maxDelta);
        check(seen.size()>=16,"blank or uniform test image");
        check(changed==0,"still camera changed RGB relative to the same framebuffer input");
    }

    @Override public void runTest(ClientGameTestContext ctx) {
        ctx.waitForScreen(TitleScreen.class);
        var rgbBefore=new AtomicReference<Rgb>(); var rgbAfter=new AtomicReference<Rgb>();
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
                readRgb(mc,rgbBefore);
                for (int n=0;n<60;n++) render(p,16);
                readRgb(mc,rgbAfter);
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
            ctx.waitFor(mc -> rgbBefore.get()!=null && rgbAfter.get()!=null,150);
            compareRgb(rgbBefore.get(),rgbAfter.get());
        }
    }
}
