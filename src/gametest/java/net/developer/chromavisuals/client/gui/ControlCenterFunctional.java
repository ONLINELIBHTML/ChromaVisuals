package net.developer.chromavisuals.client.gui;

import java.util.*;
import java.util.function.*;
import java.nio.file.*;
import java.util.concurrent.atomic.AtomicBoolean;
import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.ModuleManager;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ModeSetting;
import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.client.gui.components.*;
import net.developer.chromavisuals.friends.SocialClient;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import org.lwjgl.glfw.GLFW;

/** Read-only observations through real UI clicks, key events and two actual window scales. */
public final class ControlCenterFunctional implements FabricClientGameTest {
    private ClientGameTestContext ctx;
    private static final String[] AFFECTED={"Neon Studio","Aura","Trails","Impact Sparks","Ground Aura","Ambient Mist","Glow Effects"};
    private static Module module(String name) {
        return ModuleManager.all().stream().filter(m->m.name().equals(name)).findFirst().orElseThrow(()->new AssertionError(name));
    }
    private static BooleanSetting flag(Module m,String name) {
        return (BooleanSetting)m.settings().stream().filter(s->s.name().equals(name)).findFirst().orElseThrow();
    }
    private static int mode(Module m,String name) {
        return ((ModeSetting)m.settings().stream().filter(s->s.name().equals(name)).findFirst().orElseThrow()).index();
    }
    private static Map<String,Object> affected() {
        var m=new TreeMap<String,Object>();
        var all=(Map<?,?>)LocalProfiles.capture().get("modules");
        for(String name:AFFECTED)m.put(name,all.get(name));
        return m;
    }
    private static int mask() {
        Module neon=module("Neon Studio");
        return (module("Aura").isEnabled()?1:0)
            |(neon.isEnabled()&&flag(neon,"Jump Halo").get()?2:0)
            |(module("Trails").isEnabled()?4:0)
            |(neon.isEnabled()&&flag(neon,"Impact Sparks").get()?8:0)
            |(module("Ground Aura").isEnabled()?16:0)
            |(module("Ambient Mist").isEnabled()?32:0);
    }
    private void shot(String name) {
        AtomicBoolean done=new AtomicBoolean();
        ctx.waitTicks(4);
        ctx.runOnClient(mc->Screenshot.takeScreenshot(mc.getMainRenderTarget(),image->{
            try(image){Path out=Path.of("control-center-proof").toAbsolutePath(); Files.createDirectories(out);image.writeToFile(out.resolve(name+".png"));done.set(true);}
            catch(Exception e){throw new AssertionError(e);}
        }));
        ctx.waitFor(mc->done.get(),100);
    }
    private static StudioPanel studio(){return (StudioPanel)find(items(menu()),e->e instanceof StudioPanel);}
    private static StudioBoard board(){return (StudioBoard)read(studio(),"board");}
    private static StudioComparison compare(){return (StudioComparison)read(studio(),"comparison");}
    private static int[][] rects(){return (int[][])read(board(),"rect");}
    private void clickStudio(int id){
        clickScrolled(e->e instanceof StudioPanel,e->{
            int[] r=rects()[id];
            return new XY(e.x+r[0]+r[2]/2,e.y+r[1]+r[3]/2);
        });
    }
    private void verifyGeometry(){
        require(ctx.computeOnClient(mc->{
            int[][] rs=rects();
            for(int n=0;n<rs.length;n++){
                int[] r=rs[n];
                if(r[0]<0 || r[1]<0 || r[2]<=0 || r[3]<=0 || r[0]+r[2]>studio().w || r[1]+r[3]>studio().h
                    || board().hit(r[0]+r[2]/2,r[1]+r[3]/2)!=n) return false;
            }return rs.length==StudioBoard.CONTROLS;
        }),"Studio control outside panel, unreachable, or wrong hit box");
    }
    private void studioRound(int preset,String label) {
        verifyGeometry();
        Map<String,Object> before=ctx.computeOnClient(mc->affected());
        clickStudio(preset);
        require(ctx.computeOnClient(mc->compare().draft()==preset && compare().showingDraft() && affected().equals(before)),"preview modified live state");
        clickStudio(17);
        require(ctx.computeOnClient(mc->!compare().showingDraft() && affected().equals(before)),"A/B current changed settings");
        clickStudio(18);
        require(ctx.computeOnClient(mc->compare().showingDraft()),"B preview not selected");
        clickStudio(4);clickStudio(8);
        require(ctx.computeOnClient(mc->affected().equals(before) && compare().draft()==preset),"read-only draft controls changed live state");
        clickStudio(20);
        require(ctx.computeOnClient(mc->compare().draft()<0 && affected().equals(before)),"discard changed live settings");
        clickStudio(preset);clickStudio(19);
        require(ctx.computeOnClient(mc->compare().draft()<0 && mask()==StudioComparison.presetMask(preset)
                && mode(module("Neon Studio"),"Neon Palette")==StudioComparison.presetPalette(preset)
                && !affected().equals(before)),"apply didn't change actual live preset correctly");
        shot("studio-applied-"+label);
        clickStudio(16);
        require(ctx.computeOnClient(mc->affected().equals(before)),"undo did not restore every affected module state/setting");
        boolean aura=ctx.computeOnClient(mc->module("Aura").isEnabled());
        clickStudio(8);
        require(ctx.computeOnClient(mc->module("Aura").isEnabled()!=aura),"Studio individual effect toggle dead");
        clickStudio(16);
        require(ctx.computeOnClient(mc->affected().equals(before)),"individual toggle undo not exact");
        boolean still=ctx.computeOnClient(mc->ModConfig.studioStillPreview);
        clickStudio(21);
        require(ctx.computeOnClient(mc->ModConfig.studioStillPreview!=still && affected().equals(before)),"preview animation switch affected world settings");
        clickStudio(21);
        require(ctx.computeOnClient(mc->ModConfig.studioStillPreview==still),"preview animation switch not reversible");
        System.out.println("CV_CENTER_STUDIO_PASS "+label+" width="+ctx.computeOnClient(mc->studio().w)+" ui="+ctx.computeOnClient(mc->menu().ui));
    }
    @SuppressWarnings("unchecked")
    private static List<Category> tabs(){return (List<Category>)read(menu(),"categories");}
    private void tab(Category target){
        boolean compact=ctx.computeOnClient(mc->(boolean)read(menu(),"compactNavigation"));
        if(compact){
            clickFixed(e->e.getClass().getSimpleName().equals("CategoryPicker"));
            ctx.waitFor(mc->Dropdown.isOpen(),100);
            int index=ctx.computeOnClient(mc->tabs().indexOf(target));
            require(index>=0,"missing category "+target);
            ctx.getInput().pressKey(GLFW.GLFW_KEY_HOME);
            for(int i=0;i<index;i++)ctx.getInput().pressKey(GLFW.GLFW_KEY_DOWN);
            ctx.getInput().pressKey(GLFW.GLFW_KEY_ENTER);ctx.waitTicks(5);
        }else clickFixed(e->e.getClass().getSimpleName().equals("TabItem") && tabs().get((int)read(e,"index"))==target);
        require(ctx.computeOnClient(mc->ModConfig.currentTab==target.ordinal() && ((TextField)read(menu(),"search")).value().isEmpty()),"tab navigation failed "+target);
    }
    private static boolean card(UiElement e,String name){return e instanceof Widgets.ModuleCard && ((Module)read(e,"module")).name().equals(name);}
    private void hudRound(){
        clickFixed(e->e==read(menu(),"search"));ctx.getInput().typeChars("Keystrokes");ctx.waitTicks(5);
        String name="Keystrokes";
        String cardName=ctx.computeOnClient(mc->module(name).menuGroup()==null?name:module(name).menuGroup().name());
        require("Keystrokes & CPS".equals(cardName),"expected grouped HUD search fixture");
        boolean prior=ctx.computeOnClient(mc->module(name).isEnabled());
        if(!prior) clickScrolled(e->card(e,cardName),e->new XY(e.x+10,e.y+e.h/2));
        require(ctx.computeOnClient(mc->module(name).isEnabled()),"HUD card didn't toggle real module");
        clickScrolled(e->card(e,cardName),e->new XY(e.x+e.w-35,e.y+e.h/2));
        require(ctx.computeOnClient(mc->ModConfig.favorites.contains(cardName)),"star didn't pin module");
        tab(Category.FAVORITES);
        require(ctx.computeOnClient(mc->items(menu()).stream().anyMatch(e->card(e,cardName))),"pinned HUD card missing");
        clickScrolled(e->card(e,cardName),e->new XY(e.x+e.w-35,e.y+e.h/2));
        require(ctx.computeOnClient(mc->!ModConfig.favorites.contains(cardName) && items(menu()).stream().noneMatch(e->card(e,cardName))),"unpin did not clear Favorite");
        tab(Category.ACTIVE);
        require(ctx.computeOnClient(mc->items(menu()).stream().anyMatch(e->card(e,cardName))),"enabled HUD missing in Active");
        clickScrolled(e->card(e,cardName),e->new XY(e.x+10,e.y+e.h/2));
        require(ctx.computeOnClient(mc->!module(name).isEnabled() && items(menu()).stream().noneMatch(e->card(e,cardName))),"Active card not disabled/refreshed");
        if(prior){tab(Category.HUD);clickScrolled(e->card(e,cardName),e->new XY(e.x+10,e.y+e.h/2));}
        System.out.println("CV_CENTER_HUD_SEARCH_PASS");
    }
    private void selectMode(String name,int choice){
        Predicate<UiElement> row=e->e instanceof Widgets.ModeRow && name.equals(read(e,"name"));
        reveal(row,ControlCenterFunctional::center,false);ctx.waitTicks(4);
        boolean segmented=ctx.computeOnClient(mc->read(find(items(menu()),row),"segX")!=null);
        if(segmented)clickScrolled(row,e->new XY(((int[])read(e,"segX"))[choice]+((int[])read(e,"segW"))[choice]/2,e.y+e.h/2));
        else{
            clickScrolled(row,e->new XY((int)read(e,"boxX")+5,e.y+e.h/2));
            ctx.waitFor(mc->Dropdown.isOpen(),100);
            ctx.getInput().pressKey(GLFW.GLFW_KEY_HOME);
            for(int i=0;i<choice;i++)ctx.getInput().pressKey(GLFW.GLFW_KEY_DOWN);
            ctx.getInput().pressKey(GLFW.GLFW_KEY_ENTER);ctx.waitTicks(8);
        }
    }
    private void settingsRound(){
        tab(Category.SETTINGS);
        boolean before=ctx.computeOnClient(mc->ModConfig.hudEnabled);
        int original=ctx.computeOnClient(mc->ModConfig.hudStyle);
        Map<String,Object> mods=ctx.computeOnClient(mc->affected());
        clickScrolled(e->e instanceof Widgets.ToggleRow && "Show HUD".equals(read(e,"name")),ControlCenterFunctional::center);
        require(ctx.computeOnClient(mc->ModConfig.hudEnabled!=before),"Show HUD setting dead");
        clickScrolled(e->e instanceof Widgets.ToggleRow && "Show HUD".equals(read(e,"name")),ControlCenterFunctional::center);
        require(ctx.computeOnClient(mc->ModConfig.hudEnabled==before && affected().equals(mods)),"HUD toggle corrupted other module state");
        int desired=(original+1)%3;
        selectMode("HUD style",desired);require(ctx.computeOnClient(mc->ModConfig.hudStyle==desired),"HUD style not applied");
        selectMode("HUD style",original);require(ctx.computeOnClient(mc->ModConfig.hudStyle==original),"HUD style did not restore");
        selectMode("Menu size",3);require(ctx.computeOnClient(mc->ModConfig.menuSize==3),"menu scale setting dead");
        clickFixed(e->e==read(menu(),"languageButton"));
        require(ctx.computeOnClient(mc->ModConfig.descriptionsRussian && ModConfig.currentTab==Category.SETTINGS.ordinal()),"RU language switch did not stay on current tab");
        ctx.getInput().resizeWindow(854,480);ctx.waitTicks(8);
        require(ctx.computeOnClient(mc->(boolean)read(menu(),"compactNavigation")),"second window did not exercise compact navigation");
        shot("settings-ru");
        System.out.println("CV_CENTER_SETTINGS_PASS");
    }
    @Override public void runTest(ClientGameTestContext context) {
        ctx=context;ctx.waitForScreen(TitleScreen.class);
        ctx.getInput().resizeWindow(1280,720);ctx.waitTicks(5);
        try(TestSingleplayerContext world=ctx.worldBuilder().create()){
            world.getClientLevel().waitForChunksRender();
            ctx.waitFor(mc->mc.screen==null && mc.player!=null,200);
            require(ctx.computeOnClient(mc->!SocialClient.enabled() && ModConfig.currentTab==Category.STUDIO.ordinal()
                && ModConfig.favorites.isEmpty() && !ModConfig.descriptionsRussian),"clean startup defaults missing");
            ctx.getInput().pressKey(GLFW.GLFW_KEY_J);ctx.waitForScreen(MyModMenuScreen.class);ctx.waitTicks(8);
            require(ctx.computeOnClient(mc->studio()!=null),"fresh menu did not route to Studio");
            shot("onboarding");
            studioRound(2,"en");
            // Save and clear the local Solo scene using actual Studio buttons.
            require(ctx.computeOnClient(mc->ModConfig.sceneCodes[StudioPanel.slot()]==null),"test profile not fresh");
            clickScrolled(e->button(e,"Save for this slot"),ControlCenterFunctional::center);
            require(ctx.computeOnClient(mc->Objects.equals(ModConfig.sceneCodes[StudioPanel.slot()],StudioPanel.code())),"saved scene not exact live state");
            clickScrolled(e->button(e,"Clear slot"),ControlCenterFunctional::center);
            require(ctx.computeOnClient(mc->ModConfig.sceneCodes[StudioPanel.slot()]==null),"scene reset failed");
            System.out.println("CV_CENTER_SCENE_RESET_PASS");
            hudRound();settingsRound();
            tab(Category.STUDIO);
            studioRound(0,"ru");
            clickStudio(15);
            require(ctx.computeOnClient(mc->ModConfig.currentTab==Category.EFFECTS.ordinal() && items(menu()).stream().anyMatch(e->e instanceof Widgets.ModuleCard)),"all effects navigation dead");
            ctx.getInput().pressKey(GLFW.GLFW_KEY_J);ctx.waitFor(mc->mc.screen==null,100);
            System.out.println("CV_CENTER_ONBOARDING_PASS");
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
