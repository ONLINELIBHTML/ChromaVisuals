package net.developer.chromavisuals.client.gui;

import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Predicate;
import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.client.gui.components.*;
import net.developer.chromavisuals.config.HudLayout;
import net.developer.chromavisuals.friends.Friends;
import net.developer.chromavisuals.friends.SocialClient;
import net.developer.chromavisuals.module.hud.FriendsHudModule;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.*;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import org.lwjgl.glfw.GLFW;

/** Same clicks against the exact base and candidate; no account or public relay is involved. */
public final class JournalUiProof implements FabricClientGameTest {
    
    
    private ClientGameTestContext ctx;
    private record XY(int x,int y){}
    private record Pixel(double x,double y){}
    private record Box(int x,int y,int w,int h,int sw,int sh){
        boolean fits(){return x>=0&&y>=0&&x+w<=sw&&y+h<=sh;}
    }
    private static Object read(Object o,String field){
        for(Class<?> c=o.getClass();c!=null;c=c.getSuperclass()){
            try{var f=c.getDeclaredField(field);f.setAccessible(true);return f.get(o);}
            catch(NoSuchFieldException ignored){}catch(Exception e){throw new AssertionError(e);}
        }
        throw new AssertionError(field);
    }
    private static void check(boolean v,String why){if(!v)throw new AssertionError(why);}
    private static MenuScreenBase screen(){return (MenuScreenBase)Minecraft.getInstance().screen;}
    @SuppressWarnings("unchecked") private static List<UiElement> items(){return (List<UiElement>)read(screen().scroll,"items");}
    private static boolean button(UiElement e,String name){return e instanceof Widgets.Button&&name.equals(read(e,"label"));}
    private static Pixel pixel(int x,int y){
        var s=screen();var w=Minecraft.getInstance().getWindow();
        return new Pixel(x*s.ui*w.getWidth()/w.getGuiScaledWidth(),y*s.ui*w.getHeight()/w.getGuiScaledHeight());
    }
    private static XY center(UiElement e){return new XY(e.x+e.w/2,e.y+e.h/2);}
    private Box bounds(){return ctx.computeOnClient(mc->{var s=screen();return new Box(s.winX,s.winY,s.winW,s.winH,s.width,s.height);});}
    private void move(int x,int y){var p=ctx.computeOnClient(mc->pixel(x,y));ctx.getInput().setCursorPos(p.x,p.y);}
    private void click(int x,int y,int button){move(x,y);ctx.getInput().pressMouse(button);ctx.waitTicks(5);}
    private void fixed(Predicate<UiElement> pred){
        XY p=ctx.computeOnClient(mc->{var e=screen().fixed.stream().filter(pred).findFirst().orElseThrow();
            check(e.enabled&&e.visible,"fixed disabled");return center(e);});
        click(p.x,p.y,0);
    }
    private void scrolled(Predicate<UiElement> pred,int btn) {
        for(int i=0;i<20;i++){
            int[] at=ctx.computeOnClient(mc->{var s=screen();var e=items().stream().filter(pred).findFirst().orElseThrow();
                XY p=center(e);int mid=s.scroll.y+s.scroll.h/2;
                if(s.scroll.contains(p.x,p.y)&&p.y>s.scroll.y+1&&p.y<s.scroll.y+s.scroll.h-1)return new int[]{p.x,p.y,0};
                return new int[]{s.scroll.x+s.scroll.w/2,mid,mid-p.y};});
            if(at[2]==0){click(at[0],at[1],btn);return;}
            move(at[0],at[1]);ctx.getInput().scroll(at[2]/34d);ctx.waitTicks(8);
        }
        throw new AssertionError("cannot reveal target");
    }
    private void shot(String name){
        ctx.getInput().setCursorPos(1,1);ctx.waitTicks(12);
        AtomicBoolean done=new AtomicBoolean();
        ctx.runOnClient(mc->{var s=screen();var a=pixel(s.winX,s.winY);var b=pixel(s.winX+s.winW,s.winY+s.winH);
            System.out.printf("CV_WINDOW_RECT %s %d %d %d %d%n",name,(int)a.x,(int)a.y,(int)b.x,(int)b.y);
            Screenshot.takeScreenshot(mc.getMainRenderTarget(),im->{try(im){
                Path d=Path.of(System.getenv("CV_PROOF"));Files.createDirectories(d);im.writeToFile(d.resolve(name+".png"));done.set(true);
            }catch(Exception e){throw new AssertionError(e);}});
        });ctx.waitFor(mc->done.get(),100);
    }

    private void verifyOffline(String tag) {
        ctx.runOnClient(mc->{
            var s=SocialClient.state();
            check(!SocialClient.enabled() && !SocialClient.shareServer() && s.self()==null && !s.busy() && !s.fresh(),tag+": unexpected social activation");
            check(s.friends().isEmpty()&&s.incoming().isEmpty()&&s.outgoing().isEmpty(),"unexpected social data");
            check(!Files.exists(FabricLoader.getInstance().getGameDir().resolve(".chromavisuals-private/social.json")),"credential write without connect");
            check(ShortcutProbe.CALLS.get()==0,tag+": relay request attempted");
        });
    }
    private void guardCalibration() {
        // Verify this exact test-only mixin is installed, without a valid URL or any network.
        try {
            var m=net.developer.chromavisuals.friends.SocialHttp.class.getDeclaredMethod("exchange",String.class,String.class,String.class,com.google.gson.JsonObject.class);
            m.setAccessible(true);
            m.invoke(null,"",null,"",null);
            throw new AssertionError("missing transport tripwire");
        } catch(java.lang.reflect.InvocationTargetException e) {
            check(e.getCause() instanceof ShortcutProbe.Stop && ShortcutProbe.CALLS.getAndSet(0)==1,"transport guard not active: "+e.getCause());
        } catch(ReflectiveOperationException e) { throw new AssertionError(e); }
    }
    private void geometry(MyModMenuScreen menu, String name, String journal) {
        var bs=menu.fixed.stream().filter(e->e.visible&&e.enabled).toList();
        var fs=bs.stream().filter(e->button(e,name)).toList();check(fs.size()==1,"Friends missing or doubled "+fs.size());
        var journals=bs.stream().filter(e->button(e,journal)).toList();check(journals.size()==1,"Changelog missing or doubled");
        var friend=fs.getFirst(); var notes=journals.getFirst();
        for(var target:List.of(friend,notes)){
            check(target.x>=menu.winX&&target.y>=menu.winY&&target.x+target.w<=menu.winX+menu.winW&&target.y+target.h<=menu.winY+menu.winH,"button outside J");
            for(var other:bs){if(other!=target)check(!(target.x<other.x+other.w&&other.x<target.x+target.w&&target.y<other.y+other.h&&other.y<target.y+target.h),"overlapping J buttons");}
        }
        check(friend.x+friend.w<=notes.x&&friend.y==notes.y,"not immediately before Changelog");
        System.out.printf("CV_SHORTCUT_GEOMETRY %s friend=%d,%d %dx%d journal=%d,%d %dx%d window=%dx%d scale=%.2f%n",name,friend.x,friend.y,friend.w,friend.h,notes.x,notes.y,notes.w,notes.h,menu.winW,menu.winH,(double)menu.ui);
    }
    private void route(String tag, boolean ru) {
        String name=ru?"Друзья":"Friends", journal=ru?"Изменения":"Changelog";
        ctx.getInput().pressKey(GLFW.GLFW_KEY_J);ctx.waitForScreen(MyModMenuScreen.class);ctx.waitTicks(8);
        var menu=ctx.computeOnClient(mc->(MyModMenuScreen)mc.screen);
        ctx.runOnClient(mc->geometry(menu,name,journal));verifyOffline(tag+" before");shot(tag+"-J");
        fixed(e->button(e,name));ctx.waitForScreen(SocialScreen.class);ctx.waitTicks(35);
        verifyOffline(tag+" direct");shot(tag+"-social");
        check(ctx.computeOnClient(mc->items().stream().anyMatch(e->button(e,ru?"Подключиться к Chroma Social":"Connect to Chroma Social"))),"opt-in button missing");
        fixed(e->e instanceof Widgets.IconButton&&read(e,"icon")==Widgets.Icon.BACK);
        ctx.waitFor(mc->mc.screen==menu,80);
        fixed(e->button(e,journal));ctx.waitFor(mc->mc.screen!=null&&mc.screen.getClass().getSimpleName().equals("ChangelogScreen"),80);
        ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);ctx.waitFor(mc->mc.screen==menu,80);
        fixed(e->e==read(screen(),"search"));ctx.getInput().typeChars("Friends");ctx.waitTicks(5);
        scrolled(e->e instanceof Widgets.ModuleCard&&((net.developer.chromavisuals.api.module.Module)read(e,"module")).name().equals("Friends"),1);
        scrolled(e->button(e,"Manage friends"),0);ctx.waitForScreen(FriendsScreen.class);ctx.waitTicks(8);
        check(ctx.computeOnClient(mc->Friends.book().size()==0),"local friends changed");
        ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);ctx.waitFor(mc->mc.screen==menu,80);
        scrolled(e->button(e,"Chroma Social"),0);ctx.waitForScreen(SocialScreen.class);ctx.waitTicks(12);verifyOffline(tag+" legacy");
        ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);ctx.waitFor(mc->mc.screen==menu,80);
        fixed(e->e instanceof Widgets.IconButton&&read(e,"icon")==Widgets.Icon.CLOSE);
        ctx.waitFor(mc->mc.screen==null&&mc.player!=null,100);
        System.out.println("CV_SHORTCUT_PASS "+tag+" J direct+same J+Changelog+legacy local/global+world opt-in remains off, attemptedSocialHttp=0");
    }
    private void checkActualVersions(){
        ctx.runOnClient(mc->{
            var loader=FabricLoader.getInstance();
            String actualLoader=loader.getModContainer("fabricloader").orElseThrow().getMetadata().getVersion().getFriendlyString();
            String api=loader.getModContainer("fabric-api").orElseThrow().getMetadata().getVersion().getFriendlyString();
            String mod=loader.getModContainer("chromavisuals").orElseThrow().getMetadata().getVersion().getFriendlyString();
            String game=loader.getModContainer("minecraft").orElseThrow().getMetadata().getVersion().getFriendlyString();
            check("0.19.5".equals(actualLoader),"wrong loaded loader "+actualLoader);
            check("0.155.5+26.1.2".equals(api),"wrong loaded API "+api);
            check("1.0.0-beta.17-friends.13".equals(mod),"wrong mod version "+mod);
            check("26.1.2".equals(game),"wrong loaded game "+game);
            System.out.printf("CV_MIN_LOADER_VERSIONS loader=%s api=%s mod=%s minecraft=%s java=%s%n",actualLoader,api,mod,game,System.getProperty("java.version"));
        });
    }
    private void titleProof(){
        ctx.waitForScreen(TitleScreen.class);ctx.waitTicks(30);
        var original=ctx.computeOnClient(mc->mc.screen);
        var click=ctx.computeOnClient(mc->{
            var b=mc.screen.children().stream().filter(e->e instanceof net.minecraft.client.gui.components.AbstractWidget)
                .map(e->(net.minecraft.client.gui.components.AbstractWidget)e)
                .filter(e->e.visible&&e.active&&(e.getMessage().getString().startsWith("Read")||e.getMessage().getString().startsWith("Changelog"))).findFirst().orElseThrow(()->new AssertionError("Title release notes absent"));
            var w=mc.getWindow();check(b.getX()<mc.screen.width*.5,"unexpected title panel");
            return new Pixel((b.getX()+b.getWidth()*.5)*w.getWidth()/w.getGuiScaledWidth(),
                (b.getY()+b.getHeight()*.5)*w.getHeight()/w.getGuiScaledHeight());
        });
        ctx.getInput().setCursorPos(click.x,click.y);ctx.getInput().pressMouse(0);
        ctx.waitFor(mc->mc.screen!=null&&mc.screen.getClass().getSimpleName().equals("ChangelogScreen"),80);
        ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);ctx.waitFor(mc->mc.screen==original,80);
        System.out.println("CV_MIN_LOADER_TITLE_PASS native title -> changelog -> same title");
    }
    @Override public void runTest(ClientGameTestContext c) {
        ctx=c;ctx.waitForScreen(TitleScreen.class);checkActualVersions();guardCalibration();
        ctx.runOnClient(mc->{ModConfig.descriptionsRussian=false;ModConfig.menuSize=0;ModConfig.menuUiScale=1;ModConfig.menuTheme=0;ModConfig.dock=0;mc.options.guiScale().set(1);});
        ctx.getInput().resizeWindow(1280,720);ctx.waitTicks(8);titleProof();
        try(TestSingleplayerContext world=ctx.worldBuilder().create()) {
            world.getClientLevel().waitForChunksRender();ctx.waitFor(mc->mc.screen==null&&mc.player!=null,200);
            route("01-en-large",false);
            ctx.runOnClient(mc->{ModConfig.descriptionsRussian=true;mc.options.guiScale().set(2);});
            ctx.getInput().resizeWindow(640,480);ctx.waitTicks(8);route("02-ru-small",true);
        }
        System.out.println("CV_SHORTCUT_NATIVE_PASS both actual sizes and languages; no relay connections");
    }
}
