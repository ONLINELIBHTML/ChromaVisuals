package qa.friends25;

import com.google.gson.*;
import com.mojang.authlib.GameProfile;
import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.client.gui.*;
import net.developer.chromavisuals.client.gui.components.*;
import net.developer.chromavisuals.friends.*;
import net.developer.chromavisuals.module.hud.FriendsHudModule;
import net.developer.chromavisuals.module.pvp.dummy.DummyServerPlayer;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.world.damagesource.DamageSource;
import org.lwjgl.glfw.GLFW;
import java.lang.reflect.*;
import java.net.URI;
import java.net.http.*;
import java.nio.file.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Predicate;

/** QA-only client. Real Minecraft screens/inputs; only test users in an isolated world and localhost. */
public final class FriendsProof implements FabricClientGameTest {
    static final String HERE="MapleEcho", ABSENT="NightMoss", CLOUD="LunaBirch";
    static final String HELLO="Я на другом сервере. Как слышно?", REPLY="Слышу! Встретимся у портала.";
    ClientGameTestContext ctx;
    String relay;
    Path fixtures=Path.of(System.getenv("CV_RELAY")), proof=Path.of(System.getenv("CV_PROOF"));
    String peerToken;
    Screen parent;
    static void ok(boolean b,String d){if(!b)throw new AssertionError(d);}
    static void data(String s){System.out.println("CHROMA25_NATIVE_DATA "+s);}
    static Field field(Class<?> k,String key){
        for(Class<?> cl=k;cl!=null;cl=cl.getSuperclass())try{
            Field f=cl.getDeclaredField(key);f.setAccessible(true);return f;
        }catch(NoSuchFieldException ignored){}
        throw new AssertionError("Missing field "+k+" / "+key);
    }
    static Object val(Object o,String key){try{return field(o.getClass(),key).get(o);}catch(Exception e){throw new AssertionError(e);}}
    static void set(Object o,String key,Object v){try{field(o.getClass(),key).set(o,v);}catch(Exception e){throw new AssertionError(e);}}
    @SuppressWarnings("unchecked")
    static List<UiElement> items(Object o,String key){return (List<UiElement>)val(o,key);}
    static UiElement find(Screen sc,Predicate<UiElement> pred){
        var all=new ArrayList<>(items(sc,"fixed"));all.addAll(items(val(sc,"scroll"),"items"));
        return all.stream().filter(x->x.visible&&x.enabled&&pred.test(x)).findFirst().orElseThrow(()->new AssertionError(
            "Missing enabled widget on "+sc.getClass().getSimpleName()+"; buttons="+all.stream().filter(x->x instanceof Widgets.Button).map(x->val(x,"label")).toList()));
    }
    void click(Predicate<UiElement> pred){
        ctx.runOnClient(mc->{
            var s=mc.screen;var e=find(s,pred);var scroll=(ScrollView)val(s,"scroll");
            if(items(scroll,"items").contains(e)){
                int top=e.relY,bot=top+e.h,cur=scroll.visibleOffset();
                if(top<cur||bot>cur+scroll.h)scroll.restoreOffset(top-3);
            }
        });
        ctx.waitTicks(3);
        double[] xy=ctx.computeOnClient(mc->{
            var s=mc.screen;var e=find(s,pred);
            float scale=(float)val(s,"ui")*mc.getWindow().getGuiScale();
            double x=e.x+e.w*.5,y=e.y+e.h*.5;
            if(items(val(s,"scroll"),"items").contains(e))ok(((ScrollView)val(s,"scroll")).contains(x,y),"Widget clipped: "+e);
            return new double[]{x*scale,y*scale};
        });
        ctx.getInput().setCursorPos(xy[0],xy[1]);ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
        ctx.waitTicks(4);
    }
    void button(String... names){
        Set<String> labels=Set.of(names);
        click(e->e instanceof Widgets.Button&&labels.contains((String)val(e,"label")));
    }
    void typeField(String text){
        click(e->e instanceof TextField);
        ctx.getInput().typeChars(text);
    }
    void shot(String tag){
        ctx.getInput().setCursorPos(6,6);ctx.waitTicks(15);var done=new AtomicBoolean();
        ctx.runOnClient(mc->Screenshot.takeScreenshot(mc.getMainRenderTarget(),img->{
            try(img){img.writeToFile(proof.resolve(tag+".png"));done.set(true);}catch(Exception e){throw new AssertionError(e);}
        }));ctx.waitFor(mc->done.get(),400);
    }
    void page(Class<? extends Screen> k){ctx.waitFor(mc->k.isInstance(mc.screen),350);}
    void local(){button("Nicknames · TAB","Ники · TAB");page(FriendsScreen.class);}
    void cloud(){button("Cloud chat","Облачный чат");page(SocialScreen.class);}
    String mark(String k){try{return Files.readString(fixtures.resolve(k)).strip();}catch(Exception e){throw new AssertionError(e);}}
    JsonObject api(String path,JsonObject req,String auth,int status){
        try{
            ok(relay.matches("http://127[.]0[.]0[.]1:[1-9][0-9]{0,4}"),"not loopback");
            var b=HttpRequest.newBuilder(URI.create(relay+path)).timeout(Duration.ofSeconds(5)).header("Content-Type","application/json");
            if(auth!=null)b.header("Authorization","Bearer "+auth);
            var response=HttpClient.newHttpClient().send(b.POST(HttpRequest.BodyPublishers.ofString(req.toString())).build(),HttpResponse.BodyHandlers.ofString());
            ok(response.statusCode()==status,"Isolated peer "+path+" expected "+status+" got "+response.statusCode());
            return JsonParser.parseString(response.body()).getAsJsonObject();
        }catch(Exception e){throw new AssertionError("isolated peer HTTP "+path,e);}
    }
    static JsonObject json(Object... kv){
        var o=new JsonObject();
        for(int i=0;i<kv.length;i+=2){String k=(String)kv[i];if(kv[i+1] instanceof Boolean v)o.addProperty(k,v);else o.addProperty(k,(String)kv[i+1]);}
        return o;
    }
    void await(Predicate<SocialClient.Snapshot> p){ctx.waitFor(mc->p.test(SocialClient.state()),1800);}
    static void injectTab(Minecraft mc){
        var server=mc.getSingleplayerServer();ok(server!=null,"integrated server");
        final double x=mc.player.getX(),y=mc.player.getY(),z=mc.player.getZ();
        server.execute(()->{
            // A real TAB entry is broadcast by the embedded server, not a mocked Friends.book() row.
            var bot=DummyServerPlayer.spawn(server,server.overworld(),
                new GameProfile(UUID.fromString("249ea5c2-1df0-46a6-aac1-2e8ab6b0cc0e"),HERE),
                new DummyServerPlayer.Brain(){public void tick(DummyServerPlayer p){}public boolean onDeath(DummyServerPlayer p,DamageSource src){return true;}public boolean knockback(){return false;}},
                x+4,y,z+3,0);
            bot.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
        });
    }
    void checkRoster(){
        ctx.runOnClient(mc->{
            Friends.sync(true);var a=Friends.book().rows(true);var present=Friends.book().rows(false);
            ok(a.size()==2&&present.size()==1,"local roster not exactly two + one visible: "+a);
            ok(a.stream().anyMatch(x->x.online()&&x.name().equals(HERE))&&a.stream().anyMatch(x->!x.online()&&x.name().equals(ABSENT)),"TAB presence");
        });
    }
    void hud(int mode,FriendsHudRoster.Source source,String... expected){
        ctx.runOnClient(mc->{
            try{
                var h=FriendsHudModule.INSTANCE;h.hudSource.setIndex(mode);
                var m=FriendsHudModule.class.getDeclaredMethod("view");m.setAccessible(true);
                var v=(FriendsHudRoster.View)m.invoke(h);
                ok(v.source()==source&&v.rows().stream().map(FriendsHudRoster.Row::name).toList().equals(List.of(expected)),"incorrect HUD projection: "+v);
            }catch(ReflectiveOperationException e){throw new AssertionError(e);}
        });
    }
    void addLocal(String n){typeField(n);button("Save nickname","Сохранить ник");}
    @Override public void runTest(ClientGameTestContext c){
        ctx=c;relay=mark("origin");ctx.waitForScreen(TitleScreen.class);
        try(TestSingleplayerContext world=ctx.worldBuilder().create()){
            world.getClientLevel().waitForChunksRender();
            ctx.waitFor(mc->mc.player!=null&&mc.screen==null,450);
            ctx.runOnClient(mc->{ModConfig.descriptionsRussian=true;mc.options.guiScale().set(2);injectTab(mc);});
            ctx.getInput().resizeWindow(1240,800);
            ctx.waitFor(mc->mc.getConnection()!=null&&mc.getConnection().getListedOnlinePlayers().stream().anyMatch(p->HERE.equals(p.getProfile().name())),700);
            ctx.waitTicks(12);ctx.getInput().pressKey(GLFW.GLFW_KEY_J);page(MyModMenuScreen.class);
            parent=ctx.computeOnClient(mc->mc.screen);button("Друзья","Friends");page(FriendsScreen.class);
            ok(mark("count").equals("0")&&!SocialClient.enabled(),"default entry contacted relay or opted in");
            addLocal(HERE);addLocal(ABSENT);checkRoster();
            ctx.runOnClient(mc->ok(!FriendsHudModule.INSTANCE.showOffline.get(),"expected original online-only filter"));
            click(e->e instanceof Widgets.ToggleRow);checkRoster();
            ctx.runOnClient(mc->ok(FriendsHudModule.INSTANCE.showOffline.get(),"offline filter did not toggle"));
            shot("01-local-tab");hud(0,FriendsHudRoster.Source.TAB,HERE,ABSENT);
            data("J / Friends default Local; real integrated-server TAB guest visible; absent nick hidden until filter enabled; source Auto=TAB.");
            cloud();ctx.waitTicks(20);
            ok(mark("count").equals("0")&&!SocialClient.enabled(),"switching modes contacted relay");
            ok(!Files.exists(net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir().resolve(".chromavisuals-private/social.json")),"credentials file appeared before consent");
            shot("02-cloud-opt-in");hud(2,FriendsHudRoster.Source.SOCIAL_OFF);
            local();checkRoster();cloud();
            data("Open cloud before consent, back to local, then cloud: zero requests and no saved credential.");
            // Only the test service URL is provided by the fixture; connecting uses the actual, explicit UI control.
            ctx.runOnClient(mc->set(mc.screen,"relay",relay));
            button("Подключиться к Chroma Social","Connect to Chroma Social");
            await(s->s.self()!=null&&s.fresh()&&!s.busy());
            var me=SocialClient.state().self().id();
            peerToken=api("/v1/register",json("name",CLOUD),null,201).get("token").getAsString();
            api("/v1/presence",json("online",true,"shareServer",true,"server","atlas.example.org"),peerToken,200);
            button("Заявки","Requests");
            typeField(CLOUD);button("Пригласить","Request");
            await(s->s.outgoing().stream().anyMatch(p->p.name().equals(CLOUD))&&!s.busy());
            ok(SocialClient.state().friends().isEmpty(),"pending invitation became a friendship");
            ok(api("/v1/messages",json("id",me,"text","pre-consent"),peerToken,403).get("error").getAsString().equals("not_friends"),"expected private mutual-only rejection");
            api("/v1/accept",json("id",me),peerToken,200);
            api("/v1/messages",json("id",me,"text",HELLO),peerToken,201);
            button("Друзья","Friends");
            await(s->s.fresh()&&s.friends().stream().anyMatch(p->p.name().equals(CLOUD)&&p.online()&&"atlas.example.org".equals(p.server())));
            ctx.waitTicks(8);shot("03-cloud-friends");
            hud(0,FriendsHudRoster.Source.SOCIAL_READY,CLOUD);hud(1,FriendsHudRoster.Source.TAB,HERE,ABSENT);
            hud(2,FriendsHudRoster.Source.SOCIAL_READY,CLOUD);
            click(e->e.getClass().getSimpleName().equals("Identity")&&(boolean)val(e,"roster"));
            ctx.waitFor(mc->SocialClient.messages().stream().anyMatch(m->m.text().equals(HELLO)),1800);
            typeField(REPLY);button("Отправить","Send");
            ctx.waitFor(mc->SocialClient.messages().stream().anyMatch(m->m.text().equals(REPLY))&&!SocialClient.state().busy(),1800);
            ctx.waitTicks(8);shot("04-cloud-chat");
            data("By-nickname invite; isolated peer DM forbidden with pending invitation; peer accepted; explicit synthetic server sharing and two-way cloud DMs rendered.");
            local();checkRoster();ok(SocialClient.enabled()&&SocialClient.chatPeer().isEmpty(),"mode switch disconnected account or kept chat open");
            ctx.getInput().resizeWindow(780,540);ctx.waitTicks(12);cloud();local();
            ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);ctx.waitFor(mc->mc.screen==parent,450);
            button("Друзья","Friends");page(SocialScreen.class);
            ctx.runOnClient(mc->{SocialClient.disable();mc.setScreen(null);});
            ctx.waitFor(mc->mc.screen==null,450);
            ok(!Files.exists(fixtures.resolve("leaked")),"a local-only nickname was present in a relay request");
            data("Three explicit HUD sources; local still works during cloud session; small-window switch and back parent; opt-in survives mode switch; local-only nicks never appeared in loopback requests.");
        }
        ctx.waitForScreen(TitleScreen.class);
        System.out.println("CHROMA25_NATIVE_PASS");
    }
}
