package net.developer.chromavisuals.client.gui;

import java.util.*;
import java.util.function.*;
import java.nio.file.*;
import java.util.concurrent.atomic.AtomicBoolean;
import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.Translations;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.friends.SocialClient;
import net.developer.chromavisuals.client.gui.components.*;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import org.lwjgl.glfw.GLFW;

public final class MenuReadabilityFunctional implements FabricClientGameTest {
    private ClientGameTestContext ctx;
    private void shot(String name) {
        AtomicBoolean done=new AtomicBoolean();
        ctx.waitTicks(4);
        ctx.runOnClient(mc->Screenshot.takeScreenshot(mc.getMainRenderTarget(),image->{
            try(image){Path out=Path.of("menu-readability-proof").toAbsolutePath(); Files.createDirectories(out);image.writeToFile(out.resolve(name+".png"));done.set(true);}
            catch(Exception e){throw new AssertionError(e);}
        }));
        ctx.waitFor(mc->done.get(),100);
    }
    private String hoverScrolled(Predicate<UiElement> target) {
        reveal(target,MenuReadabilityFunctional::center,false);
        UiElement e=ctx.computeOnClient(mc->find(items(menu()),target));
        ctx.waitFor(mc->e.tooltipText()!=null,150);
        return ctx.computeOnClient(mc->e.tooltipText());
    }
    private String hoverFixed(Predicate<UiElement> target) {
        UiElement e=ctx.computeOnClient(mc->find(menu().fixed,target));
        move(ctx.computeOnClient(mc->pixel(menu(),center(e))));
        ctx.waitFor(mc->e.tooltipText()!=null,150);
        return ctx.computeOnClient(mc->e.tooltipText());
    }
    private boolean clipped(UiElement e){return read(e,"clippedText")!=null;}
    private void enterScrolledField(Predicate<UiElement> target,String val) {
        clickScrolled(target,MenuReadabilityFunctional::center);
        String old=ctx.computeOnClient(mc->((TextField)find(items(menu()),target)).value());
        if(!old.isEmpty()) {
            ctx.getInput().pressKey(GLFW.GLFW_KEY_END);
            for(int i=0;i<old.length();i++)ctx.getInput().pressKey(GLFW.GLFW_KEY_BACKSPACE);
        }
        ctx.getInput().typeChars(val);ctx.waitTicks(5);
        require(ctx.computeOnClient(mc->val.equals(((TextField)find(items(menu()),target)).value())),"relay fixture was not edited");
    }
    private void checkFooter(String connect,String expected,String screenshot) {
        clickScrolled(e->button(e,connect),MenuReadabilityFunctional::center);
        require(ctx.computeOnClient(mc->!SocialClient.enabled() && expected.equals(read(menu(),"notice"))),"validation did not run locally");
        String tip=hoverFixed(e->e.getClass().getSimpleName().equals("StatusFooter"));
        require(expected.equals(tip),"truncated feedback did not expose full localized guidance: "+tip);
        shot(screenshot);
    }
    @Override public void runTest(ClientGameTestContext context) {
        ctx=context;ctx.waitForScreen(TitleScreen.class);
        ctx.getInput().resizeWindow(854,480);ctx.waitTicks(5);
        try(TestSingleplayerContext world=ctx.worldBuilder().create()){
            world.getClientLevel().waitForChunksRender();
            ctx.waitFor(mc->mc.screen==null && mc.player!=null,200);
            ctx.runOnClient(mc->{ModConfig.descriptionsRussian=false;ModConfig.menuSize=3;ModConfig.menuUiScale=1;ModConfig.dock=0;ModConfig.currentTab=Category.SETTINGS.ordinal();});
            ctx.getInput().pressKey(GLFW.GLFW_KEY_J);
            ctx.waitForScreen(MyModMenuScreen.class);ctx.waitTicks(8);
            Predicate<UiElement> menuSize=e->e instanceof Widgets.ModeRow && "Menu size".equals(read(e,"name"));
            String tip=hoverScrolled(menuSize);
            boolean clippedMode=ctx.computeOnClient(mc->clipped(find(items(menu()),menuSize)));
            require(tip.contains("Compact keeps the menu small"),"original setting help lost");
            if(clippedMode) require(tip.contains("Menu size") && tip.contains("Game GUI scale"),"full name/value/help not accessible: "+tip);
            shot("compact-mode");
            clickScrolled(menuSize,e->new XY((int)read(e,"boxX")+5,e.y+e.h/2));
            ctx.waitFor(mc->Dropdown.isOpen(),100);
            ctx.getInput().pressKey(GLFW.GLFW_KEY_HOME);
            ctx.getInput().pressKey(GLFW.GLFW_KEY_ENTER);ctx.waitTicks(8);
            require(ctx.computeOnClient(mc->ModConfig.menuSize==0),"mode setting did not change");
            ctx.getInput().resizeWindow(1280,720);ctx.waitTicks(8);
            String fullTip=hoverScrolled(menuSize);
            require(fullTip.contains("Compact keeps the menu small") && !fullTip.startsWith("Menu size  ·  Game GUI scale"),"stale value or original help lost: "+fullTip);
            System.out.println("CV_READABILITY_MODE_PASS clipped="+clippedMode);
            clickFixed(e->e==read(menu(),"search"));ctx.getInput().typeChars("Friends");ctx.waitTicks(5);
            clickScrolled(e->e instanceof Widgets.ModuleCard && ((net.developer.chromavisuals.api.module.Module)read(e,"module")).name().equals("Friends"),
                    e->new XY(e.x+e.w-16,e.y+e.h/2));
            ctx.runOnClient(mc->{ModConfig.menuUiScale=.7f;menu().requestRebuild();});ctx.waitTicks(6);
            clickScrolled(e->button(e,"Chroma Social"),MenuReadabilityFunctional::center);
            ctx.waitForScreen(SocialScreen.class);
            ctx.getInput().resizeWindow(640,480);ctx.waitTicks(8);
            require(ctx.computeOnClient(mc->!SocialClient.enabled()),"unexpected live social connection");
            clickScrolled(e->button(e,"Advanced settings"),MenuReadabilityFunctional::center);
            enterScrolledField(e->e instanceof TextField,"invalid");
            checkFooter("Connect to Chroma Social","Current nickname or service is unavailable. Check advanced settings.","social-validation-en");
            ctx.runOnClient(mc->{ModConfig.descriptionsRussian=true;menu().requestRebuild();});ctx.waitTicks(8);
            checkFooter("Подключиться к Chroma Social","Игровой ник или сервис недоступен. Проверь дополнительные настройки.","social-validation-ru");
            System.out.println("CV_READABILITY_SOCIAL_PASS");
            // Native widget render test: tight action retains authored help and updates a dynamic label.
            ctx.runOnClient(mc->mc.setScreen(new ButtonFixture()));ctx.waitTicks(8);
            String localized=ctx.computeOnClient(mc->Translations.uiDraw("Save / load a settings profile"));
            String custom="Exact help must survive in both layouts";
            String clipped=hoverFixed(e->e instanceof Widgets.Button && e.w==64);
            require(clipped.contains(localized) && clipped.contains(custom),"button label or authored tooltip lost: "+clipped);
            String wide=hoverFixed(e->e instanceof Widgets.Button && e.w>64);
            require(wide.equals(custom),"unclipped button acquired unnecessary repeated label: "+wide);
            clickFixed(e->e instanceof Widgets.Button && e.w==64);ctx.waitTicks(8);
            require(ctx.computeOnClient(mc->((ButtonFixture)mc.screen).clicked),"hover help blocked the normal click action");
            String updated=hoverFixed(e->e instanceof Widgets.Button && e.w==64);
            require(updated.equals(custom),"old clipped label persisted after changing button label: "+updated);
            System.out.println("CV_READABILITY_BUTTON_PASS");
        }
    }
    private static final class ButtonFixture extends MenuScreenBase {
        boolean clicked;
        Widgets.Button tight;
        ButtonFixture(){super("QA");}
        protected int preferredWidth(){return 280;}
        protected int preferredHeight(){return 190;}
        protected void build(){
            tight=new Widgets.Button("Save / load a settings profile",Widgets.Button.PRIMARY,()->{clicked=true;tight.setLabel("OK");});
            tight.tooltip("Exact help must survive in both layouts");
            addFixed(tight,winX+12,winY+45,64,23);
            addFixed(new Widgets.Button("Save / load a settings profile",Widgets.Button.PRIMARY,()->{})
                    .tooltip("Exact help must survive in both layouts"),winX+12,winY+75,winW-24,23);
            scroll.setBounds(winX+12,winY+110,winW-24,40);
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
