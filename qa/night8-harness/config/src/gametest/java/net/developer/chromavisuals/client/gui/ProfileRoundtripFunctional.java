package net.developer.chromavisuals.client.gui;

import java.nio.file.*;
import java.io.IOException;
import java.util.*;
import java.util.function.*;
import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.api.module.*;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.client.gui.components.*;
import net.developer.chromavisuals.config.*;
import net.developer.chromavisuals.friends.*;
import net.developer.chromavisuals.module.assist.AssistModule;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import org.lwjgl.glfw.GLFW;

/** Exact client modules and GUI in disposable worlds. No real profiles, user data or relay. */
public final class ProfileRoundtripFunctional implements FabricClientGameTest {
    private ClientGameTestContext ctx;
    private static final String FILE="QA_Profile_Roundtrip.json", CROSS="Custom Crosshair", TRAILS="Trails", FRIENDS="Friends",
            HEALTH="Health HUD", ARMOR="Armor HUD", GROUP="Status Bars";
    private static Module module(String name){return ModuleManager.all().stream().filter(m->name.equals(m.name())).findFirst().orElseThrow();}
    private static Setting setting(String module,String name){return module(module).settings().stream().filter(s->name.equals(s.name())).findFirst().orElseThrow();}
    private static void require(boolean yes,String message){if(!yes)throw new AssertionError(message);}
    private static void set(String module,String name,String value){setting(module,name).deserialize(value);}
    private static boolean bool(String module,String name){return ((BooleanSetting)setting(module,name)).get();}
    private static float number(String module,String name){return ((NumberSetting)setting(module,name)).get();}
    private static int mode(String module,String name){return ((ModeSetting)setting(module,name)).index();}
    private static int color(String module,String name){return ((ColorSetting)setting(module,name)).rgbHex();}
    private static Map<String,Object> wanted(){
        return Map.of("modConfig",Map.of("menuAccentR",88),
            "modules",Map.of(
                CROSS,Map.of("enabled",true,"Size","12","Color","30,180,230,255,c","__key","70"),
                TRAILS,Map.of("enabled",true,"Style","5","Other Players","false"),
                FRIENDS,Map.of("enabled",true,"Show offline","true","Online color","40,220,90,255,c"),
                HEALTH,Map.of("enabled",true),ARMOR,Map.of("enabled",false),GROUP,Map.of("enabled",false)));
    }
    private static void baseline(){
        ModConfig.descriptionsRussian=false;ModConfig.menuSize=0;ModConfig.menuUiScale=1;ModConfig.dock=0;
        ModConfig.currentTab=Category.STUDIO.ordinal();ModConfig.menuAccentR=112;
        module(CROSS).setEnabled(false);module(CROSS).keybind().setKey(65);
        set(CROSS,"Size","6");set(CROSS,"Color","100,120,140,255,c");
        module(TRAILS).setEnabled(false);set(TRAILS,"Style","0");
        module(FRIENDS).setEnabled(true);set(FRIENDS,"Show offline","false");set(FRIENDS,"Online color","91,222,139,255,c");
        for(Module part:((ModuleGroup)module(GROUP)).parts())part.setEnabled(false);
        ModuleManager.syncGroups();
    }
    private static boolean active(){return ModConfig.menuAccentR==88&&module(CROSS).isEnabled()&&number(CROSS,"Size")==12
            &&color(CROSS,"Color")==0x1EB4E6&&module(CROSS).keybind().key()==65
            &&module(TRAILS).isEnabled()&&mode(TRAILS,"Style")==5
            &&module(FRIENDS).isEnabled()&&bool(FRIENDS,"Show offline")&&color(FRIENDS,"Online color")==0x28DC5A
            &&module(HEALTH).isEnabled()&&!module(ARMOR).isEnabled()&&module(GROUP).isEnabled();}
    private static boolean original(){return ModConfig.menuAccentR==112&&!module(CROSS).isEnabled()&&number(CROSS,"Size")==6
            &&color(CROSS,"Color")==0x64788C&&module(CROSS).keybind().key()==65
            &&!module(TRAILS).isEnabled()&&mode(TRAILS,"Style")==0
            &&module(FRIENDS).isEnabled()&&!bool(FRIENDS,"Show offline")&&color(FRIENDS,"Online color")==0x5BDE8B
            &&!module(HEALTH).isEnabled()&&!module(ARMOR).isEnabled()&&!module(GROUP).isEnabled();}
    private void readyWorld(TestSingleplayerContext world){
        world.getClientLevel().waitForChunksRender();
        ctx.waitFor(mc->mc.player!=null&&mc.level!=null&&mc.screen==null&&mc.getConnection()!=null
                &&!mc.getConnection().getListedOnlinePlayers().isEmpty(),300);
    }
    @Override public void runTest(ClientGameTestContext context){
        ctx=context;ctx.waitForScreen(TitleScreen.class);ctx.getInput().resizeWindow(1280,720);ctx.waitTicks(5);
        Path dir=ConfigsScreen.profilesDir(), file=dir.resolve(FILE);
        try{Files.createDirectories(dir);Files.writeString(file,LocalProfiles.json(wanted()),StandardOpenOption.CREATE_NEW,StandardOpenOption.WRITE);}
        catch(IOException e){throw new AssertionError("synthetic profile setup",e);}
        try{
            Object oldWorld;Map<String,Object> before;
            Path localFriends=FabricLoader.getInstance().getConfigDir().resolve("chromavisuals").resolve("friends.json");
            String bookBytes;
            try(TestSingleplayerContext first=ctx.worldBuilder().create()){
                readyWorld(first);
                ctx.runOnClient(mc->{
                    require(!SocialClient.enabled()&&Friends.book().size()==0,"isolated fixture expected");
                    baseline();
                    Friends.sync(true);
                    String live=mc.getConnection().getListedOnlinePlayers().iterator().next().getProfile().name();
                    require(Friends.book().add(live)==FriendBook.Result.ADDED,"could not add synthetic local friend");
                    require(Friends.book().onlineCount()==1,"synthetic friend not present");
                });
                bookBytes=contents(localFriends);
                before=ctx.computeOnClient(mc->LocalProfiles.capture());
                ctx.runOnClient(mc->{
                    long groups=ModuleManager.all().stream().filter(m->m instanceof ModuleGroup).count();
                    long info=ModuleManager.all().stream().filter(m->m instanceof AssistModule).count();
                    System.out.printf("CV_PROFILE_MODULE_INVENTORY total=%d concrete=%d groups=%d info=%d%n",
                            ModuleManager.all().size(),ModuleManager.all().size()-groups,groups,info);
                    long infoPackage=ModuleManager.all().stream().filter(m->m instanceof AssistModule&&m.getClass().getPackageName().equals("net.developer.chromavisuals.module.assist")).count();
                    System.out.println("CV_PROFILE_INFO_FIXTURE_SUBSET "+infoPackage+"/"+info);
                    require(ModuleManager.all().size()==287&&groups==31&&info==79&&infoPackage==74,"module registration/Info package mismatch");
                });
                ctx.getInput().pressKey(GLFW.GLFW_KEY_J);ctx.waitForScreen(MyModMenuScreen.class);ctx.waitTicks(8);
                clickScrolled(e->button(e,"Local profiles"));ctx.waitForScreen(ConfigsScreen.class);ctx.waitTicks(6);
                clickScrolled(e->row(e,FILE));
                require(ctx.computeOnClient(mc->original()&&read(menu(),"previous")==null),"profile preview modified actual state");
                clickFixed("Apply");ctx.waitFor(mc->active(),120);
                require(contents(localFriends).equals(bookBytes),"profile changed non-profile local address book");
                // Disturb representative settings; reload exact actual disk files in production order.
                ctx.runOnClient(mc->{
                    baseline();module(CROSS).keybind().setKey(90);set(TRAILS,"Style","1");
                    LegacyConfigIO.load();ModConfig.sanitize();ModuleConfigStore.load();ModuleManager.syncGroups();
                    require(active(),"actual config reload did not preserve applied profile/group/key");
                });
                clickFixed("Undo");ctx.waitFor(mc->original(),120);
                require(contents(localFriends).equals(bookBytes),"Undo changed local address book");
                System.out.println("CV_PROFILE_REAL_ROUNDTRIP_PASS: crosshair size/color/key, Trail style, Friends filter/color, grouped Health HUD, disk reload and Undo");
                clickFixed("Apply");ctx.waitFor(mc->active(),120);
                ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);ctx.waitForScreen(MyModMenuScreen.class);
                ctx.getInput().pressKey(GLFW.GLFW_KEY_J);ctx.waitFor(mc->mc.screen==null,100);
                ctx.waitFor(mc->read(module(TRAILS),"historyLevel")==mc.level && mc.level!=null,300);
                oldWorld=ctx.computeOnClient(mc->mc.level);
            }
            ctx.waitFor(mc->mc.player==null&&mc.level==null,300);
            ctx.waitFor(mc->Friends.book().onlineCount()==0&&read(module(TRAILS),"historyLevel")==null
                    &&((Map<?,?>)read(module(TRAILS),"ribbons")).isEmpty()
                    &&((Map<?,?>)read(module(TRAILS),"lastPositions")).isEmpty(),120);
            require(contents(localFriends).equals(bookBytes),"disconnect overwrote saved friends");
            require(ctx.computeOnClient(mc->active()),"disconnect changed persisted feature settings");
            try(TestSingleplayerContext second=ctx.worldBuilder().create()){
                readyWorld(second);
                ctx.waitFor(mc->mc.level!=oldWorld&&read(module(TRAILS),"historyLevel")==mc.level,300);
                require(ctx.computeOnClient(mc->active()&&!SocialClient.enabled()),"rejoin changed profile or enrolled relay");
                require(contents(localFriends).equals(bookBytes),"rejoin changed stable local friend identity");
                ctx.runOnClient(mc->{
                    require(LocalProfiles.applySafely(before,false).error()==null&&original(),"restore synthetic baseline");
                    require(Friends.book().size()==1&&Friends.book().remove(Friends.book().rows(true).getFirst())==FriendBook.Result.REMOVED,"fixture friend cleanup");
                });
            }
            ctx.waitFor(mc->mc.level==null&&read(module(TRAILS),"historyLevel")==null,200);
            System.out.println("CV_PROFILE_WORLD_TRANSITION_PASS: actual second world, prior Trail session cleared, local roster offline on disconnect, stable profile/identity");
        }finally{
            try{Files.deleteIfExists(file);}catch(IOException e){throw new AssertionError("fixture cleanup",e);}
        }
    }
    private static String contents(Path p){try{return Files.readString(p);}catch(IOException e){throw new AssertionError(e);}}
    private static MenuScreenBase menu(){var s=Minecraft.getInstance().screen;require(s instanceof MenuScreenBase,"expected Chroma menu");return (MenuScreenBase)s;}
    private static boolean row(UiElement e,String name){return e.getClass().getSimpleName().equals("ProfileRow")&&name.equals(read(e,"fileName"));}
    private static boolean button(UiElement e,String name){return e instanceof Widgets.Button&&name.equals(read(e,"label"));}
    @SuppressWarnings("unchecked") private static List<UiElement> items(MenuScreenBase s){return (List<UiElement>)read(s.scroll,"items");}
    private static UiElement find(List<UiElement> rows,Predicate<UiElement> match){return rows.stream().filter(match).findFirst().orElseThrow(()->new AssertionError("UI target missing"));}
    private record XY(int x,int y){}
    private record Position(double x,double y){}
    private static XY center(UiElement e){return new XY(e.x+e.w/2,e.y+e.h/2);}
    private static Position pixel(MenuScreenBase s,XY p){
        var w=Minecraft.getInstance().getWindow();require(p.x>=0&&p.y>=0&&p.x<s.width&&p.y<s.height,"target offscreen "+p);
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
        for(int i=0;i<12;i++){Object[] place=ctx.computeOnClient(mc->{
            var s=menu();var e=find(items(s),match);XY p=center(e);
            if(s.scroll.contains(p.x,p.y)&&p.y>=s.scroll.y+1&&p.y<s.scroll.y+s.scroll.h-1)return new Object[]{pixel(s,p),0d};
            int mid=s.scroll.y+s.scroll.h/2;return new Object[]{pixel(s,new XY(s.scroll.x+s.scroll.w/2,mid)),(mid-p.y)/34d};
        });if((double)place[1]==0d){click((Position)place[0]);return;}
            move((Position)place[0]);ctx.getInput().scroll((double)place[1]);ctx.waitTicks(8);}
        throw new AssertionError("scrolled target could not be revealed");
    }
    private static Object read(Object obj,String field){
        for(Class<?> c=obj.getClass();c!=null;c=c.getSuperclass())try{var f=c.getDeclaredField(field);f.setAccessible(true);return f.get(obj);}
            catch(NoSuchFieldException ignored){}catch(ReflectiveOperationException e){throw new AssertionError("read "+field,e);}
        throw new AssertionError("missing field "+field);
    }
}
