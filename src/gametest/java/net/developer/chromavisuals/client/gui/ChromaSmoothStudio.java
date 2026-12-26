package net.developer.chromavisuals.client.gui;

import java.util.List;
import java.nio.file.*;
import java.util.Locale;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import net.minecraft.client.Screenshot;
import net.fabricmc.loader.api.FabricLoader;
import java.util.function.Predicate;
import java.util.function.Function;
import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.client.ChromaEngine;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.client.gui.components.UiElement;
import net.developer.chromavisuals.client.gui.components.Widgets;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.TitleScreen;
import org.lwjgl.glfw.GLFW;

/** Frame-indexed real UI capture, slowed offline. Every frame is read from the
 * ordinary Minecraft Main render target; no UI code changes, interpolation or input overlay.
 * The clip is not a measured FPS/performance benchmark. */
public final class ChromaSmoothStudio implements FabricClientGameTest {
    static final Path OUT=Path.of(System.getenv("CV_CAPTURE_DIR"));
    private final AtomicInteger pending=new AtomicInteger(), captured=new AtomicInteger();
    private final AtomicReference<Throwable> captureFailure=new AtomicReference<>();
    private final ExecutorService writers=Executors.newFixedThreadPool(2,r->{Thread t=new Thread(r,"UI image writer");t.setDaemon(true);return t;});
    private ClientGameTestContext ctx;
    @Override public void runTest(ClientGameTestContext context) {
        ctx=context;ctx.waitForScreen(TitleScreen.class);
        require(FabricLoader.getInstance().getModContainer("chromavisuals").orElseThrow().getMetadata().getVersion().getFriendlyString().equals("1.0.0-beta.16-rc.5"),"version mismatch");
        ctx.getInput().resizeWindow(1280,720);ctx.waitTicks(5);
        try(TestSingleplayerContext world=ctx.worldBuilder().create()){
            world.getClientLevel().waitForChunksRender();
            ctx.waitFor(mc->mc.level!=null && mc.player!=null && mc.screen==null,300);
            ctx.runOnClient(mc->{
                ModConfig.currentTab=Category.STUDIO.ordinal();
                ModConfig.menuSize=0;ModConfig.menuUiScale=1;ModConfig.dock=0;
                ModConfig.hudInMenu=false;ModConfig.descriptionsRussian=true;
                ModConfig.studioStillPreview=false;
                var mod=net.developer.chromavisuals.api.module.ModuleManager.all().stream().filter(m->m.name().equals("Neon Studio")).findFirst().orElseThrow();
                mod.settings().stream().filter(s->s.name().equals("Neon Palette")).findFirst().orElseThrow().deserialize("0");
                mod.settings().stream().filter(s->s.name().equals("Color Flow")).findFirst().orElseThrow().deserialize("true");
                mod.setEnabled(true);
            });
            ctx.getInput().pressKey(GLFW.GLFW_KEY_J);
            ctx.waitForScreen(MyModMenuScreen.class);ctx.waitTicks(12);
            // Palette is an actual widget below the initial studio view. Scroll to it smoothly,
            // in small real wheel events, using the current observed UI geometry.
            Position wheel = ctx.computeOnClient(mc->{
                var s=menu();
                return pixel(s,new XY(s.scroll.x+s.scroll.w-8,s.scroll.y+s.scroll.h/2));
            });
            move(wheel);
            float needed=ctx.computeOnClient(mc->{
                var s=menu();var e=find(items(s),z->z instanceof StudioPanel);
                int yy=boardPoint(e,4).y;
                return (float)Math.max(0,yy-(s.scroll.y+(int)(s.scroll.h*.71)));
            });
            require(needed>2,"palette not below desired center: "+needed);
            String init=ctx.computeOnClient(mc->StudioPanel.code());
            try{Files.createDirectories(OUT.resolve("frames"));}catch(Exception ex){throw new AssertionError(ex);}
            double old=0;
            long start=System.nanoTime();
            for(int n=0;n<340;n++){
                if(n<54){
                    double u=(n+1)/54.0;
                    double value=needed*u*u*(3-2*u);
                    double delta=value-old;old=value;
                    ctx.getInput().scroll(-delta/34.0);
                }
                if(n==62)verifyVisible(4);
                if(n==77)choose(4,n,"Ember");
                if(n==147)choose(5,n,"Glacier");
                if(n==217)choose(6,n,"Orchid");
                if(n==287)choose(3,n,"Aurora");
                if(n>=62){
                    int current=n<77?4:n<147?5:n<217?6:3;
                    int trigger=n<77?77:n<147?147:n<217?217:n<287?287:1000;
                    if(trigger-n<=12 && trigger-n>0){
                        Position target=ctx.computeOnClient(mc->{
                            var s=menu();var e=find(items(s),z->z instanceof StudioPanel);
                            return pixel(s,boardPoint(e,current));
                        });
                        // Actual cursor position travels through the widget area, not synthetic display.
                        double f=1-(trigger-n-1)/12.0;
                        move(new Position(wheel.x+(target.x-wheel.x)*f,wheel.y+(target.y-wheel.y)*f));
                    }
                }
                // Capture the next actual rendered frame at our fixed step and wait for the
                // render readback; no dropping due to wall-clock pace.
                ctx.waitTicks(1);
                capture(ctx,start);
                ctx.waitFor(mc->pending.get()==0,120);
                if(captureFailure.get()!=null)throw new AssertionError(captureFailure.get());
            }
            require(captured.get()==340,"frame count "+captured);
            require(palette()==0,"final palette wrong");
            System.out.printf(Locale.ROOT,"CV_SMOOTH_PASS frames=%d wall=%.3fs%n",captured.get(),(System.nanoTime()-start)/1e9);
            ctx.getInput().pressKey(GLFW.GLFW_KEY_J);
        }finally{writers.shutdown();}
        System.out.println("CV_SMOOTH_COMPLETE");
    }
    private int palette(){
        return ctx.computeOnClient(mc->{
            var mods=net.developer.chromavisuals.api.module.ModuleManager.all();
            var module=mods.stream().filter(m->m.name().equals("Neon Studio")).findFirst().orElseThrow();
            var setting=module.settings().stream().filter(s->s.name().equals("Neon Palette")).findFirst().orElseThrow();
            return ((net.developer.chromavisuals.api.module.ModeSetting)setting).index();
        });
    }
    private static XY boardPoint(UiElement e,int id){
        var board=(StudioBoard)read(e,"board");int[] r=((int[][])read(board,"rect"))[id];
        return new XY(e.x+r[0]+r[2]/2,e.y+r[1]+r[3]/2);
    }
    private void verifyVisible(int id){
        require(ctx.computeOnClient(mc->{
            var s=menu();var e=find(items(s),z->z instanceof StudioPanel);
            XY p=boardPoint(e,id);
            return s.scroll.contains(p.x,p.y);
        }),"palette did not scroll into viewport");
    }
    private void choose(int id,int frame,String name){
        verifyVisible(id);
        // Four actual UI input events, and state verification from the production setting.
        clickScrolled(e->e instanceof StudioPanel,e->boardPoint(e,id));
        require(palette()==id-3,"palette didn't select "+name+" index "+palette());
        System.out.println("CV_SMOOTH_EVENT frame="+frame+" palette="+name);
    }
    private static boolean button(UiElement e,String label) { return e instanceof Widgets.Button && label.equals(read(e,"label")); }
    private record XY(int x,int y) {}
    private record Position(double x,double y) {}
    private static XY center(UiElement e) { return new XY(e.x+e.w/2,e.y+e.h/2); }
    private static MenuScreenBase menu() {
        var screen=net.minecraft.client.Minecraft.getInstance().screen;
        require(screen instanceof MenuScreenBase,"expected Chroma screen, got "+screen);
        return (MenuScreenBase)screen;
    }
    @SuppressWarnings("unchecked")
    private static List<UiElement> items(MenuScreenBase s) { return (List<UiElement>) read(s.scroll,"items"); }
    private static UiElement find(List<UiElement> rows,Predicate<UiElement> target) {
        return rows.stream().filter(target).findFirst().orElseThrow(() -> new AssertionError("UI target not found"));
    }
    private static Position pixel(MenuScreenBase s, XY p) {
        var w=net.minecraft.client.Minecraft.getInstance().getWindow();
        require(p.x>=0 && p.y>=0 && p.x<s.width && p.y<s.height,"target offscreen "+p);
        return new Position(p.x*s.ui*w.getWidth()/w.getGuiScaledWidth(),p.y*s.ui*w.getHeight()/w.getGuiScaledHeight());
    }
    private void move(Position p) { ctx.getInput().setCursorPos(p.x,p.y); }
    private void click(Position p) { move(p); ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT); ctx.waitTicks(4); }
    /** Reveal via real wheel events, observing the actual animated geometry on each retry. */
    private void clickScrolled(Predicate<UiElement> target,Function<UiElement,XY> point) {
        reveal(target,point,true);
    }
    private void reveal(Predicate<UiElement> target,Function<UiElement,XY> point,boolean act){
        for (int attempt=0;attempt<12;attempt++) {
            Object[] place=ctx.computeOnClient(client -> {
                var s=menu(); var e=find(items(s),target);
                require(e.visible && e.enabled,"scrolled target disabled/hidden");
                XY p=point.apply(e);
                if(s.scroll.contains(p.x,p.y) && p.y>=s.scroll.y+1 && p.y<s.scroll.y+s.scroll.h-1) return new Object[]{pixel(s,p),0d};
                int mid=s.scroll.y+s.scroll.h/2;
                return new Object[]{pixel(s,new XY(s.scroll.x+s.scroll.w/2,mid)), (mid-p.y)/34d};
            });
            if((double)place[1]==0d) { if(act)click((Position)place[0]);else move((Position)place[0]);return; }
            move((Position)place[0]); ctx.getInput().scroll((double)place[1]); ctx.waitTicks(8);
        }
        throw new AssertionError("scrolled target could not be revealed by wheel");
    }
    private static Object read(Object obj,String field) {
        for (Class<?> c=obj.getClass();c!=null;c=c.getSuperclass()) {
            try { var f=c.getDeclaredField(field); f.setAccessible(true); return f.get(obj); }
            catch(NoSuchFieldException ignored) {}
            catch(ReflectiveOperationException e) { throw new AssertionError("read "+field,e); }
        }
        throw new AssertionError("missing field "+field+" on "+obj.getClass());
    }
    private void capture(ClientGameTestContext ctx,long start) {
        final int index=captured.incrementAndGet();
        pending.incrementAndGet();
        ctx.runOnClient(mc -> {
            long micros=(System.nanoTime()-start)/1000L;
            Path target=OUT.resolve("frames").resolve(String.format(Locale.ROOT,"%05d.png",index));
            Screenshot.takeScreenshot(mc.getMainRenderTarget(), image -> {
                try {
                    writers.execute(() -> {
                        try(image){image.writeToFile(target);}
                        catch(Throwable e){captureFailure.compareAndSet(null,e);}
                        finally{pending.decrementAndGet();}
                    });
                } catch(Throwable e){image.close();captureFailure.compareAndSet(null,e);pending.decrementAndGet();}
            });
        });
    }
    private static void require(boolean v,String msg){if(!v)throw new AssertionError(msg);}
}
