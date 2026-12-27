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
public final class FriendsWindowFunctional implements FabricClientGameTest {
    private static final boolean CANDIDATE="after".equals(System.getenv("CV_VARIANT"));
    private static final String KEY="window:friends:relative";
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
    private void oldCenter(Box b){
        check(Math.abs(b.x-(b.sw-b.w)/2)<=1&&Math.abs(b.y-(b.sh-b.h)/2)<=1,"not centered "+b);
    }
    private void drag(int tx,int ty) {
        Box b=bounds(); int grab=b.w/2;
        move(b.x+grab,b.y+14); ctx.getInput().holdMouse(0);ctx.waitTicks(3);
        move((b.x+tx)/2+grab,(b.y+ty)/2+14);ctx.waitTicks(3);
        move(tx+grab,ty+14);ctx.waitTicks(4);ctx.getInput().releaseMouse(0);ctx.waitTicks(4);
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
    @Override public void runTest(ClientGameTestContext c){
        ctx=c;ctx.waitForScreen(TitleScreen.class);ctx.getInput().resizeWindow(1280,720);ctx.waitTicks(5);
        try(TestSingleplayerContext world=ctx.worldBuilder().create()){
            world.getClientLevel().waitForChunksRender();
            ctx.waitFor(mc->mc.screen==null&&mc.player!=null,200);
            ctx.runOnClient(mc->{ModConfig.descriptionsRussian=false;ModConfig.menuSize=0;ModConfig.menuUiScale=1;ModConfig.menuTheme=0;ModConfig.dock=0;
                check(!SocialClient.enabled(),"Social must remain offline throughout");});
            ctx.getInput().pressKey(GLFW.GLFW_KEY_J);ctx.waitForScreen(MyModMenuScreen.class);ctx.waitTicks(9);
            fixed(e->e==read(screen(),"search"));ctx.getInput().typeChars("Friends");ctx.waitTicks(5);
            scrolled(e->e instanceof Widgets.ModuleCard&&((net.developer.chromavisuals.api.module.Module)read(e,"module")).name().equals("Friends"),1);
            scrolled(e->button(e,"Manage friends"),0);ctx.waitForScreen(FriendsScreen.class);ctx.waitTicks(8);
            Box start=bounds();oldCenter(start);check(start.fits(),"default layout");
            fixed(e->e instanceof Widgets.ToggleRow);check(ctx.computeOnClient(mc->FriendsHudModule.INSTANCE.showOffline.get()),"show offline not enabled");
            fixed(e->e instanceof TextField);ctx.getInput().typeChars("MiraPixel");ctx.waitTicks(4);fixed(e->button(e,"Add friend"));
            check(ctx.computeOnClient(mc->Friends.book().size()==1),"local fixture add failed");
            fixed(e->e instanceof TextField);ctx.getInput().typeChars("PixelTea");ctx.waitTicks(4);
            shot("01-local-en-center");drag(10,6);Box moved=bounds();
            System.out.printf("CV_WINDOW_DRAG variant=%s before=%s after=%s%n",System.getenv("CV_VARIANT"),start,moved);
            if(CANDIDATE){check(Math.abs(moved.x-10)<=1&&Math.abs(moved.y-6)<=1&&moved.fits(),"bad moved bounds "+moved);}
            else check(start.equals(moved),"base unexpectedly draggable");
            check(ctx.computeOnClient(mc->((TextField)read(screen(),"input")).value().equals("PixelTea")),"draft lost after drag");
            shot("02-local-en-drag");fixed(e->button(e,"Add friend"));
            check(ctx.computeOnClient(mc->Friends.book().size()==2),"moved button did not add");
            fixed(e->e instanceof Widgets.IconButton&&read(e,"icon")==Widgets.Icon.BACK);
            ctx.waitForScreen(MyModMenuScreen.class);ctx.waitTicks(4);
            if(CANDIDATE){
                // Clear the in-memory anchor, then load only what normal removal saved.
                ctx.runOnClient(mc->{var path=FabricLoader.getInstance().getConfigDir().resolve("chromavisuals/hud_layout.json");
                    try{check(Files.readString(path).contains(KEY),"no persisted window anchor");}catch(Exception e){throw new AssertionError(e);}
                    HudLayout.set(KEY,5000,5000);HudLayout.load();});
            }
            scrolled(e->button(e,"Manage friends"),0);ctx.waitForScreen(FriendsScreen.class);ctx.waitTicks(6);
            check(bounds().equals(moved),"reload did not restore position");ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
            ctx.waitForScreen(MyModMenuScreen.class);ctx.waitTicks(5);
            ctx.runOnClient(mc->ModConfig.descriptionsRussian=true);
            scrolled(e->button(e,"Chroma Social"),0);ctx.waitForScreen(SocialScreen.class);ctx.waitTicks(8);
            if(CANDIDATE)check(bounds().x<bounds().sw/8&&bounds().y<bounds().sh/8,"not shared with Social");
            else oldCenter(bounds());
            ctx.getInput().resizeWindow(640,480);ctx.waitTicks(10);Box small=bounds();check(small.fits(),"640x480 out of bounds "+small);
            shot("03-social-ru-small");drag(small.sw-small.w+16,small.sh-small.h+16);Box edge=bounds();
            if(CANDIDATE)check(edge.fits()&&Math.abs(edge.sw-edge.x-edge.w-4)<=1&&Math.abs(edge.sh-edge.y-edge.h-4)<=1,"edge clamp "+edge);
            else check(edge.equals(small),"base changed on resize drag");
            shot("04-social-ru-edge");
            click(edge.x+edge.w/2,edge.y+14,1);oldCenter(bounds());
            check(!SocialClient.enabled(),"title click triggered opt-in");
            fixed(e->e instanceof Widgets.IconButton&&read(e,"icon")==Widgets.Icon.BACK);ctx.waitForScreen(MyModMenuScreen.class);ctx.waitTicks(4);
            scrolled(e->button(e,"Manage friends"),0);ctx.waitForScreen(FriendsScreen.class);ctx.waitTicks(4);oldCenter(bounds());
            shot("05-local-ru-reset");check(ctx.computeOnClient(mc->Friends.book().size()==2),"local records changed by gestures");
            System.out.println("CV_FRIENDS_WINDOWS_PASS "+System.getenv("CV_VARIANT")+" J search Friends settings Manage/Social, actual mouse drag, EN and RU, 1280x720 + 640x480");
        }
    }
}
