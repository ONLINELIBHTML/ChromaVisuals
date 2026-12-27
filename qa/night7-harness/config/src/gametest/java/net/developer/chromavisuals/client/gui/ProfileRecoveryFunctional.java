package net.developer.chromavisuals.client.gui;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.*;
import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.client.gui.components.*;
import net.developer.chromavisuals.friends.SocialClient;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import org.lwjgl.glfw.GLFW;

/** QA-only isolated game directory. Local profile fixture is synthetic, no remote accounts. */
public final class ProfileRecoveryFunctional implements FabricClientGameTest {
    private ClientGameTestContext ctx;
    private static final String FILE="QA_Backup_Recovery.json";
    private static final String BROKEN="{\"modConfig\":\"wrong schema\",\"modules\":{}}";
    private static String profile(int red){return "{\"modConfig\":{\"menuAccentR\":"+red+"},\"modules\":{}}";}
    private static int red(Map<String,Object> data){return ((Number)((Map<?,?>)data.get("modConfig")).get("menuAccentR")).intValue();}
    private static void require(boolean yes,String message){if(!yes)throw new AssertionError(message);}

    @Override public void runTest(ClientGameTestContext context){
        ctx=context;ctx.waitForScreen(TitleScreen.class);
        ctx.getInput().resizeWindow(1280,720);ctx.waitTicks(5);
        try(TestSingleplayerContext world=ctx.worldBuilder().create()){
            world.getClientLevel().waitForChunksRender();
            ctx.waitFor(mc->mc.player!=null&&mc.level!=null&&mc.screen==null,300);
            require(ctx.computeOnClient(mc->!SocialClient.enabled()),"fixture must not connect social service");
            checkedProfiles();
        }
    }

    private void write(Path p,String data,OpenOption...options){
        try{Files.writeString(p,data,options);}catch(IOException e){throw new AssertionError("synthetic profile write",e);}
    }
    private String contents(Path p){
        try{return Files.readString(p);}catch(IOException e){throw new AssertionError("synthetic profile read",e);}
    }
    private void checkedProfiles(){
        Path dir=ConfigsScreen.profilesDir(), main=dir.resolve(FILE), backup=dir.resolve(FILE+".bak");
        try{Files.createDirectories(dir);}catch(IOException e){throw new AssertionError(e);}
        // CREATE_NEW deliberately refuses to overwrite an existing file, even in the test folder.
        write(main,BROKEN,StandardOpenOption.CREATE_NEW,StandardOpenOption.WRITE);
        write(backup,profile(45),StandardOpenOption.CREATE_NEW,StandardOpenOption.WRITE);
        try{
            ctx.runOnClient(mc->{ModConfig.descriptionsRussian=false;ModConfig.currentTab=Category.STUDIO.ordinal();
                ModConfig.menuSize=0;ModConfig.menuUiScale=1;ModConfig.dock=0;ModConfig.menuAccentR=117;});
            ctx.getInput().pressKey(GLFW.GLFW_KEY_J);ctx.waitForScreen(MyModMenuScreen.class);ctx.waitTicks(8);
            ctx.waitFor(mc->items(menu()).stream().anyMatch(e->button(e,"Local profiles")&&e.visible&&e.enabled),120);
            clickScrolled(e->button(e,"Local profiles"));ctx.waitForScreen(ConfigsScreen.class);ctx.waitTicks(6);
            ctx.waitFor(mc->items(menu()).stream().anyMatch(e->row(e,FILE)),120);
            clickScrolled(e->row(e,FILE));
            ctx.waitFor(mc->Boolean.TRUE.equals(read(menu(),"previewBackup"))&&Boolean.TRUE.equals(((UiElement)read(menu(),"applyButton")).enabled),120);
            require(ctx.computeOnClient(mc->ModConfig.menuAccentR==117&&read(menu(),"previous")==null),"preview changed active settings");
            require(contents(main).equals(BROKEN)&&contents(backup).equals(profile(45)),"preview mutated saved files");
            shot("profile-backup-preview");
            // An external edit between preview and Apply must be re-previewed rather than silently applied.
            write(backup,profile(64),StandardOpenOption.WRITE,StandardOpenOption.TRUNCATE_EXISTING);
            clickFixed("Apply");
            require(ctx.computeOnClient(mc->ModConfig.menuAccentR==117&&read(menu(),"previous")==null
                    && Boolean.TRUE.equals(read(menu(),"previewBackup"))
                    && String.valueOf(read(menu(),"status")).startsWith("Data changed.")),"stale backup applied without review");
            clickFixed("Apply");
            require(ctx.computeOnClient(mc->ModConfig.menuAccentR==64&&read(menu(),"previous")!=null
                    && String.valueOf(read(menu(),"status")).startsWith("Applied backup:")),"explicit backup apply failed");
            shot("profile-backup-applied");
            clickFixed("Undo");
            require(ctx.computeOnClient(mc->ModConfig.menuAccentR==117&&read(menu(),"previous")==null),"Undo lost previous settings");
            require(contents(main).equals(BROKEN)&&contents(backup).equals(profile(64)),"Apply/Undo rewrote source profiles");
            System.out.println("CV_PROFILE_BACKUP_PREVIEW_PASS: actual menu, stale review, explicit apply and Undo");
            // Explicit overwrite must preserve a valid backup rather than rotating wrong-schema JSON.
            clickFixed("Save");
            require(ctx.computeOnClient(mc->String.valueOf(read(menu(),"status")).startsWith("Profile exists.")),"overwrite not confirmed");
            require(contents(main).equals(BROKEN)&&contents(backup).equals(profile(64)),"first Save mutated profile");
            clickFixed("Overwrite?");
            ctx.waitFor(mc->!Boolean.TRUE.equals(read(menu(),"previewBackup"))&&String.valueOf(read(menu(),"status")).startsWith("Saved:"),120);
            try{require(red(LocalProfiles.read(main))==117,"saved main not valid/current");}
            catch(IOException e){throw new AssertionError("saved profile unreadable",e);}
            require(contents(backup).equals(profile(64)),"last usable backup overwritten by corrupt main");
            System.out.println("CV_PROFILE_BACKUP_OVERWRITE_PASS: explicit confirmation and intact last usable backup");
            ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);ctx.waitForScreen(MyModMenuScreen.class);
            ctx.getInput().pressKey(GLFW.GLFW_KEY_J);ctx.waitFor(mc->mc.screen==null,100);
            require(ctx.computeOnClient(mc->!SocialClient.enabled()),"local config fixture connected to relay");
        }finally{
            try{Files.deleteIfExists(main);Files.deleteIfExists(backup);}catch(IOException e){throw new AssertionError("fixture cleanup",e);}
        }
    }
    private void shot(String name){
        String output=System.getenv("CV_CONFIG_QA");
        if(output==null||output.isBlank())return;
        Path dir=Path.of(output);AtomicBoolean done=new AtomicBoolean();
        ctx.waitTicks(3);
        ctx.runOnClient(mc->Screenshot.takeScreenshot(mc.getMainRenderTarget(),image->{
            try(image){Files.createDirectories(dir);image.writeToFile(dir.resolve(name+".png"));done.set(true);}
            catch(Exception e){throw new AssertionError(e);}
        }));
        ctx.waitFor(mc->done.get(),100);
    }
    private static MenuScreenBase menu(){
        var s=Minecraft.getInstance().screen;require(s instanceof MenuScreenBase,"expected Chroma menu");
        return (MenuScreenBase)s;
    }
    private static boolean row(UiElement e,String name){return e.getClass().getSimpleName().equals("ProfileRow")&&name.equals(read(e,"fileName"));}
    private static boolean button(UiElement e,String name){return e instanceof Widgets.Button && name.equals(read(e,"label"));}
    @SuppressWarnings("unchecked")
    private static List<UiElement> items(MenuScreenBase s){return (List<UiElement>)read(s.scroll,"items");}
    private static UiElement find(List<UiElement> rows,Predicate<UiElement> match){return rows.stream().filter(match).findFirst().orElseThrow(()->new AssertionError("UI target missing"));}
    private record XY(int x,int y){}
    private record Position(double x,double y){}
    private static XY center(UiElement e){return new XY(e.x+e.w/2,e.y+e.h/2);}
    private static Position pixel(MenuScreenBase s,XY p){
        var w=Minecraft.getInstance().getWindow();
        require(p.x>=0&&p.y>=0&&p.x<s.width&&p.y<s.height,"target offscreen "+p);
        return new Position(p.x*s.ui*w.getWidth()/w.getGuiScaledWidth(),p.y*s.ui*w.getHeight()/w.getGuiScaledHeight());
    }
    private void move(Position p){ctx.getInput().setCursorPos(p.x,p.y);}
    private void click(Position p){move(p);ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);ctx.waitTicks(4);}
    private void clickFixed(String name){
        ctx.waitFor(mc->menu().fixed.stream().anyMatch(e->button(e,name)&&e.visible&&e.enabled),120);
        click(ctx.computeOnClient(mc->pixel(menu(),center(find(menu().fixed,e->button(e,name))))));
    }
    private void clickScrolled(Predicate<UiElement> match){
        ctx.waitFor(mc->items(menu()).stream().anyMatch(e->match.test(e)&&e.visible&&e.enabled),120);
        for(int i=0;i<12;i++){
            Object[] place=ctx.computeOnClient(mc->{
                var s=menu();var e=find(items(s),match);XY p=center(e);
                if(s.scroll.contains(p.x,p.y)&&p.y>=s.scroll.y+1&&p.y<s.scroll.y+s.scroll.h-1)
                    return new Object[]{pixel(s,p),0d};
                int mid=s.scroll.y+s.scroll.h/2;
                return new Object[]{pixel(s,new XY(s.scroll.x+s.scroll.w/2,mid)),(mid-p.y)/34d};
            });
            if((double)place[1]==0d){click((Position)place[0]);return;}
            move((Position)place[0]);ctx.getInput().scroll((double)place[1]);ctx.waitTicks(8);
        }
        throw new AssertionError("scrolled target could not be revealed");
    }
    private static Object read(Object obj,String field){
        for(Class<?> c=obj.getClass();c!=null;c=c.getSuperclass()){
            try{var f=c.getDeclaredField(field);f.setAccessible(true);return f.get(obj);}
            catch(NoSuchFieldException ignored){}
            catch(ReflectiveOperationException e){throw new AssertionError("read "+field,e);}
        }
        throw new AssertionError("missing field "+field);
    }
}
