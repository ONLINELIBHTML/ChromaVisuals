package net.developer.chromavisuals.client.gui;
import java.util.*;
import java.nio.file.*;
import java.util.function.*;
import java.util.concurrent.atomic.AtomicBoolean;
import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.ModuleManager;
import net.developer.chromavisuals.api.module.HudDraggable;
import net.developer.chromavisuals.api.module.Setting;
import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.ColorSetting;
import net.developer.chromavisuals.friends.*;
import net.developer.chromavisuals.config.ModuleConfigStore;
import net.developer.chromavisuals.client.gui.components.*;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.ChatScreen;
import org.lwjgl.glfw.GLFW;

public final class FriendsFunctional implements FabricClientGameTest {
    private ClientGameTestContext ctx;
    private static final String ABSENT="DemoOffline";
    private Path configDir=FabricLoader.getInstance().getConfigDir().resolve("chromavisuals");
    private static final Path OUT=Path.of(System.getenv("CV_FRIENDS_QA"));
    private String live;
    private static Module mod(){return ModuleManager.all().stream().filter(m->m.name().equals("Friends")).findFirst().orElseThrow();}
    private static HudDraggable hud(){return (HudDraggable)mod();}
    private static Setting setting(String name){return mod().settings().stream().filter(s->s.name().equals(name)).findFirst().orElseThrow(()->new AssertionError(name));}
    private static BooleanSetting offline(){return (BooleanSetting)setting("Show offline");}
    private static ColorSetting color(boolean on){return (ColorSetting)setting(on?"Online color":"Offline color");}
    private void shot(String name) {
        AtomicBoolean done=new AtomicBoolean();
        ctx.waitTicks(4);
        ctx.runOnClient(mc->Screenshot.takeScreenshot(mc.getMainRenderTarget(),image->{
            try(image){Files.createDirectories(OUT);image.writeToFile(OUT.resolve(name+".png"));done.set(true);}
            catch(Exception e){throw new AssertionError(e);}
        }));
        ctx.waitFor(mc->done.get(),100);
    }
    private void russianShot(String name){
        ctx.runOnClient(mc->{ModConfig.descriptionsRussian=true;menu().requestRebuild();});ctx.waitTicks(5);shot(name);
        ctx.runOnClient(mc->{ModConfig.descriptionsRussian=false;menu().requestRebuild();});ctx.waitTicks(5);
    }
    private void enterMenu(){
        ctx.getInput().pressKey(GLFW.GLFW_KEY_J);
        ctx.waitForScreen(MyModMenuScreen.class);ctx.waitTicks(8);
    }
    private void openDetails(){
        enterMenu();
        clickFixed(e->e==read(menu(),"search"));
        ctx.getInput().typeChars("Friends");ctx.waitTicks(5);
        if(!ctx.computeOnClient(mc->mod().isEnabled())) {
            clickScrolled(e->card(e,"Friends"),e->new XY(e.x+10,e.y+e.h/2));
            require(ctx.computeOnClient(mc->mod().isEnabled()),"card enable failed");
        }
        clickScrolled(e->card(e,"Friends"),e->new XY(e.x+e.w-16,e.y+e.h/2));
        require(ctx.computeOnClient(mc->read(menu(),"openModule")==mod()),"settings not opened");
    }
    private void closeMenu(){
        if(ctx.computeOnClient(mc->mc.screen instanceof FriendsScreen)){ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);ctx.waitTicks(5);}
        ctx.getInput().pressKey(GLFW.GLFW_KEY_J);ctx.waitFor(mc->mc.screen==null,80);
    }
    private void openManager(){
        clickScrolled(e->button(e,"Manage friends"),FriendsFunctional::center);
        ctx.waitForScreen(FriendsScreen.class);ctx.waitTicks(6);
    }
    private void add(String name){
        clickFixed(e->e instanceof TextField);
        ctx.getInput().typeChars(name);ctx.waitTicks(3);
        ctx.getInput().pressKey(GLFW.GLFW_KEY_ENTER);ctx.waitTicks(5);
    }
    private void swatch(boolean online,int index){
        clickScrolled(e->e instanceof Widgets.ColorRow && read(e,"setting")==color(online),e->{
            int side=e.x+96, width=Math.max(60,e.x+e.w-12-side);
            int per=Math.max(1,(width+4)/15);
            return new XY(side+(index%per)*15+5,e.y+78+(index/per)*15+5);
        });
    }
    private void hudSnapshot(String label) {
        ctx.waitTicks(5);
        ctx.runOnClient(mc->{
            var w=mc.getWindow();var h=hud();
            System.out.printf("CV_FRIENDS_HUD %s region=%d,%d,%d,%d canvas=%d,%d rgb=%06x,%06x%n",label,h.hudDrawX(),h.hudDrawY(),h.hudWidth(),h.hudHeight(),w.getGuiScaledWidth(),w.getGuiScaledHeight(),color(true).rgbHex()&0xffffff,color(false).rgbHex()&0xffffff);
        });
        shot(label);
    }
    @Override public void runTest(ClientGameTestContext context) {
        ctx=context;ctx.waitForScreen(TitleScreen.class);
        ctx.getInput().resizeWindow(1280,720);ctx.waitTicks(5);
        try(TestSingleplayerContext world=ctx.worldBuilder().create()){
            world.getClientLevel().waitForChunksRender();
            ctx.waitFor(mc->mc.level!=null && mc.player!=null && mc.screen==null && mc.getConnection()!=null && !mc.getConnection().getListedOnlinePlayers().isEmpty(),300);
            live=ctx.computeOnClient(mc->mc.getConnection().getListedOnlinePlayers().iterator().next().getProfile().name());
            ctx.runOnClient(mc->{ModConfig.descriptionsRussian=false;ModConfig.menuSize=0;ModConfig.menuUiScale=1;ModConfig.dock=0;});
            require(ctx.computeOnClient(mc->Friends.book().size()==0 && !offline().get()),"fresh install not clean/online-only");
            require(ctx.computeOnClient(mc->{var on=color(true);var off=color(false);return on.g()>on.r() && on.g()>on.b() && Math.max(off.r(),Math.max(off.g(),off.b()))-Math.min(off.r(),Math.min(off.g(),off.b()))<=24;}),"unexpected defaults");
            openDetails();openManager();add(live);add(ABSENT);
            require(ctx.computeOnClient(mc->Friends.book().size()==2 && Friends.book().rows(false).size()==1 && Friends.book().rows(false).get(0).name().equalsIgnoreCase(live)),"on-server versus not on this server");
            require(ctx.computeOnClient(mc->items(menu()).stream().filter(e->named(e,"FriendRow")).count()==1),"manager default filter");
            clickFixed(e->e instanceof Widgets.ToggleRow);ctx.waitTicks(3);
            require(ctx.computeOnClient(mc->items(menu()).stream().filter(e->named(e,"FriendRow")).count()==2),"manager offline visibility");
            require(ctx.computeOnClient(mc->!"Added. Offline friends are hidden.".equals(read(menu(),"status"))),"stale filter help after enabling offline");
            shot("manager"); russianShot("manager-ru");clickFixed(e->e instanceof Widgets.ToggleRow);
            closeMenu();hudSnapshot("online-default");int one=ctx.computeOnClient(mc->hud().hudHeight());
            openDetails();clickScrolled(e->e instanceof Widgets.ToggleRow && "Show offline".equals(read(e,"name")),FriendsFunctional::center);
            require(ctx.computeOnClient(mc->offline().get()),"show offline toggle");
            closeMenu();hudSnapshot("both-default");require(ctx.computeOnClient(mc->hud().hudHeight()>one),"offline nickname did not add a HUD row");
            openDetails();swatch(true,4);swatch(false,2);
            require(ctx.computeOnClient(mc->color(true).rgbHex()==0xFF3B5C && color(false).rgbHex()==0x5C6070),"palette controls");
            closeMenu();hudSnapshot("both-custom");
            drag();
            ctx.runOnClient(mc->{
                int x=hud().hudX(),y=hud().hudY();boolean visible=offline().get();int on=color(true).rgbHex(),off=color(false).rgbHex();
                hud().setHudPosition(0,0);offline().set(false);color(true).setRgb(0x010203);color(false).setRgb(0x040506);
                ModuleConfigStore.load();
                require(hud().hudX()==x && hud().hudY()==y && offline().get()==visible && color(true).rgbHex()==on && color(false).rgbHex()==off,"config round trip");
                require(new FriendBook(configDir.resolve("friends.json")).size()==2,"fresh book did not persist both");
            });
            System.out.println("CV_FRIENDS_SETTINGS_PASS");
            openDetails();openManager();removeAbsent();
            require(ctx.computeOnClient(mc->Friends.book().size()==1 && Friends.book().rows(true).get(0).name().equalsIgnoreCase(live)),"remove wrong record");
            closeMenu();
            social();
        }
        ctx.waitFor(mc->mc.player==null && mc.level==null,200);
        ctx.waitFor(mc->Friends.book().size()==1 && Friends.book().onlineCount()==0,120);
        System.out.println("CV_FRIENDS_DISCONNECT_PASS");
    }
    /** Second party is a fresh ordinary account with its own bearer, independent of the Minecraft client. */
    private record Remote(String origin,String id,String token) {
        static com.google.gson.JsonObject io(String origin,String token,String path,Map<String,Object> data) {
            try {
                // Fixed test loopback only; no global website is contacted and no bearer is logged.
                if (!"http://127.0.0.1:18747".equals(origin)) throw new AssertionError("unexpected test relay");
                var h=java.net.http.HttpRequest.newBuilder(java.net.URI.create(origin+"/v1/"+path)).timeout(java.time.Duration.ofSeconds(3));
                if(token!=null)h.header("Authorization","Bearer "+token);
                if(data==null)h.GET();else h.header("Content-Type","application/json").POST(java.net.http.HttpRequest.BodyPublishers.ofString(new com.google.gson.Gson().toJson(data)));
                var r=java.net.http.HttpClient.newBuilder().followRedirects(java.net.http.HttpClient.Redirect.NEVER).build()
                        .send(h.build(),java.net.http.HttpResponse.BodyHandlers.ofString());
                require(r.statusCode()/100==2,"test peer operation failed: "+path.split("\\?")[0]+" "+r.statusCode());
                return com.google.gson.JsonParser.parseString(r.body()).getAsJsonObject();
            } catch(Exception e){throw new AssertionError("test peer: "+e.getClass().getSimpleName());}
        }
        static Remote register(String origin) {
            var o=io(origin,null,"register",Map.of("name","MapleGrove"));
            return new Remote(origin,o.get("id").getAsString(),o.get("token").getAsString());
        }
        void request(String a){io(origin,token,"request",Map.of("id",a));}
        void location(String place){io(origin,token,"presence",Map.of("online",true,"shareServer",true,"server",place));}
        void offline(){io(origin,token,"presence",Map.of("online",false,"shareServer",false));}
        void send(String a,String msg){io(origin,token,"messages",Map.of("id",a,"text",msg));}
        boolean received(String a,String msg){for(var m:io(origin,token,"messages?peer="+a+"&after=0",null).getAsJsonArray("messages"))if(m.getAsJsonObject().get("text").getAsString().equals(msg))return true;return false;}
        void remove(String a){io(origin,token,"remove",Map.of("id",a));}
    }
    private void until(java.util.function.BooleanSupplier ready,String stage) {
        long limit=System.nanoTime()+70_000_000_000L;
        while (!ready.getAsBoolean()) {
            require(System.nanoTime()<limit,stage+" timed out: "+ctx.computeOnClient(mc->SocialClient.state().error()) );
            ctx.waitTicks(3);
        }
    }
    private void enterScrolledField(String hint,String val) {
        clickScrolled(e->e instanceof TextField && hint.equals(read(e,"hint")),FriendsFunctional::center);
        String old=ctx.computeOnClient(mc->((TextField)find(items(menu()),e->e instanceof TextField && hint.equals(read(e,"hint")))).value());
        if(!old.isEmpty()) {
            ctx.getInput().pressKey(GLFW.GLFW_KEY_END);
            for(int i=0;i<old.length();i++)ctx.getInput().pressKey(GLFW.GLFW_KEY_BACKSPACE);
        }
        ctx.getInput().typeChars(val);ctx.waitTicks(4);
        require(ctx.computeOnClient(mc->val.equals(((TextField)find(items(menu()),e->e instanceof TextField && hint.equals(read(e,"hint")))).value())),"field mismatch");
    }
    private void enterFixedField(String hint,String value) {
        clickFixed(e->e instanceof TextField && hint.equals(read(e,"hint")));
        var previous=ctx.computeOnClient(mc->((TextField)find(menu().fixed,e->e instanceof TextField && hint.equals(read(e,"hint")))).value());
        ctx.getInput().pressKey(GLFW.GLFW_KEY_END);
        for(int i=0;i<previous.length();i++)ctx.getInput().pressKey(GLFW.GLFW_KEY_BACKSPACE);
        ctx.getInput().typeChars(value);ctx.waitTicks(4);
        require(ctx.computeOnClient(mc->value.equals(((TextField)find(menu().fixed,e->e instanceof TextField && hint.equals(read(e,"hint")))).value())),"fixed request field mismatch");
    }
    private void social() {
        final String origin="http://127.0.0.1:18747";
        ctx.runOnClient(mc->{color(true).setRgb(0x5BDE8B);color(false).setRgb(0x9DA3AF);});
        require(ctx.computeOnClient(mc->!SocialClient.enabled()),"relay enabled before consent");
        openDetails();clickScrolled(e->button(e,"Chroma Social"),FriendsFunctional::center);
        ctx.waitForScreen(SocialScreen.class);ctx.waitTicks(5);
        final String official="https://chroma-social.zeevbac2.workers.dev";
        final String gameName=ctx.computeOnClient(mc->mc.getUser().getName());
        final Path privateFile=FabricLoader.getInstance().getGameDir().resolve(".chromavisuals-private").resolve("social.json");
        require(ctx.computeOnClient(mc->items(menu()).stream().noneMatch(e->e instanceof TextField)), "normal menu exposes URL or manual nickname");
        require(ctx.computeOnClient(mc->gameName.equals(read(find(items(menu()),e->named(e,"NicknameCard")),"nickname"))), "session Minecraft name not displayed");
        require(ctx.computeOnClient(mc->!SocialClient.enabled() && SocialClient.origin().isEmpty() && SocialClient.state().self()==null && !SocialClient.state().busy() && !Files.exists(privateFile)), "opening UI enrolled without consent");
        shot("social-setup");russianShot("social-setup-ru");
        clickScrolled(e->button(e,"Advanced settings"),FriendsFunctional::center);ctx.waitTicks(5);
        require(ctx.computeOnClient(mc->official.equals(((TextField)find(items(menu()),e->e instanceof TextField && "https://…".equals(read(e,"hint")))).value())), "official relay missing in advanced");
        enterScrolledField("https://…",origin);
        clickScrolled(e->button(e,"Hide advanced settings"),FriendsFunctional::center);ctx.waitTicks(5);
        require(ctx.computeOnClient(mc->!SocialClient.enabled()&&SocialClient.state().self()==null&&!Files.exists(privateFile)&&items(menu()).stream().noneMatch(e->e instanceof TextField)), "default setup exposed fields or enrolled");
        System.out.println("CV_FRIENDS_LIVE_DEFAULT_PASS nickname preview and hidden advanced address; no enrollment until consent");
        clickScrolled(e->button(e,"Connect to Chroma Social"),FriendsFunctional::center);
        until(()->ctx.computeOnClient(mc->SocialClient.state().self()!=null && !SocialClient.state().busy()),"real registration");
        require(ctx.computeOnClient(mc->origin.equals(SocialClient.origin())&&Files.exists(privateFile)&&gameName.equals(SocialClient.state().self().name())), "explicit connect must use chosen localhost and game nickname");
        require(ctx.computeOnClient(mc->!SocialClient.shareServer()),"server sharing must default off");
        final String me=ctx.computeOnClient(mc->SocialClient.state().self().id());
        Remote b=Remote.register(origin);
        b.location("sky.maple.example.org:25566");
        var d1=Remote.io(origin,null,"register",Map.of("name","DuplicateDemo"));
        Remote.io(origin,null,"register",Map.of("name","duplicatedemo"));
        clickFixed(e->e instanceof Widgets.Button && read(e,"label").toString().startsWith("Requests"));ctx.waitTicks(5);
        require(ctx.computeOnClient(mc->menu().fixed.stream().noneMatch(e->e instanceof TextField&&"Public friend code".equals(read(e,"hint")))), "friend code field defaulted");
        shot("social-nick-request");russianShot("social-nick-request-ru");
        enterFixedField("Minecraft nickname","DuplicateDemo");clickFixed(e->button(e,"Request"));
        until(()->ctx.computeOnClient(mc->!SocialClient.state().busy()&&"ambiguous_name".equals(SocialClient.state().error())),"ambiguous name guarded");
        require(ctx.computeOnClient(mc->SocialClient.state().outgoing().isEmpty()), "ambiguous name selected an account");
        clickScrolled(e->button(e,"Advanced · friend code"),FriendsFunctional::center);ctx.waitTicks(5);
        String chosen=d1.get("id").getAsString();enterFixedField("Public friend code",chosen);clickFixed(e->button(e,"Request"));
        until(()->ctx.computeOnClient(mc->!SocialClient.state().busy()&&SocialClient.state().outgoing().stream().anyMatch(q->q.id().equals(chosen))),"explicit code fallback");
        clickScrolled(e->button(e,"Cancel invitation"),FriendsFunctional::center);
        until(()->ctx.computeOnClient(mc->!SocialClient.state().busy()&&SocialClient.state().outgoing().isEmpty()),"cancel code invite");
        clickScrolled(e->button(e,"Use Minecraft nickname"),FriendsFunctional::center);ctx.waitTicks(5);
        enterFixedField("Minecraft nickname","maplegrove");clickFixed(e->button(e,"Request"));
        until(()->ctx.computeOnClient(mc->!SocialClient.state().busy()&&SocialClient.state().outgoing().stream().anyMatch(q->q.id().equals(b.id()))),"case insensitive nickname request");
        require(ctx.computeOnClient(mc->SocialClient.state().friends().isEmpty()),"pending name request leaked into roster");
        clickScrolled(e->button(e,"Cancel invitation"),FriendsFunctional::center);
        until(()->ctx.computeOnClient(mc->!SocialClient.state().busy()&&SocialClient.state().outgoing().isEmpty()),"cancel normal invite");
        System.out.println("CV_FRIENDS_NICKNAME_PASS exact case-insensitive name, ambiguity blocked, deliberate code fallback");
        b.request(me);
        until(()->ctx.computeOnClient(mc->SocialClient.state().incoming().stream().anyMatch(p->p.id().equals(b.id()))),"request notification");
        // The async client snapshot can become visible before the next render builds its clickable row.
        ctx.waitFor(mc -> mc.screen instanceof SocialScreen socialScreen && items(socialScreen).stream()
                .anyMatch(e -> e.visible && e.enabled && button(e,"Accept")), 100);
        clickScrolled(e->button(e,"Accept"),FriendsFunctional::center);
        until(()->ctx.computeOnClient(mc->!SocialClient.state().busy() && SocialClient.state().friends().stream().anyMatch(p->p.id().equals(b.id()) && p.online() && "sky.maple.example.org:25566".equals(p.server()))),"cross-server friend");
        clickFixed(e->button(e,"Friends"));ctx.waitTicks(5);
        shot("social-roster");russianShot("social-roster-ru");
        ctx.runOnClient(mc->{
            var e=find(items(menu()),x->named(x,"Identity") && ((SocialClient.Peer)read(x,"person")).id().equals(b.id()));
            var a1=pixel(menu(),new XY(e.x+86,e.y+14));var a2=pixel(menu(),new XY(e.x+Math.min(e.w-10,260),e.y+27));
            System.out.printf("CV_PRIVACY_SERVER_CROP %d,%d,%d,%d%n",Math.round(a1.x()),Math.round(a1.y()),Math.round(a2.x()),Math.round(a2.y()));
            module("Streamer Mode").setEnabled(true);
            require(net.developer.chromavisuals.module.overview.StreamerModeModule.hideServer(),"streamer privacy fixture");
        });
        shot("social-streamer-hidden");
        ctx.runOnClient(mc->module("Streamer Mode").setEnabled(false));ctx.waitTicks(3);
        ctx.getInput().pressKey(GLFW.GLFW_KEY_J);ctx.waitFor(mc->mc.screen==null,100);
        // The fresh local and global module use the same color controls; return them to defaults for these captures.
        ctx.runOnClient(mc->{color(true).setRgb(0x5BDE8B);color(false).setRgb(0x9DA3AF);});
        shot("social-hud");
        openDetails();clickScrolled(e->button(e,"Chroma Social"),FriendsFunctional::center);ctx.waitForScreen(SocialScreen.class);ctx.waitTicks(5);
        clickScrolled(e->named(e,"Identity") && ((SocialClient.Peer)read(e,"person")).id().equals(b.id()),FriendsFunctional::center);
        until(()->ctx.computeOnClient(mc->b.id().equals(SocialClient.chatPeer()) && !SocialClient.state().busy()),"chat opening");
        String fromClient="Hi from CedarTown!";
        clickFixed(e->e==read(menu(),"compose"));ctx.getInput().typeChars(fromClient);ctx.waitTicks(3);
        clickFixed(e->button(e,"Send"));
        until(()->ctx.computeOnClient(mc->SocialClient.messages().stream().anyMatch(m->m.text().equals(fromClient))),"sent message acknowledged");
        require(b.received(me,fromClient),"other participant never received");
        String reply="Привет из другого мира!";
        b.send(me,reply);
        until(()->ctx.computeOnClient(mc->SocialClient.messages().stream().anyMatch(m->m.text().equals(reply)) && items(menu()).stream().filter(e->named(e,"Bubble")).count()>=2),"reply not rendered");
        shot("social-chat");russianShot("social-chat-ru");
        try {
            var saved=com.google.gson.JsonParser.parseString(Files.readString(privateFile)).getAsJsonObject();
            String token=saved.getAsJsonObject("accounts").getAsJsonObject(origin).get("token").getAsString();
            Remote.io(origin,token,"account/name",Map.of("name","OldPreviewNick"));
        } catch(Exception e){throw new AssertionError("local fixture rename");}
        clickFixed(e->button(e,"Friends"));ctx.waitTicks(5);
        clickFixed(e->button(e,"Privacy"));ctx.waitTicks(5);
        until(()->ctx.computeOnClient(mc->"OldPreviewNick".equals(SocialClient.state().self().name()) && items(menu()).stream().anyMatch(e->button(e,"Use current Minecraft nickname"))),"legacy nickname update button");
        require(ctx.computeOnClient(mc->me.equals(SocialClient.state().self().id())&&SocialClient.state().friends().stream().anyMatch(p->p.id().equals(b.id()))),"legacy name broke friendship");
        clickScrolled(e->button(e,"Use current Minecraft nickname"),FriendsFunctional::center);
        until(()->ctx.computeOnClient(mc->!SocialClient.state().busy()&&gameName.equals(SocialClient.state().self().name())&&gameName.equals(SocialClient.savedDisplayName(origin))),"explicit update to actual game nickname");
        require(ctx.computeOnClient(mc->me.equals(SocialClient.state().self().id())&&SocialClient.state().friends().stream().anyMatch(p->p.id().equals(b.id()))),"rename changed identity or friendship");
        clickFixed(e->button(e,"Friends"));ctx.waitTicks(5);
        clickScrolled(e->named(e,"Identity") && ((SocialClient.Peer)read(e,"person")).id().equals(b.id()),FriendsFunctional::center);
        until(()->ctx.computeOnClient(mc->SocialClient.messages().stream().anyMatch(m->m.text().equals(reply))&&SocialClient.messages().stream().anyMatch(m->m.text().equals(fromClient))),"rename retained chat");
        System.out.println("CV_FRIENDS_RENAME_PASS explicit current game nickname, same ID, friends/messages retained and local name persisted");
        ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);ctx.waitTicks(6);
        if(ctx.computeOnClient(mc->"CHAT".equals(String.valueOf(read(menu(),"page"))))){ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);ctx.waitTicks(6);}
        if(ctx.computeOnClient(mc->offline().get()))
            clickScrolled(e->e instanceof Widgets.ToggleRow,FriendsFunctional::center);
        b.offline();
        until(()->ctx.computeOnClient(mc->SocialClient.state().fresh()&&SocialClient.state().friends().stream().anyMatch(p->p.id().equals(b.id())&&!p.online()&&p.server()==null)
                  && items(menu()).stream().noneMatch(e->named(e,"Identity"))),"offline peer and stale server not hidden");
        clickScrolled(e->e instanceof Widgets.ToggleRow,FriendsFunctional::center);
        until(()->ctx.computeOnClient(mc->items(menu()).stream().anyMatch(e->named(e,"Identity")&& ((SocialClient.Peer)read(e,"person")).id().equals(b.id()))),"opt-in offline roster missing");
        shot("social-offline");
        clickScrolled(e->named(e,"Identity") && ((SocialClient.Peer)read(e,"person")).id().equals(b.id()),FriendsFunctional::center);
        until(()->ctx.computeOnClient(mc->b.id().equals(SocialClient.chatPeer()) && SocialClient.messages().size()>=2),"offline peer chat");
        System.out.println("CV_FRIENDS_GLOBAL_HUD_PASS: game HUD, remote offline filtering and online-only server visibility");
        clickFixed(e->e==read(menu(),"compose"));ctx.getInput().typeChars("Undelivered local draft");ctx.waitTicks(3);
        var before=ctx.computeOnClient(mc->SocialClient.state());
        ctx.runOnClient(mc->SocialClient.refreshSoon());
        until(()->ctx.computeOnClient(mc->SocialClient.state()!=before&&SocialClient.state().fresh()),"fresh baseline before revocation");
        b.remove(me);
        clickFixed(e->button(e,"Send"));
        until(()->ctx.computeOnClient(mc->"not_friends".equals(SocialClient.state().error())&&!SocialClient.state().busy()),"denied send did not report revoked relation");
        until(()->ctx.computeOnClient(mc->SocialClient.state().friends().isEmpty() && !"CHAT".equals(String.valueOf(read(menu(),"page"))) && items(menu()).stream().noneMatch(e->named(e,"Bubble"))),"revoked conversation remained visible");
        require(ctx.computeOnClient(mc->SocialClient.chatPeer().isEmpty()&&SocialClient.messages().isEmpty()&&((Map<?,?>)read(menu(),"drafts")).isEmpty()),"denied send left draft or private history");
        System.out.println("CV_FRIENDS_REVOKED_SEND_PASS: two actual parties; revoked message, roster, bubbles and local draft cleared");
        System.out.println("CV_FRIENDS_GLOBAL_PASS: opt-in, pending + accepted, peer/server, actual bidirectional UI/receipt and live revocation");
        // Invalidate only the synthetic loopback account; no public service or real credential.
        clickFixed(e->button(e,"Privacy"));
        until(()->ctx.computeOnClient(mc->"ACCOUNT".equals(String.valueOf(read(menu(),"page")))
                && items(menu()).stream().anyMatch(e->button(e,"Disconnect (keep account)"))),"account screen before rejection");
        require(ctx.computeOnClient(mc->!SocialClient.canForgetRejectedAccount()
                && items(menu()).stream().noneMatch(e->button(e,"Forget invalid local profile…"))),"recovery unexpectedly available for valid login");
        try {
            var saved=com.google.gson.JsonParser.parseString(Files.readString(privateFile)).getAsJsonObject();
            String token=saved.getAsJsonObject("accounts").getAsJsonObject(origin).get("token").getAsString();
            Remote.io(origin,token,"account/delete",Map.of("confirm","DELETE"));
        } catch(Exception e){throw new AssertionError("synthetic account revocation");}
        ctx.runOnClient(mc->SocialClient.refreshSoon());
        until(()->ctx.computeOnClient(mc->SocialClient.canForgetRejectedAccount()&&SocialClient.state().self()==null
                && items(menu()).stream().anyMatch(e->button(e,"Forget invalid local profile…")&&e.visible&&e.enabled)),"recovery action after authenticated rejection");
        require(ctx.computeOnClient(mc->gameName.equals(SocialClient.savedDisplayName(origin))),"rejected identity silently discarded");
        clickScrolled(e->button(e,"Forget invalid local profile…"),FriendsFunctional::center);
        until(()->ctx.computeOnClient(mc->items(menu()).stream().anyMatch(e->button(e,"Keep profile")&&e.visible&&e.enabled)
                && items(menu()).stream().anyMatch(e->button(e,"Forget locally")&&e.visible&&e.enabled)),"explicit local reset confirmation");
        shot("social-recovery-confirm");
        clickScrolled(e->button(e,"Keep profile"),FriendsFunctional::center);
        until(()->ctx.computeOnClient(mc->items(menu()).stream().anyMatch(e->button(e,"Forget invalid local profile…")&&e.visible&&e.enabled)),"return after keep profile");
        require(ctx.computeOnClient(mc->SocialClient.enabled()&&SocialClient.canForgetRejectedAccount()
                && gameName.equals(SocialClient.savedDisplayName(origin))),"cancel lost rejected profile");
        clickScrolled(e->button(e,"Forget invalid local profile…"),FriendsFunctional::center);
        until(()->ctx.computeOnClient(mc->items(menu()).stream().anyMatch(e->button(e,"Forget locally")&&e.visible&&e.enabled)),"reopen local reset confirmation");
        clickScrolled(e->button(e,"Forget locally"),FriendsFunctional::center);
        until(()->ctx.computeOnClient(mc->!SocialClient.enabled()&&SocialClient.state().self()==null
                && SocialClient.savedDisplayName(origin).isEmpty()&&!SocialClient.canForgetRejectedAccount()
                && items(menu()).stream().anyMatch(e->button(e,"Connect to Chroma Social")&&e.visible&&e.enabled)),"confirmed local reset");
        ctx.waitTicks(10);
        require(ctx.computeOnClient(mc->!SocialClient.enabled()&&SocialClient.state().self()==null),"local reset auto-enrolled user");
        clickScrolled(e->button(e,"Connect to Chroma Social"),FriendsFunctional::center);
        until(()->ctx.computeOnClient(mc->SocialClient.state().fresh()&&SocialClient.state().self()!=null
                && !SocialClient.state().busy()&&gameName.equals(SocialClient.state().self().name())),"separate consent for replacement profile");
        require(ctx.computeOnClient(mc->!me.equals(SocialClient.state().self().id())&&!SocialClient.shareServer()
                && origin.equals(SocialClient.origin())&&gameName.equals(SocialClient.savedDisplayName(origin))),"replacement profile identity/privacy/persistence");
        System.out.println("CV_FRIENDS_RECOVERY_PASS: 401 on synthetic account, cancellation kept profile, explicit local reset, new consent and ID");
        ctx.getInput().pressKey(GLFW.GLFW_KEY_J);ctx.waitFor(mc->mc.screen==null,100);
    }

    private void removeAbsent() {
        clickScrolled(e->named(e,"FriendRow") && ((FriendBook.Row)read(e,"row")).name().equals(ABSENT),
            e->new XY(e.x+e.w-30,e.y+12));
    }
    private void drag() {
        // The HUD editor polls real GLFW, not the vanilla event callback fed by Fabric's input helper.
        // Move the actual Xvfb pointer so press/grab/move/release and save run in production code.
        ctx.getInput().pressKey(GLFW.GLFW_KEY_T);ctx.waitForScreen(ChatScreen.class);ctx.waitTicks(5);
        int[] geo=ctx.computeOnClient(mc->{
            var win=mc.getWindow(); long id=win.handle();
            GLFW.glfwShowWindow(id); GLFW.glfwFocusWindow(id);
            int[] ax={0},ay={0},w={0},h={0};
            GLFW.glfwGetWindowPos(id,ax,ay);GLFW.glfwGetWindowSize(id,w,h);
            return new int[]{ax[0],ay[0],w[0],h[0],win.getGuiScaledWidth(),win.getGuiScaledHeight(),hud().hudDrawX(),hud().hudDrawY(),hud().hudWidth(),hud().hudHeight()};
        });
        boolean found=false;int px=0,py=0;
        outer: for (int fy:new int[]{6,16,24}) for(int fx:new int[]{8,40,90,125}){
            if(fx>=geo[8]||fy>=geo[9]) continue;
            px=geo[6]+fx;py=geo[7]+fy;mouse(geo,px,py);ctx.waitTicks(3);
            if (ctx.computeOnClient(mc->readStatic(net.developer.chromavisuals.client.HudEditor.class,"hovered")==hud())) {found=true;break outer;}
        }
        require(found,"no selectable point inside friends HUD "+Arrays.toString(geo));
        int destX=Math.max(10,geo[4]/2-geo[8]/2),destY=Math.max(20,geo[5]*2/3-geo[9]/2);
        cmd("mousedown","1");
        try {
            ctx.waitTicks(4);
            require(ctx.computeOnClient(mc->readStatic(net.developer.chromavisuals.client.HudEditor.class,"dragging")==hud()),"GLFW did not grab friends");
            mouse(geo,px+destX-geo[6],py+destY-geo[7]);ctx.waitTicks(6);
        } finally {cmd("mouseup","1");}
        ctx.waitTicks(6);
        require(ctx.computeOnClient(mc->Math.abs(hud().hudX()-destX)<=5 && Math.abs(hud().hudY()-destY)<=5 && readStatic(net.developer.chromavisuals.client.HudEditor.class,"dragging")==null),"drag landed outside target");
        System.out.println("CV_FRIENDS_DRAG_PASS "+geo[6]+","+geo[7]+" -> "+destX+","+destY);
        ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);ctx.waitFor(mc->mc.screen==null,80);hudSnapshot("moved");
    }
    private static Object readStatic(Class<?> c,String name){try{var f=c.getDeclaredField(name);f.setAccessible(true);return f.get(null);}catch(Exception e){throw new AssertionError(e);}}
    private static void mouse(int[] g,int x,int y){cmd("mousemove",String.valueOf(g[0]+Math.round((x+0.5)*g[2]/g[4])),String.valueOf(g[1]+Math.round((y+0.5)*g[3]/g[5])));}
    private static void cmd(String...args){try{
        var call=new ArrayList<String>();call.add("xdotool");call.addAll(Arrays.asList(args));
        Process p=new ProcessBuilder(call).inheritIO().start();if(p.waitFor()!=0)throw new AssertionError("xdotool "+call);
    }catch(Exception e){throw new AssertionError(e);}}
    private static boolean named(Object o,String n){return o.getClass().getSimpleName().equals(n);}
    private static boolean card(UiElement e,String name){return e instanceof Widgets.ModuleCard && ((Module)read(e,"module")).name().equals(name);}
    private static Module module(String n){return ModuleManager.all().stream().filter(m->m.name().equals(n)).findFirst().orElseThrow();}
    private boolean hasCard(String name){return ctx.computeOnClient(mc->items(menu()).stream().anyMatch(e->card(e,name)));}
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
