package net.developer.chromavisuals.client.gui;
import java.net.URI;
import java.net.http.*;
import java.util.*;
import java.util.function.*;
import com.google.gson.*;
import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.ModuleManager;
import net.developer.chromavisuals.client.gui.components.*;
import net.developer.chromavisuals.friends.SocialClient;
import net.developer.chromavisuals.module.hud.FriendsHudModule;
import net.developer.chromavisuals.module.overview.FreeLookModule;
import net.developer.chromavisuals.module.build.BlockPalette;
import net.developer.chromavisuals.module.build.BlockPaletteModule;
import net.developer.chromavisuals.qa.SmoothCapture;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.*;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import org.lwjgl.glfw.GLFW;

/** Isolated demo in an invented world with fixture-only local accounts. Never contacts the public service. */
public final class NightDemo implements FabricClientGameTest {
    static final String ORIGIN="http://127.0.0.1:18747";
    ClientGameTestContext ctx;
    static String selfId;
    static Remote online,offline;
    static void req(boolean b,String s){if(!b)throw new AssertionError(s);}
    static Module module(String n){return ModuleManager.all().stream().filter(m->m.name().equals(n)).findFirst().orElseThrow();}
    static void set(String n,String k,String val){module(n).settings().stream().filter(s->s.name().equals(k)).findFirst().orElseThrow(()->new AssertionError(n+"/"+k)).deserialize(val);}
    static void enable(String n){module(n).setEnabled(true);}
    record Remote(String id,String token) {
        static JsonObject io(String token,String method,Map<String,Object> values){
            try{
                var h=HttpRequest.newBuilder(URI.create(ORIGIN+"/v1/"+method)).timeout(java.time.Duration.ofSeconds(3));
                if(token!=null)h.header("Authorization","Bearer "+token);
                h.header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString(new Gson().toJson(values)));
                var r=HttpClient.newHttpClient().send(h.build(),HttpResponse.BodyHandlers.ofString());
                req(r.statusCode()/100==2,"fixture operation "+method+" "+r.statusCode());
                return JsonParser.parseString(r.body()).getAsJsonObject();
            }catch(Exception e){throw new AssertionError("fixture request failed "+e.getClass().getSimpleName());}
        }
        static Remote create(String n){
            var r=io(null,"register",Map.of("name",n));return new Remote(r.get("id").getAsString(),r.get("token").getAsString());
        }
        void request(String id){io(token,"request",Map.of("id",id));}
        void state(boolean on,String server){
            Map<String,Object> m=new HashMap<>();m.put("online",on);m.put("shareServer",on);if(on)m.put("server",server);io(token,"presence",m);
        }
        void send(String id,String msg){io(token,"messages",Map.of("id",id,"text",msg));}
    }
    void waitUntil(Predicate<Minecraft> p,String label){
        long end=System.nanoTime()+70_000_000_000L;
        do{if(ctx.computeOnClient(mc->p.test(mc)))return;ctx.waitTicks(3);}while(System.nanoTime()<end);
        throw new AssertionError(label+" "+SocialClient.state().error());
    }
    static MenuScreenBase menu(Minecraft mc){return (MenuScreenBase)mc.screen;}
    static Object field(Object o,String name){
        for(Class<?> c=o.getClass();c!=null;c=c.getSuperclass())try{var f=c.getDeclaredField(name);f.setAccessible(true);return f.get(o);}catch(NoSuchFieldException e){}catch(Exception e){throw new AssertionError(e);}
        throw new AssertionError(name);
    }
    static void clickButton(Minecraft mc,String text){
        var screen=menu(mc);
        UiElement u=screen.fixed.stream().filter(e->e instanceof Widgets.Button&&text.equals(field(e,"label"))).findFirst().orElseThrow(()->new AssertionError("no button "+text));
        // Dispatch the actual public button action, avoiding position-dependent UI fixtures.
        u.mouseClicked(u.x+u.w/2.0,u.y+u.h/2.0,0);
    }
    static void openChat(Minecraft mc,SocialClient.Peer peer){
        try{var m=mc.screen.getClass().getDeclaredMethod("chat",SocialClient.Peer.class);m.setAccessible(true);m.invoke(mc.screen,peer);}catch(Exception e){throw new AssertionError("chat action",e);}
    }
    void capture(String scene,int frames,double y0,double y1,IntConsumer change){
        ctx.runOnClient(mc->SmoothCapture.start(scene,frames,y0,y1,change));
        ctx.waitFor(mc->SmoothCapture.finished(),3000);SmoothCapture.complete();
        System.out.println("CV_DEMO_COMPLETE "+scene+" "+frames);
    }
    void orient(){
        ctx.runOnClient(mc->{
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            set("Free Look","View","1");enable("Free Look");
            FreeLookModule.INSTANCE.onActivationKey(true);FreeLookModule.resetOffsets();
        });
    }
    void setupSocial(){
        req(!SocialClient.enabled()&&!SocialClient.shareServer(),"setup must be default opt-in");
        ctx.runOnClient(mc->SocialClient.configure(ORIGIN,mc.getUser().getName())); // explicit fixture consent only
        waitUntil(mc->SocialClient.state().self()!=null&&!SocialClient.state().busy(),"enrollment");
        selfId=SocialClient.state().self().id();
        req(ORIGIN.equals(SocialClient.origin())&&!SocialClient.shareServer(),"wrong service/share default");
        online=Remote.create("MapleGrove");offline=Remote.create("BirchDock");
        online.state(true,"maple.example.org");offline.state(false,null);online.request(selfId);offline.request(selfId);
        for(Remote p:List.of(online,offline)){
            ctx.runOnClient(mc->SocialClient.refreshSoon());
            waitUntil(mc->SocialClient.state().incoming().stream().anyMatch(v->v.id().equals(p.id))&&!SocialClient.state().busy(),"incoming fixture");
            ctx.runOnClient(mc->SocialClient.accept(p.id));
            waitUntil(mc->SocialClient.state().friends().stream().anyMatch(v->v.id().equals(p.id))&&!SocialClient.state().busy(),"accept fixture");
        }
        ctx.runOnClient(mc->SocialClient.refreshSoon());
        waitUntil(mc->SocialClient.state().friends().stream().anyMatch(v->v.id().equals(online.id)&&v.online()&&"maple.example.org".equals(v.server()))&&SocialClient.state().friends().stream().anyMatch(v->v.id().equals(offline.id)&&!v.online()),"online/offline matrix");
    }
    @Override public void runTest(ClientGameTestContext context){
        ctx=context;ctx.waitForScreen(TitleScreen.class);
        req(FabricLoader.getInstance().getModContainer("chromavisuals").orElseThrow().getMetadata().getVersion().getFriendlyString().equals("1.0.0-beta.17-friends.4"),"wrong source");
        ctx.getInput().resizeWindow(864,1536);ctx.waitTicks(5);
        try(TestSingleplayerContext world=ctx.worldBuilder().create()){
            world.getClientLevel().waitForChunksRender();
            ctx.waitFor(mc->mc.level!=null&&mc.player!=null&&mc.screen==null,300);
            var s=world.getServer();
            s.runCommand("gamemode creative @a");s.runCommand("weather clear");
            s.runCommand("time set 5000");s.runCommand("time pause");
            s.runCommand("fill -19 109 -24 19 109 24 minecraft:stone");
            s.runCommand("fill -19 110 -24 19 123 24 minecraft:air");
            s.runCommand("fill -19 110 -24 19 110 24 minecraft:moss_block");
            s.runCommand("fill -3 110 -23 3 110 23 minecraft:polished_tuff");
            for(int x:new int[]{-6,6})for(int z=-18;z<=20;z+=8){
                s.runCommand("fill "+x+" 111 "+z+" "+x+" 114 "+z+" minecraft:dark_oak_log");
                s.runCommand("fill "+(x-2)+" 115 "+(z-2)+" "+(x+2)+" 116 "+(z+2)+" minecraft:azalea_leaves[persistent=true]");
                s.runCommand("setblock "+(x<0?-4:4)+" 111 "+z+" minecraft:stone_brick_wall");
                s.runCommand("setblock "+(x<0?-4:4)+" 112 "+z+" minecraft:lantern");
            }
            for(int z=-20;z<=20;z+=5){
                s.runCommand("setblock -3 110 "+z+" minecraft:sea_lantern");
                s.runCommand("setblock 3 110 "+z+" minecraft:sea_lantern");
            }
            s.runCommand("fill -16 110 -12 -9 110 9 minecraft:water");
            s.runCommand("fill 9 110 -12 16 110 9 minecraft:water");
            s.runCommand("fill -15 111 -22 15 121 -22 minecraft:light_blue_terracotta");
            for(int x=-12;x<=12;x+=4){s.runCommand("fill "+x+" 111 -21 "+x+" 118 -21 minecraft:oxidized_copper");s.runCommand("setblock "+x+" 119 -21 minecraft:ochre_froglight");}
            s.runCommand("tp @a 0.5 111 17.5 180 0");
            ctx.waitFor(mc->mc.player!=null&&Math.abs(mc.player.getY()-111)<.1&&Math.abs(mc.player.getZ()-17.5)<.2,400);
            world.getClientLevel().waitForChunksRender();
            ctx.runOnClient(mc->{
                ModConfig.descriptionsRussian=true;ModConfig.menuSize=0;ModConfig.menuUiScale=1;
                ModConfig.menuBackgroundDim=70;ModConfig.hudEnabled=true;ModConfig.hudInMenu=false;ModConfig.battery=false;
                mc.options.hideGui=false;for(Module m:ModuleManager.all())if(m.isEnabled())m.setEnabled(false);
                enable("Friends");enable("Neon Studio");
                var h=FriendsHudModule.INSTANCE;h.setHudScale(1.7f);h.setHudPosition(14,180);h.showOffline.set(false);
            });
            orient();setupSocial();
            // Scene 1: true cross-server HUD, online-only -> optional offline records.
            ctx.runOnClient(mc->FriendsHudModule.INSTANCE.showOffline.set(false));
            capture("friends-hud",240,-13,14,i->{if(i==120)FriendsHudModule.INSTANCE.showOffline.set(true);});
            req(ctx.computeOnClient(mc->FriendsHudModule.INSTANCE.showOffline.get()),"offline remained disabled");
            // Scene 2: actual incoming and outgoing messages, rendering production SocialScreen.
            online.state(true,"maple.example.org");
            ctx.runOnClient(mc->{SocialClient.refreshSoon();mc.setScreen(new SocialScreen(null));});
            ctx.waitForScreen(SocialScreen.class);ctx.waitTicks(6);
            ctx.runOnClient(mc->{
                req(SocialClient.state().fresh(),"stale demo roster");
                openChat(mc,SocialClient.state().friends().stream().filter(p->p.id().equals(online.id)).findFirst().orElseThrow());
            });
            waitUntil(mc->online.id.equals(SocialClient.chatPeer())&&!SocialClient.state().busy(),"open actual chat");
            ctx.runOnClient(mc->SocialClient.send(online.id,"Уже на другом сервере?"));
            waitUntil(mc->SocialClient.messages().stream().anyMatch(m->m.text().equals("Уже на другом сервере?")),"outgoing chat");
            online.send(selfId,"Да! Встречаемся на спавне.");
            waitUntil(mc->SocialClient.messages().stream().anyMatch(m->m.text().equals("Да! Встречаемся на спавне.")),"remote message");
            capture("friends-chat",240,-14,16,i->{
                if(i==120)SocialClient.send(online.id,"Сейчас буду :)");
            });
            waitUntil(mc->SocialClient.messages().stream().anyMatch(m->m.text().equals("Сейчас буду :)")),"new outgoing in clip");
            ctx.runOnClient(mc->{mc.setScreen(null);SocialClient.disable();module("Friends").setEnabled(false);});
            // Scene 3: actual resource-pack-driven palette in a builder's hand.
            s.runCommand("item replace entity @p weapon.mainhand with minecraft:purple_concrete");
            s.runCommand("item replace entity @p weapon.offhand with minecraft:cyan_concrete");
            ctx.waitTicks(15);
            ctx.runOnClient(mc->{var m=(BlockPaletteModule)module("Block Palette");enable("Block Palette");mc.setScreen(new BlockPaletteScreen(m));});
            ctx.waitForScreen(BlockPaletteScreen.class);
            waitUntil(mc->BlockPalette.ready()&&((java.util.List<?>)field(mc.screen,"results")).size()>=7,"real palette ready");
            // Use the actual Gradient button at the exact cut.
            capture("block-gradient",240,-9,16,i->{if(i==120){
                var b=(UiElement)field(Minecraft.getInstance().screen,"gradientBtn");
                b.mouseClicked(b.x+b.w/2.0,b.y+b.h/2.0,0);
            }});
            req(ctx.computeOnClient(mc->Boolean.TRUE.equals(field(mc.screen,"gradientMode"))&&((java.util.List<?>)field(mc.screen,"results")).size()>=3),"gradient mode");
            ctx.runOnClient(mc->{mc.setScreen(null);module("Block Palette").setEnabled(false);});
            // Scene 4: warm sunset and rainbow. Player faces the opposite direction to the sun.
            s.runCommand("time set 11600");s.runCommand("tp @a 0.5 111 17.5 -90 -12");
            ctx.waitTicks(25);
            ctx.runOnClient(mc->{
                ModConfig.hudEnabled=false;
                set("Rainbow","When","1");set("Rainbow","Brightness","100");enable("Rainbow");
                set("Custom Sky","Custom Sky Color","true");set("Custom Sky","Sky Color","255,176,139,255,c");
                set("Custom Sky","Aurora","false");set("Custom Sky","Extra Stars","false");enable("Custom Sky");
            });
            capture("rainbow",240,-16,12,i->{if(i==120)set("Custom Sky","Sky Color","113,176,255,255,c");});
            ctx.runOnClient(mc->{module("Rainbow").setEnabled(false);module("Custom Sky").setEnabled(false);});
        }
        ctx.waitFor(mc->mc.level==null&&mc.player==null,200);
        System.out.println("CV_ALL_NIGHT_DEMOS_COMPLETE");
    }
}
