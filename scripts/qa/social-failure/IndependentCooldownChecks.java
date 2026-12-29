package net.developer.chromavisuals.friends;

import com.google.gson.*;
import com.sun.net.httpserver.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.*;
import java.time.format.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;

/** Protocol-level regression checks for the controller used by the UI. Only ephemeral loopback + synthetic data. */
public final class IndependentCooldownChecks {
    static final String ME="aaaaaaaaaaaa",F="bbbbbbbbbbbb",TOKEN="x".repeat(40),DRAFT="offline QA draft";
    static final List<String> errors=new CopyOnWriteArrayList<>();
    static final List<String> trace=new CopyOnWriteArrayList<>();
    static volatile boolean healthy=false;
    static final AtomicInteger aReg=new AtomicInteger(),bReg=new AtomicInteger(),dm=new AtomicInteger(),read=new AtomicInteger(),relations=new AtomicInteger();
    static String scenario;
    static void check(boolean ok,String reason){if(!ok)throw new AssertionError(reason+"; req="+trace+"; status="+SocialClient.state().error());}
    static void waitFor(BooleanSupplier pred,long ms)throws Exception{long until=System.nanoTime()+ms*1_000_000;while(!pred.getAsBoolean()&&System.nanoTime()<until)Thread.sleep(12);check(pred.getAsBoolean(),"timed out");}
    static void settled()throws Exception{waitFor(()->!SocialClient.state().busy(),12500);}
    static void reply(HttpExchange h,int code,String json)throws Exception{byte[] b=json.getBytes(StandardCharsets.UTF_8);h.sendResponseHeaders(code,b.length);h.getResponseBody().write(b);}
    static String peer(String id,String n){return "{\"id\":\""+id+"\",\"name\":\""+n+"\",\"online\":true}";}
    static String state(){return "{\"self\":"+peer(ME,"Self")+",\"friends\":["+peer(F,"Friend")+"],\"incoming\":[],\"outgoing\":[],\"blocked\":[],\"messagesError\":null,\"messages\":[]}";}
    static void handle(HttpExchange h,boolean b){
        String path=h.getRequestURI().getPath();trace.add((b?"B":"A")+path);
        try(h){
            String str=new String(h.getRequestBody().readAllBytes(),StandardCharsets.UTF_8);
            if(path.equals("/v1/register")){
                check(h.getRequestHeaders().getFirst("Authorization")==null,"registration used bearer");
                (b?bReg:aReg).incrementAndGet();
                if(!healthy&&!b&&scenario.startsWith("reg")){
                    if(scenario.equals("reg-validation")&&aReg.get()==1){reply(h,409,"{\"error\":\"name_in_use\"}");return;}
                    if(scenario.equals("reg-429")||scenario.equals("reg-date")){
                        String delay=scenario.equals("reg-date")?DateTimeFormatter.RFC_1123_DATE_TIME.format(ZonedDateTime.now(ZoneOffset.UTC).plusMinutes(3)):"180";
                        h.getResponseHeaders().set("Retry-After",delay);reply(h,429,"ignored (not json)");return;
                    }
                    if(scenario.equals("reg-503")){
                        h.getResponseHeaders().set("Retry-After","6");reply(h,503,"{\"error\":\"store_unavailable\"}");return;
                    }
                }
                reply(h,201,"{\"id\":\""+ME+"\",\"name\":\"Self\",\"token\":\""+TOKEN+"\"}");return;
            }
            check(("Bearer "+TOKEN).equals(h.getRequestHeaders().getFirst("Authorization")),"lost identity");
            if(path.equals("/v1/sync")){read.incrementAndGet();reply(h,200,state());return;}
            if(path.equals("/v1/presence")){check(!JsonParser.parseString(str).getAsJsonObject().get("online").getAsBoolean(),"not an opt-out");reply(h,200,"{\"ok\":true}");return;}
            if(path.equals("/v1/messages")){
                dm.incrementAndGet();var j=JsonParser.parseString(str).getAsJsonObject();
                check(F.equals(j.get("id").getAsString())&&DRAFT.equals(j.get("text").getAsString()),"wrong DM recipient/body");
                if(!healthy){
                    if(scenario.equals("dm-503")){h.getResponseHeaders().set("Retry-After","7");reply(h,503,"{\"error\":\"store_unavailable\"}");return;}
                    if(scenario.equals("dm-timeout")){Thread.sleep(10200);return;}
                }
                reply(h,200,"{\"message\":{\"id\":912,\"from\":\""+ME+"\",\"to\":\""+F+"\",\"text\":\""+DRAFT+"\"}}");return;
            }
            if(path.equals("/v1/request")){relations.incrementAndGet();reply(h,200,"{\"ok\":true}");return;}
            if(path.equals("/v1/state")){reply(h,200,state());return;}
            throw new AssertionError("unexpected "+path);
        }catch(Throwable t){errors.add(t.toString());}
    }
    static HttpServer serve(boolean b)throws Exception{var s=HttpServer.create(new InetSocketAddress("127.0.0.1",0),4);s.createContext("/",x->handle(x,b));s.setExecutor(Executors.newCachedThreadPool(r->{var t=new Thread(r);t.setDaemon(true);return t;}));s.start();return s;}
    static void connect(String origin,String nick)throws Exception{SocialClient.configure(origin,nick);settled();}
    static void noSilent(Path file,String origin)throws Exception{for(int n=0;n<15;n++){SocialClient.refreshSoon();SocialClient.pump(null);}Thread.sleep(100);check(aReg.get()==1&&!SocialClient.enabled()&&SocialClient.state().self()==null,"registration retried without explicit successful consent");check(!SocialCredentials.load(file).accounts.containsKey(origin),"unacknowledged account persisted");}
    static void reg(String a,String b,Path file)throws Exception{
        connect(a,"Self");
        check(aReg.get()==1&&!SocialClient.enabled(),"first attempt");
        if(scenario.equals("reg-validation")){
            connect(a,"Corrected");check(aReg.get()==2&&SocialClient.enabled(),"correctable client error blocked valid new attempt");return;
        }
        noSilent(file,a);connect(a+"/","Corrected");check(aReg.get()==1&&!SocialClient.enabled(),"canonical origin cooldown ignored");
        if(scenario.equals("reg-503")){
            healthy=true;Thread.sleep(4700);connect(a,"Self");check(aReg.get()==1,"Retry-After 6s cut short by fallback delay");
            Thread.sleep(1600);noSilent(file,a);connect(a,"Self");check(aReg.get()==2&&SocialClient.enabled(),"manual registration after deadline rejected");
        }else{
            connect(b,"Self");check(bReg.get()==1&&SocialClient.enabled(),"first relay blocked a different origin");
            SocialClient.disable();connect(a,"Self");check(!SocialClient.enabled()&&aReg.get()==1,"switching relays erased original cooldown");check(SocialCredentials.load(file).accounts.containsKey(b),"unrelated identity lost");
        }
    }
    static void write(String a)throws Exception{
        connect(a,"Self");check(SocialClient.enabled(),"initial identity");SocialClient.pump(null);waitFor(()->SocialClient.state().fresh(),5000);SocialClient.openChat(F);
        SocialClient.send(F,DRAFT);settled();check(dm.get()==1&&SocialClient.acknowledgedSendId()==0&&SocialClient.chatPeer().equals(F)&&ME.equals(SocialClient.state().self().id()),"unconfirmed write acknowledged or local identity/chat purged");
        int before=read.get();healthy=true;
        SocialClient.requestByName("Another");settled();SocialClient.send(F,DRAFT);settled();SocialClient.refreshSoon();SocialClient.pump(null);Thread.sleep(120);
        check(relations.get()==0&&dm.get()==1&&read.get()==before,"manual action or poll reached relay during cooldown");
        if(scenario.equals("dm-503")){
            Thread.sleep(4800);SocialClient.refreshSoon();SocialClient.pump(null);SocialClient.send(F,DRAFT);settled();check(dm.get()==1&&read.get()==before,"503 Retry-After 7s shortened");
            Thread.sleep(2350);
        }else Thread.sleep(4100);
        SocialClient.refreshSoon();SocialClient.pump(null);waitFor(()->read.get()>before&&SocialClient.state().error().isEmpty(),5000);
        check(dm.get()==1&&aReg.get()==1&&SocialClient.acknowledgedSendId()==0,"message auto-replayed or identity re-registered during recovery");
        SocialClient.send(F,DRAFT);settled();check(dm.get()==2&&SocialClient.acknowledgedSendId()==912,"one deliberate resend failed");
        SocialClient.disable();Thread.sleep(125);int n=trace.size();for(int i=0;i<10;i++){SocialClient.pump(null);SocialClient.refreshSoon();}
        Thread.sleep(100);check(trace.size()==n&&!SocialClient.enabled()&&SocialClient.state().self()==null,"disabled service polled");
    }
    public static void main(String[] args)throws Exception{
        scenario=args[0];Path game=Files.createTempDirectory("cv-independent-qa-");System.setProperty("cv.gameDir",game.toString());var A=serve(false);var B=serve(true);
        try{String a="http://127.0.0.1:"+A.getAddress().getPort(),b="http://127.0.0.1:"+B.getAddress().getPort();
            if(scenario.startsWith("reg"))reg(a,b,game.resolve(".chromavisuals-private/social.json"));else write(a);
            check(errors.isEmpty(),"fixture "+errors);System.out.println("CV_INDEPENDENT_PASS "+scenario+" "+trace);
        }finally{A.stop(0);B.stop(0);try(var paths=Files.walk(game)){for(var p:paths.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(p);}}
    }
}
