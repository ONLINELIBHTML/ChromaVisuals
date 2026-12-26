package net.developer.chromavisuals.client.gui;

import java.util.*;
import java.util.function.*;
import java.nio.file.*;
import java.util.concurrent.atomic.AtomicBoolean;
import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.api.module.ModuleManager;
import net.developer.chromavisuals.client.gui.components.*;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import org.lwjgl.glfw.GLFW;

/** Actual menu, text, wheel, clicks and Back key in a throwaway Minecraft world. */
public final class MenuSearchFunctional implements FabricClientGameTest {
    private ClientGameTestContext ctx;
    private static List<UiElement> rows() {
        return items(menu()).stream().filter(e->e.getClass().getSimpleName().equals("SettingResult")).toList();
    }
    private static List<ModuleManager.SettingMatch> page() {
        return rows().stream().map(e->(ModuleManager.SettingMatch)read(e,"match")).toList();
    }
    private void shot(String name) {
        AtomicBoolean done=new AtomicBoolean();
        ctx.waitTicks(4);
        ctx.runOnClient(mc->Screenshot.takeScreenshot(mc.getMainRenderTarget(),image->{
            try(image){Path out=Path.of("menu-search-proof").toAbsolutePath(); Files.createDirectories(out);image.writeToFile(out.resolve(name+".png"));done.set(true);}
            catch(Exception e){throw new AssertionError(e);}
        }));
        ctx.waitFor(mc->done.get(),100);
    }
    @Override public void runTest(ClientGameTestContext context) {
        ctx=context;ctx.waitForScreen(TitleScreen.class);
        ctx.getInput().resizeWindow(1280,720);ctx.waitTicks(5);
        try(TestSingleplayerContext world=ctx.worldBuilder().create()){
            world.getClientLevel().waitForChunksRender();
            ctx.waitFor(mc->mc.screen==null && mc.player!=null,200);
            ctx.runOnClient(mc->{ModConfig.descriptionsRussian=false;ModConfig.menuSize=0;ModConfig.menuUiScale=1;ModConfig.dock=0;});
            ctx.getInput().pressKey(GLFW.GLFW_KEY_J);
            ctx.waitForScreen(MyModMenuScreen.class);ctx.waitTicks(8);
            String q=ctx.computeOnClient(mc->List.of("color","size","mode","show","speed","width","radius","glow","effect","scale","on","the").stream()
                .filter(x->FeatureSearch.find(x,FeatureSearch.Scope.SETTINGS).settings().size()>48)
                .min(Comparator.comparingInt(x->FeatureSearch.find(x,FeatureSearch.Scope.SETTINGS).settings().size())).orElseThrow());
            clickFixed(e->e==read(menu(),"search"));ctx.getInput().typeChars(q);ctx.waitTicks(5);
            clickScrolled(e->e.getClass().getSimpleName().equals("SearchFilterBar"),e->new XY(e.x+7*e.w/8,e.y+25));
            var expected=ctx.computeOnClient(mc->FeatureSearch.find(q,FeatureSearch.Scope.SETTINGS).settings());
            var all=new ArrayList<ModuleManager.SettingMatch>();int visited=0;
            do {
                var visible=ctx.computeOnClient(mc->page());
                require(visible.equals(expected.subList(visited,Math.min(expected.size(),visited+40))),"wrong page slice at "+visited);
                visited+=visible.size();all.addAll(visible);
                if(visited==40) {
                    // Use the bottom pager, not a programmatic paging method.
                    UiElement bottom=ctx.computeOnClient(mc->items(menu()).stream().filter(e->button(e,"Next")).reduce((a,b)->b).orElseThrow());
                    clickScrolled(e->e==bottom,MenuSearchFunctional::center);
                    var second=expected.get(47);
                    UiElement target=ctx.computeOnClient(mc->rows().get(7));
                    reveal(e->e==target,MenuSearchFunctional::center,false);
                    ctx.waitTicks(10);
                    int before=ctx.computeOnClient(mc->menu().scroll.visibleOffset());
                    require(before>30,"did not exercise actual nonzero scroll");
                    clickScrolled(e->e==target,MenuSearchFunctional::center);
                    require(ctx.computeOnClient(mc->second.equals(read(menu(),"focusedSetting")) && read(menu(),"openModule")!=null),"wrong second-page setting opened");
                    ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);ctx.waitTicks(5);
                    require(ctx.computeOnClient(mc->read(menu(),"openModule")==null && page().contains(second) && Math.abs(menu().scroll.visibleOffset()-before)<=2),"Back lost result page or position");
                    shot("back-to-second-page");
                } else if(visited<expected.size()){
                    clickScrolled(e->button(e,"Next"),MenuSearchFunctional::center);
                }
            } while(visited<expected.size());
            require(all.equals(expected),"missing/duplicated setting across pages");
            require(ctx.computeOnClient(mc->items(menu()).stream().noneMatch(e->button(e,"Next"))),"next control on final page");
            clickScrolled(e->button(e,"Previous"),MenuSearchFunctional::center);
            require(ctx.computeOnClient(mc->page().contains(expected.get(((expected.size()-1)/40-1)*40))),"previous skipped result range");
            clickScrolled(e->e.getClass().getSimpleName().equals("SearchFilterBar"),e->new XY(e.x+e.w/8,e.y+25));
            require(ctx.computeOnClient(mc->(int)read(menu(),"settingsPage")==0 && menu().scroll.visibleOffset()==0),"scope did not reset paging");
            clickFixed(e->e.getClass().getSimpleName().equals("SearchAction"));
            require(ctx.computeOnClient(mc->((TextField)read(menu(),"search")).value().isEmpty() && rows().isEmpty()),"clear left stale setting rows");
            ctx.getInput().typeChars("Friends");ctx.waitTicks(5);
            require(ctx.computeOnClient(mc->items(menu()).stream().anyMatch(e->e instanceof Widgets.ModuleCard && ((net.developer.chromavisuals.api.module.Module)read(e,"module")).name().equals("Friends"))),"new query did not show Friends");
            System.out.println("CV_SEARCH_PAGING_PASS query="+q+" rows="+visited+" pages="+((visited+39)/40)+" actual J/text/filter/wheel/page/Back/clear");
        }
    }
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
    private static void require(boolean yes,String message){if(!yes)throw new AssertionError(message);}
}
