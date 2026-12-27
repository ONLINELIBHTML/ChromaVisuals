package net.developer.chromavisuals.client.gui;

import java.nio.file.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.api.module.*;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.client.render.WorldFx;
import net.developer.chromavisuals.friends.SocialClient;
import net.developer.chromavisuals.module.assist.AssistModule;
import net.developer.chromavisuals.module.visuals.WeatherChangerModule;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.CameraType;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import org.lwjgl.glfw.GLFW;

/** Bounded smoke of local visual/HUD lifecycles in disposable singleplayer worlds.
 * A PASS is NOT a proof of every setting, event or visual output. No network/PvP tests. */
public final class LifecycleFunctional implements FabricClientGameTest {
    private record Spec(String name,String scope) {}
    private record Result(String state,String why) {}
    private static final List<Spec> TARGETS=List.of(
        new Spec("Neon Studio","visual"),
        new Spec("Custom Crosshair","visual"),
        new Spec("Block Outline","visual"),
        new Spec("Custom Hand","visual"),
        new Spec("Chroma Cape","visual"),
        new Spec("Custom Sky","visual"),
        new Spec("Motion Blur","postprocess"),
        new Spec("Bloom","postprocess"),
        new Spec("Hand Shader","shader"),
        new Spec("China Hat","visual"),
        new Spec("Inventory Theme","visual"),
        new Spec("Overlay Tweaks","visual"),
        new Spec("Vignette","screen"),
        new Spec("Film Grain","screen"),
        new Spec("Scanlines","screen"),
        new Spec("Cinematic Bars","screen"),
        new Spec("Lens Flare","screen"),
        new Spec("Rain on Screen","screen"),
        new Spec("Speed Lines","screen"),
        new Spec("Weather Changer","weather"),
        new Spec("Shaders Lite","shader"),
        new Spec("Trails","effect"),
        new Spec("Motion Art","companion"),
        new Spec("Aura","effect"),
        new Spec("Ground Aura","effect"),
        new Spec("Ambient Mist","effect"),
        new Spec("Glow Effects","effect"),
        new Spec("Clouds & Haze","effect"),
        new Spec("Particle Theme","particle"),
        new Spec("Winter","particle"),
        new Spec("Fireflies","particle"),
        new Spec("Falling Leaves","particle"),
        new Spec("Rainbow","sky"),
        new Spec("Shooting Stars","sky"),
        new Spec("Cave Dust","particle"),
        new Spec("Rain Ripples","particle"),
        new Spec("Cold Breath","particle"),
        new Spec("Pollen","particle"),
        new Spec("Breath Bubbles","particle"),
        new Spec("Torch Sparks","particle"),
        new Spec("Lava Embers","particle"),
        new Spec("Desert Wind","particle"),
        new Spec("Fog","cosmetic tint only"),
        new Spec("Jump Effect","particle"),
        new Spec("Landing Effect","particle"),
        new Spec("Place Effects","particle"),
        new Spec("Break Effects","particle"),
        new Spec("Custom Hotbar","HUD"),
        new Spec("Paper Doll","HUD"),
        new Spec("Watermark","HUD"),
        new Spec("Custom Text","HUD"),
        new Spec("Hotbar Numbers","HUD"),
        new Spec("Analog Clock","HUD"),
        new Spec("Day Progress","HUD"),
        new Spec("Keystrokes","HUD"),
        new Spec("Friends","HUD local-only"),
        new Spec("Health HUD","HUD"),
        new Spec("Hunger HUD","HUD"),
        new Spec("Armor HUD","HUD"),
        new Spec("Air HUD","HUD"),
        new Spec("XP HUD","HUD"),
        new Spec("Saturation HUD","HUD"),
        new Spec("Inventory HUD","HUD"),
        new Spec("FPS Graph","HUD"),
        new Spec("Biome Title","HUD"),
        new Spec("Potion Rings","HUD"),
        new Spec("Notifications","HUD"),
        new Spec("Dynamic Island","HUD"),
        new Spec("Minimap","map"));
    private static final List<String> GROUPS=List.of("Auras","Jump & Landing","Status Bars","Clocks");
    private static final List<String> COMBO=List.of("Neon Studio","Trails","Motion Art","Winter","Particle Theme","Minimap",
            "Custom Sky","Bloom","Shaders Lite","Motion Blur","Hand Shader");
    private final Map<Module,Result> results=new IdentityHashMap<>();
    private ClientGameTestContext ctx;
    private int transitionFailures;
    private static Module module(String name){return ModuleManager.all().stream().filter(m->name.equals(m.name())).findFirst().orElseThrow(()->new AssertionError("missing module "+name));}
    private static Setting setting(String name,String key){return module(name).settings().stream().filter(s->key.equals(s.name())).findFirst().orElseThrow(()->new AssertionError(name+" missing "+key));}
    private static void set(String name,String key,String value){setting(name,key).deserialize(value);}
    private static void require(boolean yes,String message){if(!yes)throw new AssertionError(message);}
    private static boolean faulted(Module m){
        return ((Map<?,?>)readStatic(ModuleManager.class,"TICK_FAULTS")).containsKey(m)
                ||((Map<?,?>)readStatic(ModuleManager.class,"HUD_FAULTS")).containsKey(m);
    }
    private void record(Module m,String outcome,String why){
        require(!results.containsKey(m),"duplicate result "+m.name());
        results.put(m,new Result(outcome,why));
        System.out.printf("CV_LIFECYCLE_CASE\t%s\t%s\t%s\t%s%n",outcome,m instanceof ModuleGroup?"group":"concrete",m.name(),why);
    }
    private static String reason(Throwable t){
        String v=t.getMessage();return (t.getClass().getSimpleName()+": "+(v==null?"no message":v)).replace('\n',' ').replace('\r',' ').replace('\t',' ');
    }
    private void transition(String name,Runnable body){
        System.out.println("CV_TRANSITION_BEGIN "+name);
        try{body.run();System.out.println("CV_TRANSITION_PASS "+name);}
        catch(AssertionError | RuntimeException e){
            transitionFailures++;System.out.println("CV_TRANSITION_FAIL "+name+" "+reason(e));
        }
    }
    private void ready(TestSingleplayerContext world){
        world.getClientLevel().waitForChunksRender();
        ctx.waitFor(mc->mc.player!=null&&mc.level!=null&&mc.screen==null,300);
    }
    private void prepareWorld(TestSingleplayerContext world){
        var s=world.getServer();s.runCommand("difficulty peaceful");s.runCommand("gamemode survival @a");
        s.runCommand("weather clear");s.runCommand("time set 18000");s.runCommand("time pause");
        s.runCommand("fill -12 109 -12 12 109 12 minecraft:grass_block");
        s.runCommand("fill -12 110 -12 12 118 12 minecraft:air");
        s.runCommand("tp @a 0.5 110 0.5 0 0");
        s.runCommand("item replace entity @p hotbar.0 with minecraft:diamond_sword");
        ctx.waitFor(mc->mc.player!=null&&Math.abs(mc.player.getY()-110)<0.06&&mc.player.onGround(),300);
        world.getClientLevel().waitForChunksRender();ctx.getInput().pressKey(GLFW.GLFW_KEY_1);ctx.waitTicks(5);
    }
    private void configure(String name){
        switch(name){
            case "Neon Studio"->{set(name,"Neon Detail","1");set(name,"Impact Sparks","false");}
            case "Fog"->{set(name,"Remove Fog","false");set(name,"Custom Fog Color","true");set(name,"Custom Distances","false");}
            case "Particle Theme"->{set(name,"Hit Burst","false");set(name,"Crit Stars","false");set(name,"Tint Crit Particles","false");}
            case "Motion Art"->{set(name,"Companion","1");set(name,"Sword Trails","false");}
            case "Winter"->{set(name,"Snow Radius","4");set(name,"Snowfall Density","2");}
            case "Trails"->{set(name,"Style","5");set(name,"Other Players","false");}
            case "Weather Changer"->set(name,"Weather","1");
            case "Bloom","Motion Blur"->set(name,"Strength","1");
            case "Custom Sky"->set(name,"Star Count","200");
            case "Friends"->require(!SocialClient.enabled(),"no relay opt-in in test");
            default->{}
        }
    }
    private static boolean thirdPerson(String name){return Set.of("Chroma Cape","China Hat","Motion Art","Trails","Paper Doll").contains(name);}
    private void one(Spec spec){
        Module m=module(spec.name());System.out.println("CV_LIFECYCLE_BEGIN "+m.name());
        String verdict="PASS",why=spec.scope()+"; enable, actual world ticks/render window, disable";
        try{
            ctx.runOnClient(mc->{
                require(!(m instanceof ModuleGroup),"expected concrete");
                require(!m.isEnabled(),"not disabled at test start");
                mc.options.setCameraType(thirdPerson(m.name())?CameraType.THIRD_PERSON_BACK:CameraType.FIRST_PERSON);
                configure(m.name());if(m.name().equals("Block Outline"))mc.player.setXRot(55);m.setEnabled(true);
            });
            ctx.waitTicks(5);
            require(ctx.computeOnClient(mc->m.isEnabled()&&!faulted(m)),"enable/tick/HUD callback failure");
            switch(m.name()){
                case "Weather Changer"->{
                    require(ctx.computeOnClient(mc->WeatherChangerModule.rain()==1f&&WeatherChangerModule.thunder()==0f),"rain override");
                    ctx.runOnClient(mc->set(m.name(),"Weather","2"));ctx.waitTicks(4);
                    require(ctx.computeOnClient(mc->WeatherChangerModule.rain()==1f&&WeatherChangerModule.thunder()==1f),"thunder override");
                    why+="; local rain/thunder hooks";
                }
                case "Motion Art"->{
                    for(int i=1;i<=3;i++){
                        final int mode=i;ctx.runOnClient(mc->set(m.name(),"Companion",Integer.toString(mode)));
                        ctx.waitFor(mc->((Number)read(m,"companionMode")).intValue()==mode&&read(m,"follow")!=null,100);
                    }
                    shot("companion-koi");why+="; Butterfly/Wisp/Koi owner/follow states";
                }
                case "Motion Blur"->{
                    for(int i=0;i<4;i++){ctx.runOnClient(mc->mc.player.setYRot(mc.player.getYRot()+7));ctx.waitTicks(2);}
                    why+="; local camera rotation";
                }
                case "Inventory Theme"->{
                    ctx.getInput().pressKey(GLFW.GLFW_KEY_E);ctx.waitForScreen(InventoryScreen.class);ctx.waitTicks(5);
                    ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);ctx.waitFor(mc->mc.screen==null,100);
                    why+="; inventory screen open/close";
                }
                case "Trails","Particle Theme"->{
                    ctx.getInput().holdKey(GLFW.GLFW_KEY_W);
                    try{ctx.waitTicks(6);}finally{ctx.getInput().releaseKey(GLFW.GLFW_KEY_W);}
                    why+="; local walk";
                }
                case "Jump Effect","Landing Effect"->{
                    ctx.waitFor(mc->mc.player.onGround(),100);ctx.getInput().pressKey(GLFW.GLFW_KEY_SPACE);ctx.waitTicks(18);
                    why+="; local jump input (no pixel assertion)";
                }
                default->{}
            }
            require(ctx.computeOnClient(mc->!faulted(m)),"guarded module callback failure");
        }catch(AssertionError|RuntimeException e){verdict="FAIL";why=reason(e);}
        finally{
            try{
                ctx.runOnClient(mc->{m.setEnabled(false);ModuleManager.syncGroups();mc.options.setCameraType(CameraType.FIRST_PERSON);if(m.name().equals("Block Outline"))mc.player.setXRot(0);});
                ctx.waitTicks(3);
                require(ctx.computeOnClient(mc->!m.isEnabled()&&!faulted(m)),"disable/callback failure");
                if(m.name().equals("Weather Changer")) require(ctx.computeOnClient(mc->WeatherChangerModule.rain()==-1f&&WeatherChangerModule.thunder()==-1f),"weather override not released");
                if(m.name().equals("Motion Art")) require(ctx.computeOnClient(mc->read(m,"scene")==null&&read(m,"follow")==null),"companion state not cleared on disable");
            }catch(AssertionError|RuntimeException e){verdict="FAIL";why+="; cleanup "+reason(e);}
        }
        record(m,verdict,why);
    }
    private void groupCase(String name){
        ModuleGroup g=(ModuleGroup)module(name);String verdict="PASS",why="two safe parts; sync, disable all, restore same selection, disable";
        System.out.println("CV_LIFECYCLE_BEGIN "+name);
        try{
            ctx.runOnClient(mc->{
                require(g.parts().size()>=2,"group lacks parts");
                for(Module p:g.parts())p.setEnabled(false);
                g.parts().get(0).setEnabled(true);g.parts().get(1).setEnabled(true);
                ModuleManager.syncGroups();
                require(g.isEnabled()&&g.enabledParts()==2,"group sync");
                g.setEnabled(false);require(g.enabledParts()==0,"group disable");
                g.setEnabled(true);require(g.enabledParts()==2&&g.parts().get(0).isEnabled()&&g.parts().get(1).isEnabled(),"group selection restore");
            });ctx.waitTicks(5);
        }catch(AssertionError|RuntimeException e){verdict="FAIL";why=reason(e);}
        finally{
            try{ctx.runOnClient(mc->{g.setEnabled(false);for(Module p:g.parts())p.setEnabled(false);ModuleManager.syncGroups();});
                require(ctx.computeOnClient(mc->!g.isEnabled()&&g.enabledParts()==0),"group cleanup");}
            catch(AssertionError|RuntimeException e){verdict="FAIL";why+="; cleanup "+reason(e);}
        }
        record(g,verdict,why);
    }
    // The five explicit context fields are independent of rendering/camera visibility.
    private boolean bound(net.minecraft.client.Minecraft mc){
        return mc.level!=null&&read(module("Trails"),"historyLevel")==mc.level
                &&read(module("Motion Art"),"scene")==mc.level&&read(module("Winter"),"trackedLevel")==mc.level
                &&read(module("Particle Theme"),"world")==mc.level&&read(module("Minimap"),"world")==mc.level;
    }
    private void comboOn(){
        ctx.runOnClient(mc->{for(String name:COMBO){configure(name);module(name).setEnabled(true);} 
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);ModuleManager.syncGroups();});
        ctx.waitFor(this::bound,300);
    }
    private void reloadAndMenu(){
        ctx.waitFor(mc->readStatic(WorldFx.class,"copy")!=null&&readStatic(WorldFx.class,"bloomA")!=null,240);
        shot("night-postprocess");
        CompletableFuture<?> reload=ctx.computeOnClient(mc->mc.reloadResourcePacks());
        ctx.waitFor(mc->reload.isDone(),900);reload.join();ctx.waitTicks(10);
        ctx.waitFor(mc->bound(mc)&&readStatic(WorldFx.class,"copy")!=null&&readStatic(WorldFx.class,"bloomA")!=null,300);
        require(ctx.computeOnClient(mc->COMBO.stream().allMatch(n->module(n).isEnabled()&&!faulted(module(n)))),"reload disabled or faulted modules");
        ctx.getInput().pressKey(GLFW.GLFW_KEY_J);ctx.waitForScreen(MyModMenuScreen.class);ctx.waitTicks(6);shot("menu-combo");
        ctx.getInput().pressKey(GLFW.GLFW_KEY_J);ctx.waitFor(mc->mc.screen==null,100);
        require(ctx.computeOnClient(mc->COMBO.stream().allMatch(n->module(n).isEnabled())),"menu changed active modules");
    }
    private void retired(){
        var retained=ctx.computeOnClient(mc->{
            List<String> out=new ArrayList<>();
            for(String[] check:new String[][]{{"Trails","historyLevel"},{"Motion Art","scene"},{"Motion Art","owner"},
                    {"Winter","trackedLevel"},{"Particle Theme","world"},{"Particle Theme","owner"},
                    {"Minimap","world"},{"Minimap","texture"},{"Neon Studio","world"}})
                if(read(module(check[0]),check[1])!=null)out.add(check[0]+"."+check[1]);
            if(readStatic(WorldFx.class,"copy")!=null||readStatic(WorldFx.class,"bloomA")!=null)out.add("WorldFx GPU textures");
            return List.copyOf(out);
        });
        require(retained.isEmpty(),"references/resources retained on title screen: "+retained);
    }
    private static String skip(Module m){
        if(m instanceof ModuleGroup)return "group wrapper not selected in bounded batch";
        String pkg=m.getClass().getPackageName();
        if(m instanceof AssistModule&&pkg.equals("net.developer.chromavisuals.module.assist"))return "74 Info-package fixture already; not repeated individually";
        if(pkg.contains(".pvp"))return "PvP/server-specific excluded, including five AssistModule subclasses";
        if(pkg.contains(".media")||Set.of("Music Visualizer","Spectrum HUD","Music Widget","Lyrics","Play/Pause","Next Track","Previous Track",
                "Volume Up","Volume Down","Mute PC","Share Track","Track Change Toast","Screenshots+","Death Screenshot").contains(m.name()))
            return "native media/external or recording excluded";
        if(Set.of("Chat Translator","Chat Notify","Chat History+","Chat Filter","Clear Chat","Share Coordinates","Copy Coordinates",
                "Reconnect Button","Last Server Button","Mod Browser","Profile Hotkeys","Notepad","Streamer Mode","Window Title","Borderless Window",
                "Mute When Unfocused","Sound Filters","AFK FPS Limit","Skip Front View","Chroma Director").contains(m.name()))
            return "external/OS/chat/action or separate targeted scenario; no automatic actions";
        if(Set.of("Fullbright","Player Bars","Mob Health Bars","Target HUD","TNT Timer","Hit Marker","Damage Numbers","Hit Color","Kill Effects").contains(m.name()))
            return "visibility/combat/target-specific scenario omitted";
        if(m.name().equals("Custom Swords"))return "asynchronous resource-pack generation needs dedicated test; not included in quick toggles";
        return "specialized event, long-running state or unselected visual/settings combination";
    }
    @Override public void runTest(ClientGameTestContext context){
        ctx=context;ctx.waitForScreen(TitleScreen.class);
        require(FabricLoader.getInstance().getModContainer("chromavisuals").orElseThrow().getMetadata().getVersion().getFriendlyString().equals("1.0.0-beta.17-friends.8"),"wrong candidate version");
        ctx.getInput().resizeWindow(960,540);ctx.waitTicks(5);
        Object prior;
        try(TestSingleplayerContext first=ctx.worldBuilder().create()){
            ready(first);prepareWorld(first);
            ctx.runOnClient(mc->{
                require(!SocialClient.enabled()&&!module("Discord RPC").isEnabled(),"fresh offline instance required");
                ModConfig.hudEnabled=true;ModConfig.hudInMenu=true;ModConfig.battery=false;ModConfig.descriptionsRussian=false;
                ModConfig.menuSize=0;ModConfig.menuUiScale=1;mc.options.hideGui=false;
                for(Module m:ModuleManager.all())if(!(m instanceof ModuleGroup)&&m.isEnabled())m.setEnabled(false);
                ModuleManager.syncGroups();
                long groups=ModuleManager.all().stream().filter(m->m instanceof ModuleGroup).count();
                long allAssist=ModuleManager.all().stream().filter(m->m instanceof AssistModule).count();
                long info=ModuleManager.all().stream().filter(m->m instanceof AssistModule&&m.getClass().getPackageName().equals("net.developer.chromavisuals.module.assist")).count();
                System.out.printf("CV_LIFECYCLE_INVENTORY total=%d concrete=%d groups=%d infoPackage=%d assistSubclasses=%d%n",
                        ModuleManager.all().size(),ModuleManager.all().size()-groups,groups,info,allAssist);
                require(info==74&&allAssist==79,"Info inventory changed");
            });
            for(Spec spec:TARGETS)one(spec);
            for(String group:GROUPS)groupCase(group);
            transition("local-night-weather-time",()->{
                first.getServer().runCommand("time set 18000");first.getServer().runCommand("time pause");first.getServer().runCommand("weather clear");
                ctx.waitFor(mc->mc.level!=null&&Math.floorMod(mc.level.getDefaultClockTime(),24000L)>=13000,300);
                ctx.runOnClient(mc->{configure("Custom Sky");module("Custom Sky").setEnabled(true);});
                ctx.waitFor(mc->read(module("Custom Sky"),"starField")!=null,240);
                ctx.runOnClient(mc->module("Custom Sky").setEnabled(false));
            });
            transition("combo-resource-reload-menu",()->{comboOn();reloadAndMenu();});
            // Keep the combination active across exit; do not hide retention by disabling it.
            prior=ctx.computeOnClient(mc->mc.level);
        }
        ctx.waitFor(mc->mc.level==null&&mc.player==null,300);ctx.waitTicks(24);
        transition("title-screen-retirement",this::retired);
        try(TestSingleplayerContext second=ctx.worldBuilder().create()){
            ready(second);prepareWorld(second);
            transition("second-world-rebind",()->{
                ctx.waitFor(mc->mc.level!=prior&&bound(mc),300);
                require(ctx.computeOnClient(mc->COMBO.stream().allMatch(n->module(n).isEnabled())),"enabled states changed on world transition");
                ctx.runOnClient(mc->{for(String name:COMBO)module(name).setEnabled(false);ModuleManager.syncGroups();});
                ctx.waitFor(mc->readStatic(WorldFx.class,"copy")==null&&readStatic(WorldFx.class,"bloomA")==null,120);retired();
            });
        }
        for(Module m:ModuleManager.all())if(!results.containsKey(m))record(m,"SKIP",skip(m));
        long concretePass=results.entrySet().stream().filter(e->!(e.getKey() instanceof ModuleGroup)&&e.getValue().state.equals("PASS")).count();
        long groupPass=results.entrySet().stream().filter(e->e.getKey() instanceof ModuleGroup&&e.getValue().state.equals("PASS")).count();
        long fail=results.values().stream().filter(r->r.state.equals("FAIL")).count(),skip=results.values().stream().filter(r->r.state.equals("SKIP")).count();
        System.out.printf("CV_LIFECYCLE_SUMMARY concretePass=%d groupPass=%d fail=%d skip=%d transitionFail=%d total=%d%n",concretePass,groupPass,fail,skip,transitionFailures,results.size());
        require(results.size()==ModuleManager.all().size()&&fail==0&&transitionFailures==0,"lifecycle failures; see individual cases/transition output");
        System.out.println("CV_LIFECYCLE_DONE");
    }
    private void shot(String name){
        String output=System.getenv("CV_LIFECYCLE_QA");if(output==null||output.isBlank())return;
        Path dir=Path.of(output);AtomicBoolean done=new AtomicBoolean();
        ctx.waitTicks(3);ctx.runOnClient(mc->Screenshot.takeScreenshot(mc.getMainRenderTarget(),image->{
            try(image){Files.createDirectories(dir);image.writeToFile(dir.resolve(name+".png"));done.set(true);}
            catch(Exception e){throw new AssertionError(e);}
        }));ctx.waitFor(mc->done.get(),100);
    }
    private static Object read(Object obj,String field){
        for(Class<?> c=obj.getClass();c!=null;c=c.getSuperclass())try{var f=c.getDeclaredField(field);f.setAccessible(true);return f.get(obj);}
        catch(NoSuchFieldException ignored){}catch(ReflectiveOperationException e){throw new AssertionError("read "+field,e);}
        throw new AssertionError("missing field "+field);
    }
    private static Object readStatic(Class<?> c,String field){try{var f=c.getDeclaredField(field);f.setAccessible(true);return f.get(null);}catch(Exception e){throw new AssertionError(field,e);}}
}
