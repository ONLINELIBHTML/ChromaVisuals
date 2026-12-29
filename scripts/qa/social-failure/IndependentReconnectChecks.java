package net.developer.chromavisuals.friends;

import com.google.gson.*;
import com.sun.net.httpserver.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;

/** Deterministic interleavings with two disposable loopback relays and non-interchangeable credentials. */
public final class IndependentReconnectChecks {
    static final String[] IDS={"a".repeat(12),"b".repeat(12)}, TOKENS={"A".repeat(38),"B".repeat(38)}, NAMES={"Alice","Bob"};
    static final AtomicInteger[] regs={new AtomicInteger(),new AtomicInteger()}, syncs={new AtomicInteger(),new AtomicInteger()}, offs={new AtomicInteger(),new AtomicInteger()};
    static final CountDownLatch received=new CountDownLatch(1), answer=new CountDownLatch(1);
    static final List<String> trace=new CopyOnWriteArrayList<>(), faults=new CopyOnWriteArrayList<>();
    static String scenario;
    static void ok(boolean v,String msg){if(!v)throw new AssertionError(msg+"; "+trace);}
    static void await(BooleanSupplier p)throws Exception{long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(5);while(!p.getAsBoolean()&&System.nanoTime()<end)Thread.sleep(8);ok(p.getAsBoolean(),"wait failed");}
    static void response(HttpExchange x,int status,String text)throws Exception{var body=text.getBytes(StandardCharsets.UTF_8);x.sendResponseHeaders(status,body.length);x.getResponseBody().write(body);}
    static String state(int i){return "{\"self\":{\"id\":\""+IDS[i]+"\",\"name\":\""+NAMES[i]+"\",\"online\":true},\"friends\":[],\"blocked\":[],\"incoming\":[],\"outgoing\":[],\"messagesError\":null,\"messages\":[]}";}
    static HttpServer server(int i)throws Exception{
        var s=HttpServer.create(new InetSocketAddress("127.0.0.1",0),4);
        s.createContext("/",x->{try(x){
            String path=x.getRequestURI().getPath(), auth=x.getRequestHeaders().getFirst("Authorization");trace.add((i==0?"A":"B")+path);
            var j=JsonParser.parseString(new String(x.getRequestBody().readAllBytes(),StandardCharsets.UTF_8)).getAsJsonObject();
            if(path.equals("/v1/register")){
                ok(auth==null&&j.size()==1&&NAMES[i].equals(j.get("name").getAsString()),"registration contained wrong relay's nickname or metadata");
                int count=regs[i].incrementAndGet();
                if(i==0&&count==1){
                    received.countDown();ok(answer.await(5,TimeUnit.SECONDS),"test failed to release registration");
                    if(scenario.endsWith("failure")){x.getResponseHeaders().set("Retry-After","180");response(x,429,"rate limited");return;}
                }
                response(x,201,"{\"id\":\""+IDS[i]+"\",\"name\":\""+NAMES[i]+"\",\"token\":\""+TOKENS[i]+"\"}");return;
            }
            ok(("Bearer "+TOKENS[i]).equals(auth),"authenticated request crossed origins");
            ok(j.has("server")&&j.get("server").isJsonNull()&&j.has("shareServer")&&!j.get("shareServer").getAsBoolean()&&!j.has("peer"),"private host/peer metadata leaked");
            if(path.equals("/v1/sync")){ok(j.get("online").getAsBoolean(),"incorrect presence");syncs[i].incrementAndGet();response(x,200,state(i));}
            else if(path.equals("/v1/presence")){ok(!j.get("online").getAsBoolean(),"expected opt-out");offs[i].incrementAndGet();response(x,200,"{\"ok\":true}");}
            else throw new AssertionError("unexpected path");
        }catch(Throwable e){faults.add(e.toString());}});
        s.setExecutor(Executors.newCachedThreadPool(r->{var t=new Thread(r);t.setDaemon(true);return t;}));s.start();return s;
    }
    static void configure(String origin,int i){SocialClient.configure(origin,NAMES[i]);}
    static void settle()throws Exception{await(()->!SocialClient.state().busy());}
    static void authenticated(int i,String origin)throws Exception{
        ok(SocialClient.enabled()&&origin.equals(SocialClient.origin())&&IDS[i].equals(SocialClient.state().self().id())&&!SocialClient.shareServer(),"wrong identity/opt-in");
        int n=syncs[i].get();SocialClient.pump("private-server.example");await(()->syncs[i].get()==n+1&&SocialClient.state().fresh());
        ok(IDS[i].equals(SocialClient.state().self().id())&&SocialClient.messages().isEmpty()&&SocialClient.chatPeer().isEmpty(),"wrong live identity/other relay's chat");
        SocialClient.disable();await(()->offs[i].get()>0);
    }
    public static void main(String[] args)throws Exception{
        scenario=args[0];var game=Files.createTempDirectory("cv-inflight-");System.setProperty("cv.gameDir",game.toString());
        var a=server(0);var b=server(1);
        String[] origins={"http://127.0.0.1:"+a.getAddress().getPort(),"http://127.0.0.1:"+b.getAddress().getPort()};
        try{
            boolean failed=scenario.endsWith("failure"),other=scenario.contains("cross"),cancel=scenario.contains("off");
            configure(origins[0],0);ok(received.await(5,TimeUnit.SECONDS),"registration never reached first relay");
            SocialClient.disable();ok(!SocialClient.enabled()&&SocialClient.state().self()==null,"opt-out ignored");
            int dst=other?1:0;configure(origins[dst]+"/",dst);ok(SocialClient.state().busy(),"expected deliberate reconnect in queue");
            if(cancel)SocialClient.disable();
            answer.countDown();
            if(cancel){
                // Queue a known sentinel task AFTER the canceled reconnect to give a deterministic completion barrier.
                configure(origins[0],0);settle();ok(SocialClient.enabled(),"freshly consented known identity not restored");
                ok(regs[1].get()==0,"a canceled queued registration still contacted relay B");authenticated(0,origins[0]);
            }else{
                settle();
                ok(regs[0].get()==1&&regs[1].get()==(other?1:0),"more than one register after in-flight cancel/reconnect");
                if(!failed||other)authenticated(dst,origins[dst]);else ok(!SocialClient.enabled()&&SocialClient.state().self()==null,"late throttled operation enabled user");
                if(other){
                    ok(syncs[0].get()==0&&offs[0].get()==0,"late completion sent presence on unselected relay");
                    configure(origins[0],0);settle();
                    if(failed)ok(!SocialClient.enabled()&&!SocialClient.state().error().isEmpty(),"different relay reset original cooldown");
                    else authenticated(0,origins[0]);
                }
            }
            ok(regs[0].get()==1,"a second registration went through");
            var cfg=SocialCredentials.load(game.resolve(".chromavisuals-private/social.json"));
            ok(cfg.accounts.containsKey(origins[0])==!failed&&cfg.accounts.containsKey(origins[1])==(other&&!cancel),"stored account isolation broken");
            for(int i=0;i<2;i++){var acc=cfg.accounts.get(origins[i]);if(acc!=null)ok(IDS[i].equals(acc.uid())&&TOKENS[i].equals(acc.token()),"saved identity mixed up");}
            ok(!cfg.enabled&&faults.isEmpty(),"unexpected saved opt-in or simulation assertion: "+faults);
            System.out.println("CV_INDEPENDENT_PASS "+scenario+" "+trace);
        }finally{answer.countDown();a.stop(0);b.stop(0);try(var paths=Files.walk(game)){for(var p:paths.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(p);}}
    }
}
