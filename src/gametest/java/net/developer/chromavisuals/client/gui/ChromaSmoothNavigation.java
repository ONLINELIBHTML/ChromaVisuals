package net.developer.chromavisuals.client.gui;

import java.util.List;
import java.util.Map;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.ModuleManager;
import net.developer.chromavisuals.client.gui.components.TextField;
import net.developer.chromavisuals.module.visuals.CustomCrosshairModule;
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

/** Isolated offline filming of two genuine RC.5 UI actions.
 * Every sample is the next actual normal main render target, driven by real keyboard/mouse.
 * A new QA fixture profile (no user data) is saved and verified before the second clip. */
public final class ChromaSmoothNavigation implements FabricClientGameTest {
    static final Path OUT=Path.of(System.getenv("CV_CAPTURE_DIR"));
    static final String PROFILE="Demo-6";
    private final AtomicInteger pending=new AtomicInteger(), captured=new AtomicInteger();
    private final AtomicReference<Throwable> captureFailure=new AtomicReference<>();
    private final ExecutorService writers=Executors.newFixedThreadPool(2,r->{Thread t=new Thread(r,"Nav image writer");t.setDaemon(true);return t;});
    private ClientGameTestContext ctx;
    private String shot;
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
                ModConfig.studioStillPreview=false;ModConfig.menuTheme=4;
                ModConfig.favorites.remove("Trails");
            });
            ctx.getInput().pressKey(GLFW.GLFW_KEY_J);ctx.waitForScreen(MyModMenuScreen.class);ctx.waitTicks(12);
            filmSearch();
            ctx.getInput().pressKey(GLFW.GLFW_KEY_J);ctx.waitFor(mc->mc.screen==null,120);
            ctx.runOnClient(mc->{
                ModConfig.currentTab=Category.STUDIO.ordinal();
                var cross=CustomCrosshairModule.INSTANCE;
                cross.setEnabled(false);cross.size.set(6);cross.keybind().setKey(GLFW.GLFW_KEY_F8);
            });
            ctx.getInput().pressKey(GLFW.GLFW_KEY_J);ctx.waitForScreen(MyModMenuScreen.class);ctx.waitTicks(10);
            prepareProfile();
            filmProfile();
            ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);ctx.waitForScreen(MyModMenuScreen.class);
            ctx.getInput().pressKey(GLFW.GLFW_KEY_J);ctx.waitFor(mc->mc.screen==null,120);
        }finally{writers.shutdown();}
        System.out.println("CV_NAV_COMPLETE");
    }
    private void filmSearch(){
        final String query="Trails";
        film("search",290,n->{
            if(n==13){
                clickFixed(e->e==read(menu(),"search"));
                require(ctx.computeOnClient(mc->((TextField)read(menu(),"search")).value().isEmpty()),"search not empty");
            }
            for(int i=0;i<query.length();i++) if(n==19+i*7){
                ctx.getInput().typeChars(query.substring(i,i+1));ctx.waitTicks(2);
                final String expected=query.substring(0,i+1);
                require(ctx.computeOnClient(mc->expected.equals(read(menu(),"searchText"))),"query mismatch "+expected);
                System.out.println("CV_NAV_EVENT search "+n+" text="+expected);
            }
            if(n==78){
                require(hasCard("Trails"),"search has no Trails");
                clickScrolled(e->card(e,"Trails"),e->new XY(e.x+e.w-38,e.y+e.h/2));
                require(ctx.computeOnClient(mc->ModConfig.favorites.contains("Trails")),"star did not toggle");
                System.out.println("CV_NAV_EVENT search "+n+" star");
            }
            if(n==145){clickFixed(e->named(e,"SearchAction"));require(ctx.computeOnClient(mc->"".equals(read(menu(),"searchText"))),"clear failed");}
            if(n==155){
                clickFixed(e->named(e,"QuickTab") && read(e,"category")==Category.FAVORITES);
                require(ctx.computeOnClient(mc->ModConfig.currentTab==Category.FAVORITES.ordinal()),"Pins nav failed");
                require(hasCard("Trails"),"Pins missing Trails");
                System.out.println("CV_NAV_EVENT search "+n+" pins");
            }
            if(n==218){
                clickScrolled(e->card(e,"Trails"),e->new XY(e.x+e.w-16,e.y+e.h/2));
                require(ctx.computeOnClient(mc->read(menu(),"openModule")==module("Trails")),"details didn't open");
                System.out.println("CV_NAV_EVENT search "+n+" details");
            }
        });
    }
    private void prepareProfile(){
        Path local=ConfigsScreen.profilesDir().resolve(PROFILE+".json");
        require(!Files.exists(local),"unexpected profile file");
        clickScrolled(e->button(e,"Локальные профили"),ChromaSmoothNavigation::center);
        ctx.waitForScreen(ConfigsScreen.class);ctx.waitTicks(6);
        clickFixed(e->e==read(menu(),"nameField"));
        ctx.getInput().typeChars(PROFILE);ctx.waitTicks(3);
        clickFixed(e->e==read(menu(),"saveButton"));
        require(Files.isRegularFile(local),"fixture save failed");
        require(ctx.computeOnClient(mc->read(menu(),"preview")!=null),"profile preview absent");
        ctx.runOnClient(mc->{
            var cross=CustomCrosshairModule.INSTANCE;
            cross.size.set(12);cross.keybind().setKey(GLFW.GLFW_KEY_F7);
        });
        clickScrolled(e->named(e,"ProfileRow") && (PROFILE+".json").equals(read(e,"fileName")),ChromaSmoothNavigation::center);
        require(ctx.computeOnClient(mc->read(menu(),"summary") instanceof LocalProfiles.Summary s && s.settings()>0 && s.keys()>0),"fixture diff missing");
        assertCross(12,GLFW.GLFW_KEY_F7);
    }
    private void filmProfile(){
        Map<String,Object> before=ctx.computeOnClient(mc->LocalProfiles.capture());
        film("profile",290,n->{
            if(n==85){
                clickFixed(e->e==read(menu(),"applyButton"));
                assertCross(6,GLFW.GLFW_KEY_F7);
                require(ctx.computeOnClient(mc->String.valueOf(read(menu(),"status")).contains("Применён")),"application status absent");
                System.out.println("CV_NAV_EVENT profile "+n+" applied");
            }
            if(n==175){
                clickFixed(e->e==read(menu(),"undoButton"));
                require(ctx.computeOnClient(mc->LocalProfiles.capture()).equals(before),"Undo did not restore");
                assertCross(12,GLFW.GLFW_KEY_F7);
                require(ctx.computeOnClient(mc->String.valueOf(read(menu(),"status")).contains("восстановлены")),"undo status absent");
                System.out.println("CV_NAV_EVENT profile "+n+" restored");
            }
            // Actual pointer travels to the next button over successive rendered frames;
            // move at native widget coordinates, no synthetic cursor or painted UI interactions.
            if(n>=64 && n<85 || n>=154 && n<175){
                boolean apply=n<85;int end=apply?85:175;float u=(n-(end-21))/21f;
                Position p=ctx.computeOnClient(mc->{
                    var s=menu();var e=(UiElement)read(s,apply?"applyButton":"undoButton");
                    return pixel(s,center(e));
                });
                move(new Position(p.x,p.y-60*(1-u)));
            }
        });
    }
    private void assertCross(int size,int key){
        require(ctx.computeOnClient(mc->{var c=CustomCrosshairModule.INSTANCE;return c.size.get()==size && c.keybind().key()==key;}),"crosshair fixture mismatch");
    }
    private void film(String name,int number,java.util.function.IntConsumer actions){
        shot=name;captured.set(0);
        try{Files.createDirectories(OUT.resolve(shot));}catch(Exception ex){throw new AssertionError(ex);}
        long start=System.nanoTime();
        for(int n=0;n<number;n++){
            actions.accept(n);ctx.waitTicks(1);capture(ctx,start);
            ctx.waitFor(mc->pending.get()==0,120);
            if(captureFailure.get()!=null)throw new AssertionError(captureFailure.get());
        }
        require(captured.get()==number,"frame count "+captured);
        System.out.printf(Locale.ROOT,"CV_NAV_PASS %s frames=%d wall=%.3fs%n",name,captured.get(),(System.nanoTime()-start)/1e9);
    }
    private static boolean named(Object o,String n){return o.getClass().getSimpleName().equals(n);}
    private static boolean card(UiElement e,String name){return e instanceof Widgets.ModuleCard && ((Module)read(e,"module")).name().equals(name);}
    private static Module module(String n){return ModuleManager.all().stream().filter(m->m.name().equals(n)).findFirst().orElseThrow();}
    private boolean hasCard(String name){return ctx.computeOnClient(mc->items(menu()).stream().anyMatch(e->card(e,name)));}
    private void clickFixed(Predicate<UiElement> target){
        Position p=ctx.computeOnClient(mc->{
            var s=menu();var e=find(s.fixed,target);
            require(e.visible && e.enabled,"fixed item unavailable");
            return pixel(s,center(e));
        });
        click(p);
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
            Path target=OUT.resolve(shot).resolve(String.format(Locale.ROOT,"%05d.png",index));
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
    private static void require(boolean ok,String msg){if(!ok)throw new AssertionError(msg);}
}
