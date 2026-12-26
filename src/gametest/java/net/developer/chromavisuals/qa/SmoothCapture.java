package net.developer.chromavisuals.qa;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.developer.chromavisuals.module.overview.FreeLookModule;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/** Frame-indexed capture for offline cinematics. Captures each real Minecraft render once.
 * No synthesized frames, no tick-based sampling, no production changes. */
public final class SmoothCapture {
    private static final Path OUT=Path.of(System.getenv("CV_CAPTURE_DIR"));
    private static final int COUNT=ChromaPromoMotion.COUNT;

    private static double maxY=0;
    private static int swings=0;
    public static int readCount(){return readbacks;}
    public static double maxY(){return maxY;}
    public static int swings(){return swings;}
    private static final AtomicInteger pending=new AtomicInteger();
    private static final AtomicReference<Throwable> error=new AtomicReference<>();
    private static final ExecutorService writer=Executors.newFixedThreadPool(3,r->{Thread t=new Thread(r,"Smooth QA frame writer");t.setDaemon(true);return t;});
    private static volatile boolean active;
    private static volatile int readbacks;
    private static final long[] realNanos=new long[COUNT];
    private static int prepared=-1;
    private static double angle=ChromaPromoMotion.ANGLE;
    private static long epoch;
    public static void start(){
        try{Files.createDirectories(OUT.resolve("frames"));}catch(Exception e){throw new AssertionError(e);}
        active=true;epoch=System.nanoTime();
    }
    public static void before(Minecraft mc){
        if(!active||readbacks>=COUNT||error.get()!=null||mc.level==null||mc.player==null||mc.screen!=null)return;
        // The exact pose is a smooth function of frame index, not operating system time.
        final double t=readbacks/(COUNT-1.0);
        final double target=ChromaPromoMotion.ANGLE+(ChromaPromoMotion.MAP?21:ChromaPromoMotion.FOG?15:17)*(0.5-0.5*Math.cos(Math.PI*t));
        FreeLookModule.INSTANCE.addMouse((target-angle)/0.15,0);
        FreeLookModule.INSTANCE.distance.set((float)(3.4+0.12*Math.sin(t*Math.PI)));
        if(readbacks==COUNT/2)ChromaPromoMotion.contrast();
        if(ChromaPromoMotion.FOG){
            double g=Math.max(0,Math.min(1,(readbacks-103.0)/34));g=g*g*(3-2*g);
            int red=(int)Math.round(150+96*g),green=(int)Math.round(184-20*g),blue=(int)Math.round(250-111*g);
            net.developer.chromavisuals.module.effects.FogModule.INSTANCE.color.setRgb(red<<16|green<<8|blue);
        }
        maxY=Math.max(maxY,mc.player.getY());
        angle=target; prepared=readbacks;
    }
    public static void after(Minecraft mc){
        if(!active||readbacks>=COUNT||error.get()!=null||prepared!=readbacks)return;
        if(pending.get()>45){error.compareAndSet(null,new AssertionError("capture readback backlog "+pending.get()));return;}
        final int n=readbacks++; prepared=-1; realNanos[n]=System.nanoTime()-epoch;
        final Path file=OUT.resolve("frames").resolve(String.format(Locale.ROOT,"%05d.png",n));
        pending.incrementAndGet();
        try {
            Screenshot.takeScreenshot(mc.getMainRenderTarget(),image->{
                try {
                    writer.execute(()->{
                        try(image){image.writeToFile(file);}
                        catch(Throwable e){error.compareAndSet(null,e);}
                        finally {pending.decrementAndGet();}
                    });
                }catch(Throwable e){image.close();error.compareAndSet(null,e);pending.decrementAndGet();}
            });
        } catch(Throwable e){error.compareAndSet(null,e);pending.decrementAndGet();}
    }
    public static boolean finished(){return error.get()!=null||(readbacks==COUNT&&pending.get()==0);}
    public static void assertComplete(){
        if(error.get()!=null)throw new AssertionError(error.get());
        if(readbacks!=COUNT||pending.get()!=0)throw new AssertionError("incomplete "+readbacks+"/"+pending.get());
        StringBuilder csv=new StringBuilder("frame,actual_capture_seconds\n");
        for(int i=0;i<COUNT;i++)csv.append(i).append(',').append(realNanos[i]/1e9).append('\n');
        try {Files.writeString(OUT.resolve("source-timing.csv"),csv.toString());}
        catch(Exception e){throw new AssertionError(e);}
    }
    public static void stop(){active=false;writer.shutdown();}
}
