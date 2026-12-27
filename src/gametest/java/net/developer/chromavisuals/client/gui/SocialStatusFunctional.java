package net.developer.chromavisuals.client.gui;

import com.google.gson.JsonParser;
import com.sun.net.httpserver.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.*;
import java.util.function.*;
import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.client.gui.components.*;
import net.developer.chromavisuals.friends.SocialClient;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import org.lwjgl.glfw.GLFW;

/** QA-only: synthetic loopback relay; no actual account, credentials, or external service. */
public final class SocialStatusFunctional implements FabricClientGameTest {
    private static final String TOKEN="x".repeat(43), ID="aaaaaaaaaaaa";
    private static final AtomicInteger POLLS=new AtomicInteger(),OFFLINE=new AtomicInteger();
    private static final List<Throwable> ERRORS=new java.util.concurrent.CopyOnWriteArrayList<>();
    private static volatile boolean outage;
    private static volatile String playerName;
    private static final Path OUT=Path.of(System.getenv("CV_STATUS_QA"));
    private ClientGameTestContext ctx;
    private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    private void until(BooleanSupplier ready,String stage) {
        long end=System.nanoTime()+55_000_000_000L;
        while(!ready.getAsBoolean()){
            check(System.nanoTime()<end,stage+" timed out; client status "+SocialClient.state().error());
            ctx.waitTicks(4);
        }
    }
    private static void reply(HttpExchange e,int status,String json)throws Exception{
        byte[] bytes=json.getBytes(StandardCharsets.UTF_8);
        e.getResponseHeaders().set("Content-Type","application/json");
        e.sendResponseHeaders(status,bytes.length);e.getResponseBody().write(bytes);
    }
    private static void serve(HttpExchange e){
        try(e){
            var body=JsonParser.parseString(new String(e.getRequestBody().readAllBytes(),StandardCharsets.UTF_8)).getAsJsonObject();
            String path=e.getRequestURI().getPath();
            if(path.equals("/v1/register")){
                check(e.getRequestHeaders().getFirst("Authorization")==null,"unexpected registration authentication");
                playerName=body.get("name").getAsString();
                check(playerName.matches("[A-Za-z0-9_]{1,16}"),"synthetic registration nickname");
                reply(e,200,"{\"id\":\""+ID+"\",\"name\":\""+playerName+"\",\"token\":\""+TOKEN+"\"}");return;
            }
            check(("Bearer "+TOKEN).equals(e.getRequestHeaders().getFirst("Authorization")),"not synthetic relay authentication");
            if(path.equals("/v1/sync")){
                POLLS.incrementAndGet();
                if(outage){reply(e,503,"{\"error\":\"store_unavailable\"}");return;}
                reply(e,200,"{\"self\":{\"id\":\""+ID+"\",\"name\":\""+playerName+"\",\"online\":true},\"friends\":[],\"incoming\":[],\"outgoing\":[],\"blocked\":[],\"messagesError\":null,\"messages\":[]}");return;
            }
            if(path.equals("/v1/presence")){
                check(!body.get("online").getAsBoolean()&&!body.get("shareServer").getAsBoolean()&&body.get("server").isJsonNull(),"not an offline withdrawal");
                OFFLINE.incrementAndGet();reply(e,200,"{\"ok\":true}");return;
            }
            throw new AssertionError("unexpected fixture route "+path);
        }catch(Throwable t){ERRORS.add(t);}
    }
    private static Object read(Object o,String field){
        for(Class<?> c=o.getClass();c!=null;c=c.getSuperclass()){
            try{var f=c.getDeclaredField(field);f.setAccessible(true);return f.get(o);}
            catch(NoSuchFieldException ignored){}
            catch(ReflectiveOperationException ex){throw new AssertionError(ex);}
        }
        throw new AssertionError("missing field "+field);
    }
    private static SocialScreen menu(){return (SocialScreen)Minecraft.getInstance().screen;}
    @SuppressWarnings("unchecked")
    private static List<UiElement> items(){return (List<UiElement>)read(menu().scroll,"items");}
    private static boolean button(UiElement e,String name){return e instanceof Widgets.Button&&name.equals(read(e,"label"));}
    private static String text(UiElement e){return String.join(" ",((List<?>)read(e,"lines")).stream().map(String::valueOf).toList());}
    private static UiElement footer(){return menu().fixed.stream().filter(e->e.getClass().getSimpleName().equals("StatusFooter")).findFirst().orElseThrow();}
    private record Point(double x,double y){}
    private static Point pixel(int x,int y){
        var w=Minecraft.getInstance().getWindow();return new Point(x*menu().ui*w.getWidth()/w.getGuiScaledWidth(),y*menu().ui*w.getHeight()/w.getGuiScaledHeight());
    }
    private void click(Point p){ctx.getInput().setCursorPos(p.x,p.y);ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);ctx.waitTicks(5);}
    private void fixed(String label){
        until(()->ctx.computeOnClient(mc->menu().fixed.stream().anyMatch(e->button(e,label)&&e.visible&&e.enabled)),"fixed "+label);
        click(ctx.computeOnClient(mc->{var e=menu().fixed.stream().filter(q->button(q,label)).findFirst().orElseThrow();return pixel(e.x+e.w/2,e.y+e.h/2);}));
    }
    private void scrolled(Predicate<UiElement> target,String stage){
        until(()->ctx.computeOnClient(mc->items().stream().anyMatch(target)),stage+" widget");
        for(int attempt=0;attempt<12;attempt++){
            Object[] at=ctx.computeOnClient(mc->{
                UiElement e=items().stream().filter(target).findFirst().orElseThrow();
                check(e.visible&&e.enabled,stage+" unavailable");
                var s=menu().scroll;int x=e.x+e.w/2,y=e.y+e.h/2,mid=s.y+s.h/2;
                if(s.contains(x,y)&&y>s.y+1&&y<s.y+s.h-1)return new Object[]{pixel(x,y),0d};
                return new Object[]{pixel(s.x+s.w/2,mid),(mid-y)/34d};
            });
            Point p=(Point)at[0];double move=(double)at[1];
            if(move==0){click(p);return;}
            ctx.getInput().setCursorPos(p.x,p.y);ctx.getInput().scroll(move);ctx.waitTicks(8);
        }
        throw new AssertionError("could not reveal "+stage);
    }
    private void shot(String name){
        ctx.getInput().setCursorPos(3,3);ctx.waitTicks(8);
        AtomicBoolean done=new AtomicBoolean();
        ctx.runOnClient(mc->{
            var e=footer();Point a=pixel(e.x,e.y),b=pixel(e.x+e.w,e.y+e.h);
            System.out.printf("CV_STATUS_RECT %s %d %d %d %d%n",name,(int)a.x,(int)a.y,(int)b.x,(int)b.y);
            Screenshot.takeScreenshot(mc.getMainRenderTarget(),img->{
                try(img){Files.createDirectories(OUT);img.writeToFile(OUT.resolve(name+".png"));done.set(true);}
                catch(Exception ex){throw new AssertionError(ex);}
            });
        });
        ctx.waitFor(mc->done.get(),100);
    }
    private boolean warning(boolean russian){
        return ctx.computeOnClient(mc->items().stream().filter(e->e instanceof Widgets.TextBlock&&((Integer)read(e,"color"))==UiTheme.WARNING).anyMatch(e->{
            String t=text(e);
            return t.contains(russian?"выключен на этот запуск":"off for this game session")&&t.contains(russian?"После перезапуска":"may return after restart")&&e.visible&&
                    e.y>=menu().scroll.y-1&&e.y+e.h<=menu().scroll.y+menu().scroll.h;
        }));
    }
    private static boolean configFlag(Path file,String key,boolean value){
        try{return JsonParser.parseString(Files.readString(file)).getAsJsonObject().get(key).getAsBoolean()==value;}
        catch(Exception ex){throw new AssertionError("fixture config read");}
    }
    private static boolean retained(Path file,String origin){
        try{return ID.equals(JsonParser.parseString(Files.readString(file)).getAsJsonObject().getAsJsonObject("accounts").getAsJsonObject(origin).get("id").getAsString());}
        catch(Exception ex){throw new AssertionError("fixture account lost");}
    }
    @Override public void runTest(ClientGameTestContext context){
        ctx=context;ctx.waitForScreen(TitleScreen.class);
        ctx.getInput().resizeWindow(1280,720);ctx.waitTicks(5);
        var game=FabricLoader.getInstance().getGameDir();var dir=game.resolve(".chromavisuals-private");var file=dir.resolve("social.json");var backup=game.resolve(".status-fixture-old");
        check(!Files.exists(dir)&&!Files.exists(backup),"QA must use a fresh game directory");
        HttpServer relay=null;
        try{
            relay=HttpServer.create(new InetSocketAddress("127.0.0.1",0),8);relay.createContext("/",SocialStatusFunctional::serve);relay.start();
            String origin="http://127.0.0.1:"+relay.getAddress().getPort();
            ctx.runOnClient(mc->{
                ModConfig.descriptionsRussian=false;ModConfig.menuTheme=0;ModConfig.menuSize=0;ModConfig.menuUiScale=1;ModConfig.dock=0;
                check(!SocialClient.enabled(),"relay enabled without consent");SocialClient.configure(origin,"StatusFixture");
            });
            until(()->SocialClient.state().fresh(),"fresh synthetic relay");
            ctx.runOnClient(mc->mc.setScreen(new SocialScreen(mc.screen)));ctx.waitForScreen(SocialScreen.class);ctx.waitTicks(8);
            outage=true;SocialClient.refreshSoon();
            until(()->!SocialClient.state().fresh()&&"store_unavailable".equals(SocialClient.state().error()),"actual Worker outage");
            until(()->ctx.computeOnClient(mc->items().stream().anyMatch(e->e instanceof Widgets.TextBlock&&text(e).contains("Connection is stale."))),"stale UI");
            shot("store503");
            outage=false;SocialClient.refreshSoon();
            until(()->SocialClient.state().fresh(),"actual relay recovery");
            check(SocialClient.state().error().isEmpty(),"successful sync left stale footer code");
            until(()->ctx.computeOnClient(mc->items().stream().noneMatch(e->e instanceof Widgets.TextBlock&&text(e).contains("Connection is stale."))),"fresh UI");
            shot("recovered");System.out.println("CV_SOCIAL_STATUS_RECOVERY_PASS");
            fixed("Privacy");
            scrolled(e->e instanceof Widgets.ToggleRow&&"Share my Minecraft server".equals(read(e,"name")),"enable sharing");
            until(SocialClient::shareServer,"sharing toggle on");
            check(configFlag(file,"enabled",true)&&configFlag(file,"share",true),"precondition on-disk opt-in");
            Files.move(dir,backup);Files.createFile(dir);
            try{
                scrolled(e->button(e,"Disconnect (keep account)"),"disconnect");
                until(()->!SocialClient.enabled()&&SocialClient.disconnectNotSaved(),"failed disconnect state");
                until(()->warning(false),"visible English restart warning");
                until(()->OFFLINE.get()==1,"offline withdrawal");
                int polls=POLLS.get();ctx.waitTicks(15);check(POLLS.get()==polls,"disabled client kept polling");
                shot("disconnect-en");
                ctx.runOnClient(mc->{ModConfig.descriptionsRussian=true;menu().requestRebuild();});ctx.waitTicks(8);
                until(()->warning(true),"visible Russian restart warning");shot("disconnect-ru");
                ctx.runOnClient(mc->{ModConfig.descriptionsRussian=false;menu().requestRebuild();});ctx.waitTicks(8);
            }finally{Files.delete(dir);Files.move(backup,dir);}
            check(configFlag(file,"enabled",true)&&configFlag(file,"share",true),"prior restart risk not reproduced");
            check(retained(file,origin),"earlier identity lost");
            int polls=POLLS.get(),off=OFFLINE.get();
            scrolled(e->button(e,"Retry saving disconnect"),"retry local save");
            until(()->!SocialClient.disconnectNotSaved()&&!SocialClient.enabled()&&!SocialClient.shareServer(),"successful retry");
            until(()->ctx.computeOnClient(mc->items().stream().noneMatch(e->button(e,"Retry saving disconnect"))),"warning removed after retry");
            check(configFlag(file,"enabled",false)&&configFlag(file,"share",false)&&retained(file,origin),"retry failed on disk or lost identity");
            ctx.waitTicks(15);check(polls==POLLS.get()&&off==OFFLINE.get(),"local-only retry contacted relay");
            shot("retry-saved");
            check(ERRORS.isEmpty(),"unexpected synthetic route failed");
            System.out.println("CV_SOCIAL_STATUS_OPTOUT_PASS");
            ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);ctx.waitForScreen(TitleScreen.class);
        }catch(Exception ex){throw new AssertionError("GUI fixture failed",ex);}
        finally{if(relay!=null)relay.stop(0);}
    }
}
