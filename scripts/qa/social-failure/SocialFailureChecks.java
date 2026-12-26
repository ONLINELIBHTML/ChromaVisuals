package net.developer.chromavisuals.friends;

import com.google.gson.*;
import com.sun.net.httpserver.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;

/** Exercises the real client, HTTP transport, scheduler and on-disk account against a loopback relay.
 * Only Minecraft's window/world and Fabric's game-directory access are stubbed. */
public final class SocialFailureChecks {
    static final String ME="aaaaaaaaaaaa", FRIEND="bbbbbbbbbbbb", OTHER="cccccccccccc";
    static String scenario;
    static volatile boolean fault;
    static final Map<String,Integer> calls=new ConcurrentHashMap<>();
    static final List<Throwable> errors=new CopyOnWriteArrayList<>();
    static void check(boolean ok,String why){if(!ok)throw new AssertionError(scenario+": "+why);}
    static void await(BooleanSupplier ready,boolean tick) throws Exception{
        long until=System.nanoTime()+12_000_000_000L;
        do{
            if(tick)SocialClient.pump(null);
            if(ready.getAsBoolean())return;
            Thread.sleep(15);
        }while(System.nanoTime()<until);
        throw new AssertionError(scenario+": timed out: "+SocialClient.state().error());
    }
    static String peer(String id,String name){return "{\"id\":\""+id+"\",\"name\":\""+name+"\",\"online\":true,\"server\":\"game.example.org\"}";}
    static String state(boolean history){
        String msg="{\"id\":1,\"ts\":1,\"text\":\"Private fixture\",\"from\":\""+FRIEND+"\",\"to\":\""+ME+"\"}";
        return "{\"self\":"+peer(ME,"Self")+",\"friends\":["+peer(FRIEND,"Friend")+","+peer(OTHER,"Other")+"],\"incoming\":[],\"outgoing\":[],\"blocked\":[],\"messagesError\":null,\"messages\":["+(history?msg:"")+"]}";
    }
    static void reply(HttpExchange e,int status,String json) throws Exception{
        byte[] bytes=json.getBytes(StandardCharsets.UTF_8);e.getResponseHeaders().set("Content-Type","application/json");
        e.sendResponseHeaders(status,bytes.length);e.getResponseBody().write(bytes);
    }
    static void handle(HttpExchange e){
        try(e){
            String path=e.getRequestURI().getPath();calls.merge(path,1,Integer::sum);
            String body=new String(e.getRequestBody().readAllBytes(),StandardCharsets.UTF_8);
            if(path.equals("/v1/register")){reply(e,201,"{\"id\":\""+ME+"\",\"name\":\"Self\",\"token\":\""+"x".repeat(40)+"\"}");return;}
            if(path.equals("/v1/sync")){
                if(fault&&scenario.equals("poll401")){reply(e,401,"{\"error\":\"unauthorized\"}");return;}
                var obj=JsonParser.parseString(body).getAsJsonObject();
                reply(e,200,state(obj.has("peer")&&obj.get("after").getAsLong()==0));return;
            }
            if(path.equals("/v1/state")&&fault){reply(e,503,"{\"error\":\"service_error\"}");return;}
            if(path.equals("/v1/messages")&&fault){
                if(scenario.equals("send403"))reply(e,403,"{\"error\":\"not_friends\"}");
                else if(scenario.equals("send401"))reply(e,401,"{\"error\":\"unauthorized\"}");
                else reply(e,503,"{\"error\":\"service_error\"}");
                return;
            }
            if(path.equals("/v1/remove")||path.equals("/v1/block")){
                reply(e,200,scenario.equals("badack")?"{\"ok\":false}":"{\"ok\":true}");return;
            }
            if(path.equals("/v1/presence")){reply(e,200,"{\"ok\":true}");return;}
            throw new AssertionError("unexpected fixture route: "+path);
        }catch(Throwable x){errors.add(x);}
    }
    static boolean friend(String id){return SocialClient.state().friends().stream().anyMatch(p->p.id().equals(id));}
    public static void main(String[] args)throws Exception{
        scenario=args[0];
        Path game=Files.createTempDirectory("chroma-social-fixture-");
        System.setProperty("cv.gameDir",game.toString());
        HttpServer server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),8);
        server.createContext("/",SocialFailureChecks::handle);server.start();
        String origin="http://127.0.0.1:"+server.getAddress().getPort();
        try{
            SocialClient.configure(origin,"Self");
            await(()->SocialClient.enabled()&&!SocialClient.state().busy(),false);
            await(()->SocialClient.state().fresh()&&friend(FRIEND),true);SocialClient.openChat(FRIEND);
            await(()->SocialClient.messages().size()==1,true);
            fault=true;
            if(scenario.equals("poll401")){
                SocialClient.refreshSoon();await(()->!SocialClient.state().error().isEmpty(),true);
            }else{
                switch(scenario){
                    case "remove","badack" -> SocialClient.remove(FRIEND);
                    case "block" -> SocialClient.block(FRIEND);
                    case "send401","send403","send503" -> SocialClient.send(FRIEND,"Test draft");
                    default -> throw new AssertionError("unknown case");
                }
                await(()->!SocialClient.state().busy(),false);
            }
            var s=SocialClient.state();
            if(scenario.equals("send503")||scenario.equals("badack")){
                check(friend(FRIEND)&&!SocialClient.messages().isEmpty(),"unconfirmed failure must not revoke friendship");
                if(scenario.equals("badack"))check(s.error().equals("invalid_response")&&!calls.containsKey("/v1/state"),"invalid acknowledgement treated as success");
            }else{
                check(!friend(FRIEND)&&SocialClient.chatPeer().isEmpty()&&SocialClient.messages().isEmpty(),"removed access remained cached");
                if(scenario.endsWith("401")){
                    check(s.self()==null&&!s.fresh()&&s.friends().isEmpty()&&s.incoming().isEmpty()&&s.outgoing().isEmpty()&&s.blocked().isEmpty(),"unauthorized private snapshot visible");
                    check(SocialClient.savedDisplayName(origin).equals("Self"),"temporary auth refusal deleted local account");
                }else{
                    check(friend(OTHER),"unrelated friend erased");
                    if(scenario.equals("remove")||scenario.equals("block")){
                        check(!s.fresh()&&s.error().equals("state_refresh_pending"),"confirmed action presented as failed or state fresh");
                        check(calls.getOrDefault("/v1/"+scenario,0)==1&&calls.getOrDefault("/v1/state",0)==1,"mutation was retried");
                    }
                }
                SocialClient.openChat(FRIEND);
                check(SocialClient.chatPeer().isEmpty(),"revoked chat could be reopened");
            }
            check(errors.isEmpty(),"fixture exception: "+errors);
            System.out.println("SOCIAL_FAILURE_PASS "+scenario);
        }finally{
            server.stop(0);
            try(var paths=Files.walk(game)){for(Path p:paths.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(p);}
        }
    }
}
