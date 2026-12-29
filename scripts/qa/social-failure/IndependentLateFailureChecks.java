package net.developer.chromavisuals.friends;
import com.google.gson.*;
import com.sun.net.httpserver.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import static net.developer.chromavisuals.friends.IndependentReconnectChecks.*;

/** Request accepted by A before its owner opted out. Its later status must not overwrite the new session. */
public final class IndependentLateFailureChecks {
    static final String F="c".repeat(12), DRAFT="synthetic delayed message";
    static final CountDownLatch accepted=new CountDownLatch(1), replyAllowed=new CountDownLatch(1);
    static final AtomicInteger writes=new AtomicInteger();
    static HttpServer lateRelay(int i)throws Exception{
        var svc=HttpServer.create(new InetSocketAddress("127.0.0.1",0),4);
        svc.createContext("/",x->{try(x){
            String path=x.getRequestURI().getPath(),auth=x.getRequestHeaders().getFirst("Authorization");trace.add((i==0?"A":"B")+path);
            var j=JsonParser.parseString(new String(x.getRequestBody().readAllBytes(),StandardCharsets.UTF_8)).getAsJsonObject();
            if(path.equals("/v1/register")){
                ok(auth==null&&j.size()==1&&NAMES[i].equals(j.get("name").getAsString()),"register contained other token or nick");regs[i].incrementAndGet();
                response(x,201,"{\"id\":\""+IDS[i]+"\",\"name\":\""+NAMES[i]+"\",\"token\":\""+TOKENS[i]+"\"}");return;
            }
            ok(("Bearer "+TOKENS[i]).equals(auth),"bearer crossed origin");
            if(path.equals("/v1/sync")){
                ok(j.get("server").isJsonNull()&&!j.get("shareServer").getAsBoolean()&&!j.has("peer"),"stale server or chat crossed sessions");syncs[i].incrementAndGet();
                var snapshot=JsonParser.parseString(state(i)).getAsJsonObject();if(i==0){var peer=new JsonObject();peer.addProperty("id",F);peer.addProperty("name","Friend");peer.addProperty("online",true);snapshot.getAsJsonArray("friends").add(peer);}
                response(x,200,snapshot.toString());return;
            }
            if(path.equals("/v1/presence")){
                ok(!j.get("online").getAsBoolean()&&j.get("server").isJsonNull()&&!j.get("shareServer").getAsBoolean(),"invalid offline privacy request");offs[i].incrementAndGet();response(x,200,"{\"ok\":true}");return;
            }
            if(path.equals("/v1/messages")){
                ok(i==0&&F.equals(j.get("id").getAsString())&&DRAFT.equals(j.get("text").getAsString()),"stale DM leaked");
                ok(writes.incrementAndGet()==1,"automatically repeated unidentified operation");
                accepted.countDown();ok(replyAllowed.await(5,TimeUnit.SECONDS),"request failed to reach state barrier");
                x.getResponseHeaders().set("Retry-After","7");response(x,503,"{\"error\":\"store_unavailable\"}");return;
            }
            throw new AssertionError("unexpected route "+path);
        }catch(Throwable t){faults.add(t.toString());}});
        svc.setExecutor(Executors.newCachedThreadPool(r->{var t=new Thread(r);t.setDaemon(true);return t;}));svc.start();return svc;
    }
    static void pump(){SocialClient.refreshSoon();SocialClient.pump("private.example");}
    public static void main(String[] args)throws Exception{
        boolean cross=args[0].equals("auth-inflight-cross");var dir=Files.createTempDirectory("cv-late-auth-");System.setProperty("cv.gameDir",dir.toString());var a=lateRelay(0);var b=lateRelay(1);
        String[] origins={"http://127.0.0.1:"+a.getAddress().getPort(),"http://127.0.0.1:"+b.getAddress().getPort()};
        try{
            configure(origins[0],0);settle();pump();await(()->SocialClient.state().fresh());
            SocialClient.openChat(F);SocialClient.send(F,DRAFT);ok(accepted.await(5,TimeUnit.SECONDS),"initial DM not observed");
            SocialClient.disable();int dst=cross?1:0;configure(origins[dst],dst);ok(SocialClient.state().busy(),"explicit saved-account re-enable not queued");
            replyAllowed.countDown();long from=System.nanoTime();settle();
            if(cross){
                pump();await(()->syncs[1].get()==1&&SocialClient.state().fresh());ok(IDS[1].equals(SocialClient.state().self().id())&&SocialClient.state().error().isEmpty(),"stale A response changed B state or cooldown");SocialClient.disable();configure(origins[0],0);settle();
            }
            pump();Thread.sleep(160);ok(syncs[0].get()==1&&writes.get()==1,"lost pending action cooldown when prior generation completed");
            ok(SocialClient.acknowledgedSendId()==0&&SocialClient.chatPeer().isEmpty()&&SocialClient.messages().isEmpty(),"stale completion restored a receipt or private chat");
            long remain=7200-TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-from);if(remain>0)Thread.sleep(remain);
            if(!SocialClient.enabled()){configure(origins[0],0);settle();}pump();await(()->syncs[0].get()==2&&SocialClient.state().fresh());
            ok(regs[0].get()==1&&regs[1].get()==(cross?1:0)&&writes.get()==1&&SocialClient.acknowledgedSendId()==0,"registration or send replayed");
            ok(faults.isEmpty(),"fixture: "+faults);System.out.println("CV_INDEPENDENT_PASS "+args[0]+" "+trace);
        }finally{replyAllowed.countDown();a.stop(0);b.stop(0);try(var paths=Files.walk(dir)){for(var v:paths.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(v);}}
    }
}
