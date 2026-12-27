package net.developer.chromavisuals.client.gui;

import java.util.*;
import java.util.function.*;
import java.nio.file.*;
import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.ModuleManager;
import net.developer.chromavisuals.api.module.Setting;
import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.ModeSetting;
import net.developer.chromavisuals.api.module.TextSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.config.ModuleConfigStore;
import net.developer.chromavisuals.client.gui.components.*;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.TitleScreen;
import org.lwjgl.glfw.GLFW;

/** QA only: synthetic local UNIX socket. Never uses a real Discord account or external transport. */
public final class DiscordPrivacyFunctional implements FabricClientGameTest {
    private ClientGameTestContext ctx;
    private Path proof, marker;
    private static final String[] SCOPES={"Allow Discord Sharing","Show Server Address","Show World Name",
            "Skin Head","Elapsed Time","Player Count","Show Recording","Allow External Image URL","Second Line"};
    private static Module discord(){ return ModuleManager.all().stream().filter(m->m.name().equals("Discord RPC")).findFirst().orElseThrow(); }
    private static Setting setting(String name){ return discord().settings().stream().filter(s->s.name().equals(name)).findFirst().orElseThrow(); }
    private static boolean allowed(){return ((BooleanSetting)setting("Allow Discord Sharing")).get();}
    private static boolean noFields(){
        for(String key:SCOPES) if(!key.equals("Allow Discord Sharing")&&!key.equals("Second Line")
                && ((BooleanSetting)setting(key)).get())return false;
        return ((ModeSetting)setting("Second Line")).index()==3;
    }
    private boolean flag(String name){return Files.exists(proof.resolve(name));}
    private void mark(String name){try{Files.createFile(proof.resolve(name));}catch(java.io.IOException e){throw new AssertionError(e);}}
    private String markerNames(){try(var paths=Files.list(proof)){return paths.map(p->p.getFileName().toString()).sorted().toList().toString();}catch(java.io.IOException e){return "unavailable";}}
    private String markerText(){try{return Files.readString(marker);}catch(java.io.IOException e){throw new AssertionError(e);}}
    private static boolean dormant(){return read(discord(),"worker")==null&&read(discord(),"pending")==null;}
    private static void legacy(){
        Map<String,String> old=new LinkedHashMap<>();
        old.put("enabled","true");old.put("Application ID","1000000000000000");
        for(String key:SCOPES)old.put(key,key.equals("Second Line")?"2":"true");
        // Invoke the actual loader's per-module migration path, with fabricated values in memory.
        try {
            var method=ModuleConfigStore.class.getDeclaredMethod("applyEntry",Module.class,Map.class);
            method.setAccessible(true);method.invoke(null,discord(),Map.of("Discord RPC",old));
        }catch(ReflectiveOperationException e){throw new AssertionError(e);}
        require(discord().isEnabled()&&!allowed()&&noFields(),"legacy enabled or flags inferred consent");
    }
    @Override public void runTest(ClientGameTestContext context){
        ctx=context;
        proof=Path.of(Objects.requireNonNull(System.getenv("CV_DISCORD_QA")));
        marker=FabricLoader.getInstance().getConfigDir().resolve("chromavisuals").resolve("discord-permission.txt");
        require(flag("ready"),"isolated fake IPC is not ready");
        ctx.waitForScreen(TitleScreen.class);ctx.getInput().resizeWindow(1280,720);ctx.waitTicks(5);
        require(ctx.computeOnClient(mc->!discord().isEnabled()&&!allowed()&&noFields()),"fresh config not private");
        require(!Files.exists(marker),"unexpected pre-existing consent");
        try(TestSingleplayerContext world=ctx.worldBuilder().create()){
            world.getClientLevel().waitForChunksRender();
            ctx.waitFor(mc->mc.player!=null&&mc.level!=null&&mc.screen==null,300);
            ctx.runOnClient(mc->legacy());
            ctx.waitTicks(50);
            require(ctx.computeOnClient(mc->dormant()&&!allowed()&&noFields())&&!flag("connected")&&!Files.exists(marker),"legacy enabled opened IPC");
            ctx.runOnClient(mc->{
                // Exercise an imported profile (including a malformed would-be local permission).
                Map<String,Object> entry=new LinkedHashMap<>();
                entry.put("enabled",true);
                for(String key:SCOPES)entry.put(key,key.equals("Second Line")?"2":"true");
                entry.put("Allow Discord Sharing",Map.of("forged","true"));
                var outcome=LocalProfiles.applySafely(Map.of("modules",Map.of("Discord RPC",entry)),true);
                require(outcome.error()==null,"portable profile rejected instead of ignoring device scope");
                require(!allowed()&&noFields(),"import granted a private scope");
                var snapshot=(Map<?,?>)((Map<?,?>)LocalProfiles.capture().get("modules")).get("Discord RPC");
                for(String key:SCOPES)require(!snapshot.containsKey(key),"private permission exported: "+key);
            });
            ctx.waitTicks(50);
            require(ctx.computeOnClient(mc->dormant()&&!allowed())&&!flag("connected")&&!Files.exists(marker),"profile opened IPC");
            System.out.println("CV_DISCORD_PRIVACY_LEGACY_IMPORT_PASS");
            ctx.runOnClient(mc->{discord().setEnabled(false);ModConfig.descriptionsRussian=false;
                ModConfig.currentTab=Category.MEDIA.ordinal();ModConfig.menuSize=0;ModConfig.menuUiScale=1;ModConfig.dock=0;});
            ctx.getInput().pressKey(GLFW.GLFW_KEY_J);ctx.waitForScreen(MyModMenuScreen.class);ctx.waitTicks(8);
            clickFixed(e->e==read(menu(),"search"));ctx.getInput().typeChars("Discord RPC");ctx.waitTicks(6);
            Predicate<UiElement> card=e->e instanceof Widgets.ModuleCard&&((Module)read(e,"module")).name().equals("Discord RPC");
            ctx.waitFor(mc->items(menu()).stream().anyMatch(card),120);
            clickScrolled(card,e->new XY(e.x+e.w-16,e.y+e.h/2));
            Predicate<UiElement> permit=e->e instanceof Widgets.ToggleRow&&"Allow Discord Sharing".equals(read(e,"name"));
            ctx.waitFor(mc->items(menu()).stream().anyMatch(permit),120);
            reveal(permit,DiscordPrivacyFunctional::center,false);
            UiElement box=ctx.computeOnClient(mc->find(items(menu()),permit));
            ctx.waitFor(mc->box.tooltipText()!=null,150);
            require(ctx.computeOnClient(mc->box.tooltipText().contains("Discord may display data to others")),"missing explicit disclosure");
            clickScrolled(permit,DiscordPrivacyFunctional::center);
            ctx.waitFor(mc->allowed()&&!discord().isEnabled(),120);
            require(markerText().equals("CV-DISCORD-PERMISSION-V1\n1\n3\n"),"permission not device-local or scope enabled");
            ctx.waitTicks(25);
            require(!flag("connected")&&ctx.computeOnClient(mc->dormant()),"permission without enabled module connects");
            ctx.runOnClient(mc->{((TextSetting)setting("Application ID")).set("1000000000000000");
                ((TextSetting)setting("Large Image")).set("");((BooleanSetting)setting("Priority Over Other Apps")).set(false);discord().setEnabled(true);});
            ctx.waitFor(mc->flag("activity-ok")||flag("failed"),240);
            require(flag("activity-ok")&&!flag("failed"),"fake local IPC did not receive minimal scoped payload");
            System.out.println("CV_DISCORD_PRIVACY_EXPLICIT_PASS");
            ctx.waitTicks(5);
            clickScrolled(permit,DiscordPrivacyFunctional::center);
            ctx.waitFor(mc->!allowed()&&dormant()&&flag("cleared"),240);
            require(!flag("failed")&&markerText().equals("CV-DISCORD-PERMISSION-V1\n0\n3\n"),"revocation did not persist or clear");
            ctx.waitTicks(40);
            require(ctx.computeOnClient(mc->dormant()&&noFields())&&!flag("failed"),"revoked module restarted");
            System.out.println("CV_DISCORD_PRIVACY_REVOKE_PASS");
            // Re-enable explicitly, keep the module active through a real singleplayer disconnect.
            mark("transition-enabled");
            clickScrolled(permit,DiscordPrivacyFunctional::center);
            ctx.waitFor(mc->flag("transition-world-ok")||flag("failed"),240);
            require(flag("transition-world-ok")&&!flag("failed"),"second explicit activity missing");
            mark("menu-expected");
        }
        ctx.waitForScreen(TitleScreen.class);
        ctx.waitFor(mc->flag("transition-world-cleared")&&flag("menu-ok")||flag("failed"),280);
        require(flag("transition-world-cleared")&&flag("menu-ok")&&!flag("failed"),"previous world activity survived the disconnect or menu was not generic; markers="+markerNames());
        // Same device-local setter as the checkbox, now exercised while no player exists.
        ctx.runOnClient(mc->((BooleanSetting)setting("Allow Discord Sharing")).set(false));
        ctx.waitFor(mc->dormant()&&flag("menu-cleared")||flag("failed"),240);
        require(!allowed()&&flag("menu-cleared")&&!flag("failed")&&markerText().equals("CV-DISCORD-PERMISSION-V1\n0\n3\n"),"title revocation did not clear");
        ctx.waitTicks(40);
        require(ctx.computeOnClient(mc->dormant())&&!flag("failed"),"title worker restarted after revoke");
        ctx.runOnClient(mc->discord().setEnabled(false));
        System.out.println("CV_DISCORD_PRIVACY_DISCONNECT_PASS");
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
