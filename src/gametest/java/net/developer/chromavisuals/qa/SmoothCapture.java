package net.developer.chromavisuals.qa;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.developer.chromavisuals.module.overview.FreeLookModule;
import java.nio.file.*;
import java.util.Locale;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
/** Native game capture. Every recorded frame is one real, different render callback. */
public final class SmoothCapture {
    private static final ExecutorService writer=Executors.newFixedThreadPool(3,r->{Thread t=new Thread(r,"Demo frame writer");t.setDaemon(true);return t;});
    private static final AtomicInteger pending=new AtomicInteger();
    private static final AtomicReference<Throwable> error=new AtomicReference<>();
    private static volatile boolean active;
    private static volatile int readbacks;
    private static Path out;
    private static int count, prepared=-1, last=-1;
    private static long[] nanos;
    private static long epoch;
    private static double angle, yawFrom, yawTo;
    private static java.util.function.IntConsumer event;
    public static void start(String name,int frames,double from,double to,java.util.function.IntConsumer logic) {
        if(active||pending.get()!=0)throw new AssertionError("previous recording active");
        out=Path.of(System.getenv("CV_CAPTURE_DIR")).resolve(name);
        try{Files.createDirectories(out.resolve("frames"));}catch(Exception e){throw new AssertionError(e);}
        count=frames;readbacks=0;prepared=last=-1;nanos=new long[count];error.set(null);epoch=System.nanoTime();event=logic;
        FreeLookModule.resetOffsets();yawFrom=from;yawTo=to;angle=0;
        active=true;
    }
    public static void before(Minecraft mc){
        if(!active||readbacks>=count||error.get()!=null||mc.level==null||mc.player==null||pending.get()>=12)return;
        double t=readbacks/(count-1.0),target=yawFrom+(yawTo-yawFrom)*t;
        FreeLookModule.INSTANCE.addMouse((target-angle)/0.15,0);angle=target;
        if(last!=readbacks)event.accept(last=readbacks);
        prepared=readbacks;
    }
    public static void after(Minecraft mc){
        if(!active||readbacks>=count||error.get()!=null||prepared!=readbacks)return;
        final int n=readbacks++;prepared=-1;nanos[n]=System.nanoTime()-epoch;
        final Path file=out.resolve("frames").resolve(String.format(Locale.ROOT,"%05d.png",n));
        pending.incrementAndGet();
        try{Screenshot.takeScreenshot(mc.getMainRenderTarget(),image->{
            try{writer.execute(()->{try(image){image.writeToFile(file);}catch(Throwable e){error.compareAndSet(null,e);}finally{pending.decrementAndGet();}});}
            catch(Throwable e){image.close();error.compareAndSet(null,e);pending.decrementAndGet();}
        });}catch(Throwable e){error.compareAndSet(null,e);pending.decrementAndGet();}
    }
    public static boolean finished(){return error.get()!=null||(readbacks==count&&pending.get()==0);}
    public static void complete(){
        if(error.get()!=null)throw new AssertionError(error.get());
        if(readbacks!=count||pending.get()!=0)throw new AssertionError("incomplete");
        active=false;
        StringBuilder csv=new StringBuilder("frame,native_time_sec\n");
        for(int i=0;i<count;i++)csv.append(i).append(',').append(nanos[i]/1e9).append('\n');
        try{Files.writeString(out.resolve("source-timing.csv"),csv.toString());Files.writeString(out.resolve("complete"),"ok\n");}
        catch(Exception e){throw new AssertionError(e);}
    }
}
