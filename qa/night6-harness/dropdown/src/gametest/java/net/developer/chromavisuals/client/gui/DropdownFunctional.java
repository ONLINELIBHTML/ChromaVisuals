package net.developer.chromavisuals.client.gui;

import java.util.*;
import java.util.function.*;
import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.client.gui.components.*;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.TitleScreen;
import org.lwjgl.glfw.GLFW;

/** Reproduces the stationary pointer stealing selection on real client render frames. */
public final class DropdownFunctional implements FabricClientGameTest {
    private ClientGameTestContext ctx;
    private static Object popup() {
        try {
            var field=Dropdown.class.getDeclaredField("open");
            field.setAccessible(true);return field.get(null);
        } catch(ReflectiveOperationException e) { throw new AssertionError(e); }
    }
    private static int n(String name) { return (int)read(popup(),name); }
    private static int selected() { return (int)read(popup(),"highlight"); }
    private static int options() { return ((String[])read(popup(),"options")).length; }
    @SuppressWarnings("unchecked")
    private static List<Category> tabs() { return (List<Category>)read(menu(),"categories"); }
    private void open() {
        clickFixed(e->e.getClass().getSimpleName().equals("CategoryPicker"));
        ctx.waitTicks(10);
        require(ctx.computeOnClient(mc->Dropdown.isOpen() && options()>n("visibleRows")),"compact multi-row popup not open");
    }
    private void key(int key, int expected) {
        ctx.getInput().pressKey(key);ctx.waitTicks(7);
        int now=ctx.computeOnClient(mc->selected());
        require(now==expected,"key "+key+" expected "+expected+" got "+now);
        require(ctx.computeOnClient(mc->selected()>=n("scroll") && selected()<n("scroll")+n("visibleRows")),
            "keyboard highlight not visible");
    }
    private Position rowPos(int row) {
        return ctx.computeOnClient(mc->pixel(menu(), new XY(n("x")+n("w")/2, n("y")+3+row*16+8)));
    }
    private void hover(int row) {
        move(rowPos(row));ctx.waitTicks(6);
        require(ctx.computeOnClient(mc->selected()==n("scroll")+row),"hover did not select pointer row");
    }
    @Override public void runTest(ClientGameTestContext context) {
        ctx=context;ctx.waitForScreen(TitleScreen.class);
        ctx.getInput().resizeWindow(1280,720);ctx.waitTicks(5);
        try(TestSingleplayerContext world=ctx.worldBuilder().create()) {
            world.getClientLevel().waitForChunksRender();
            ctx.waitFor(mc->mc.screen==null && mc.player!=null,200);
            ctx.runOnClient(mc->{ModConfig.descriptionsRussian=false; ModConfig.menuSize=0; ModConfig.menuUiScale=.7f; ModConfig.dock=0; ModConfig.currentTab=Category.VISUALS.ordinal();});
            ctx.getInput().pressKey(GLFW.GLFW_KEY_J);ctx.waitForScreen(MyModMenuScreen.class);ctx.waitTicks(8);
            open();hover(2);
            int initial=ctx.computeOnClient(mc->selected());
            int count=ctx.computeOnClient(mc->options());
            int visible=ctx.computeOnClient(mc->n("visibleRows"));
            int original=ctx.computeOnClient(mc->ModConfig.currentTab);
            // A frame runs while cursor remains on row 2. The old render code resets highlight.
            key(GLFW.GLFW_KEY_DOWN,initial+1);key(GLFW.GLFW_KEY_UP,initial);
            key(GLFW.GLFW_KEY_HOME,0);key(GLFW.GLFW_KEY_END,count-1);
            key(GLFW.GLFW_KEY_PAGE_UP,Math.max(0,count-1-visible));
            key(GLFW.GLFW_KEY_PAGE_DOWN,count-1);
            require(ctx.computeOnClient(mc->ModConfig.currentTab==original),"navigation committed before Enter");
            ctx.getInput().pressKey(GLFW.GLFW_KEY_ENTER);ctx.waitTicks(6);
            require(ctx.computeOnClient(mc->!Dropdown.isOpen() && ModConfig.currentTab==tabs().getLast().ordinal()),"Enter did not choose keyboard selection");
            System.out.println("CV_DROPDOWN_KEYBOARD_PASS options="+count);
            open();key(GLFW.GLFW_KEY_HOME,0);
            int saved=ctx.computeOnClient(mc->ModConfig.currentTab);
            // Mouse motion resumes hover; wheel scroll updates it without mouse motion.
            hover(2);int oldScroll=ctx.computeOnClient(mc->n("scroll"));
            ctx.getInput().scroll(-1);ctx.waitTicks(4);
            require(ctx.computeOnClient(mc->n("scroll")==oldScroll+1 && selected()==n("scroll")+2),"wheel left stale mouse highlight");
            key(GLFW.GLFW_KEY_DOWN,oldScroll+4);
            // Move to a different visible row. Verify that the keyboard has not permanently locked mouse.
            hover(4);
            int clicked=ctx.computeOnClient(mc->tabs().get(selected()).ordinal());
            click(rowPos(4));ctx.waitTicks(4);
            require(ctx.computeOnClient(mc->!Dropdown.isOpen() && ModConfig.currentTab==clicked),"mouse click did not apply row");
            System.out.println("CV_DROPDOWN_MOUSE_PASS");
            open();key(GLFW.GLFW_KEY_HOME,0);
            ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);ctx.waitTicks(6);
            require(ctx.computeOnClient(mc->!Dropdown.isOpen() && ModConfig.currentTab==clicked && mc.screen instanceof MyModMenuScreen),"Escape did not preserve tab");
            System.out.println("CV_DROPDOWN_ESCAPE_PASS");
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
