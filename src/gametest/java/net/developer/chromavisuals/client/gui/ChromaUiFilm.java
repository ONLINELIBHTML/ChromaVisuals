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

/** Film the unchanged production menu through actual Fabric mouse and keyboard events.
 * Only synthetic singleplayer scene and freshly-created local settings, no user data. */
public final class ChromaUiFilm implements FabricClientGameTest {
    static final Path OUT=Path.of(System.getenv("CV_CAPTURE_DIR"));
    private final AtomicInteger pending=new AtomicInteger(), captured=new AtomicInteger();
    private final AtomicReference<Throwable> captureFailure=new AtomicReference<>();
    private final ExecutorService writers=Executors.newFixedThreadPool(2,r->{Thread t=new Thread(r,"UI image writer");t.setDaemon(true);return t;});
    private ClientGameTestContext ctx;
    private String shot;
    @Override public void runTest(ClientGameTestContext context) {
        ctx=context; ctx.waitForScreen(TitleScreen.class);
        require(FabricLoader.getInstance().getModContainer("chromavisuals").orElseThrow().getMetadata().getVersion().getFriendlyString().equals("1.0.0-beta.16-rc.5"),"version mismatch");
        ctx.getInput().resizeWindow(1280,720); ctx.waitTicks(5);
        try(TestSingleplayerContext world=ctx.worldBuilder().create()) {
            world.getClientLevel().waitForChunksRender();
            ctx.waitFor(mc-> mc.level!=null && mc.player!=null && mc.screen==null,300);
            ctx.runOnClient(mc->{ModConfig.currentTab=Category.STUDIO.ordinal();ModConfig.menuSize=0;ModConfig.menuUiScale=1;ModConfig.dock=0;ModConfig.hudInMenu=false;ModConfig.descriptionsRussian=true;ModConfig.studioStillPreview=false;});
            ctx.getInput().pressKey(GLFW.GLFW_KEY_J);
            ctx.waitForScreen(MyModMenuScreen.class); ctx.waitTicks(16);
            // Part 1: animated preset comparison which deliberately never applies the effect.
            String before=ctx.computeOnClient(mc->StudioPanel.code());
            record("compare",new double[]{1.7,4.6,7.5,10.5}, new Runnable[]{
                ()->board(1),()->board(17),()->board(18),()->board(20)});
            require(before.equals(ctx.computeOnClient(mc->StudioPanel.code())),"draft mutated live scene");
            // Part 2: save a genuine Solo scene; write/read only the code we just generated.
            reveal(e->button(e,"Запомнить для этого сервера"),ChromaUiFilm::center,false);
            ctx.waitTicks(12);
            record("scene",new double[]{1.7,5.7,9.5},new Runnable[]{
                ()->{clickScrolled(e->button(e,"Запомнить для этого сервера"),ChromaUiFilm::center);
                    require(ctx.computeOnClient(mc->StudioPanel.code().equals(ModConfig.sceneCodes[StudioPanel.slot()])),"scene wasn't saved");},
                ()->{clickScrolled(e->button(e,"Скопировать код сцены"),ChromaUiFilm::center);
                    require(ctx.computeOnClient(mc->mc.keyboardHandler.getClipboard().equals(StudioPanel.code())),"copy mismatch");},
                ()->{clickScrolled(e->button(e,"Применить код из буфера"),ChromaUiFilm::center);
                    require(ctx.computeOnClient(mc->"Готово".equals(read(menu(),"sceneMessage"))),"apply failed");}
            });
            ctx.getInput().pressKey(GLFW.GLFW_KEY_J);
        } finally {writers.shutdown();}
        System.out.println("CV_UI_COMPLETE");
    }
    private void board(int id){
        clickScrolled(e->e instanceof StudioPanel,e->{
            var board=(StudioBoard)read(e,"board");int[] r=((int[][])read(board,"rect"))[id];
            return new XY(e.x+r[0]+r[2]/2,e.y+r[1]+r[3]/2);
        });
    }
    private void record(String name,double[] times,Runnable[] actions){
        shot=name;captured.set(0);int stage=0;
        try{Files.createDirectories(OUT.resolve(name));}catch(Exception e){throw new AssertionError(e);}
        long start=System.nanoTime();
        while(true){
            double t=(System.nanoTime()-start)/1.0e9;
            if(t>=13.6)break;
            if(stage<times.length && t>=times[stage]){
                actions[stage].run();
                System.out.printf(Locale.ROOT,"CV_UI_EVENT %s %d %.3f%n",name,stage,(System.nanoTime()-start)/1.0e9);
                stage++;
            }
            if(captureFailure.get()!=null)throw new AssertionError(captureFailure.get());
            if(pending.get()<4) capture(ctx,start);
            ctx.waitTicks(1);
        }
        ctx.waitFor(mc->pending.get()==0,240);
        if(captureFailure.get()!=null)throw new AssertionError(captureFailure.get());
        require(stage==times.length && captured.get()>=65,"capture incomplete "+name+" "+stage+"/"+captured);
        System.out.println("CV_UI_CLIP "+name+" "+captured);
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
            Path target=OUT.resolve(shot).resolve(String.format(Locale.ROOT,"%09d-%05d.png",micros,index));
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
    private static void require(boolean value,String msg){if(!value)throw new AssertionError(msg);}
}
