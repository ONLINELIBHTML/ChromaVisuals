package net.developer.chromavisuals.friends;

import com.google.gson.JsonParser;
import com.sun.net.httpserver.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;

/** Exact client + HTTP against synthetic loopback; no real relay or credentials. */
public final class SocialStatusChecks {
    private static final String ID="aaaaaaaaaaaa", TOKEN="x".repeat(43), LABEL="fixture.example.org:25565";
    private static final AtomicInteger polls=new AtomicInteger(), offline=new AtomicInteger();
    private static volatile boolean unavailable;
    private static volatile boolean labelWasShared;
    private static final List<Throwable> errors=new java.util.concurrent.CopyOnWriteArrayList<>();
    private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    private static void await(BooleanSupplier ready,boolean pump)throws Exception{
        long end=System.nanoTime()+15_000_000_000L;
        do{
            if(pump)SocialClient.pump(LABEL);
            if(ready.getAsBoolean())return;
            Thread.sleep(20);
        }while(System.nanoTime()<end);
        throw new AssertionError("timed out: "+SocialClient.state().error());
    }
    private static void reply(HttpExchange e,int status,String json)throws Exception{
        byte[] bytes=json.getBytes(StandardCharsets.UTF_8);
        e.getResponseHeaders().set("Content-Type","application/json");
        e.sendResponseHeaders(status,bytes.length);e.getResponseBody().write(bytes);
    }
    private static void handle(HttpExchange e){
        try(e){
            check(("Bearer "+TOKEN).equals(e.getRequestHeaders().getFirst("Authorization")),"fixture credentials");
            var body=JsonParser.parseString(new String(e.getRequestBody().readAllBytes(),StandardCharsets.UTF_8)).getAsJsonObject();
            String path=e.getRequestURI().getPath();
            if(path.equals("/v1/sync")){
                polls.incrementAndGet();
                if(unavailable){reply(e,503,"{\"error\":\"store_unavailable\"}");return;}
                if(body.get("shareServer").getAsBoolean()&&LABEL.equals(body.get("server").getAsString()))labelWasShared=true;
                reply(e,200,"{\"self\":{\"id\":\""+ID+"\",\"name\":\"Self\",\"online\":true},\"friends\":[],\"incoming\":[],\"outgoing\":[],\"blocked\":[],\"messagesError\":null,\"messages\":[]}");return;
            }
            if(path.equals("/v1/presence")){
                check(!body.get("online").getAsBoolean()&&!body.get("shareServer").getAsBoolean()&&body.get("server").isJsonNull(),"not an offline withdrawal");
                offline.incrementAndGet();reply(e,200,"{\"ok\":true}");return;
            }
            throw new AssertionError("unexpected fixture route "+path);
        }catch(Throwable t){errors.add(t);}
    }
    private static void recovery()throws Exception{
        unavailable=true;SocialClient.refreshSoon();
        await(()->"store_unavailable".equals(SocialClient.state().error())&&!SocialClient.state().fresh(),true);
        unavailable=false;SocialClient.refreshSoon();
        await(()->SocialClient.state().fresh(),true);
        check(SocialClient.state().error().isEmpty(),"successful sync left stale store_unavailable footer");
        check(polls.get()>=3,"no real poll recovery");
        System.out.println("SOCIAL_STATUS_PASS transient Worker outage cleared after successful sync");
    }
    private static void disconnect(Path game,Path folder,Path file,String origin,boolean shareToggle)throws Exception{
        check(labelWasShared&&SocialClient.shareServer(),"fixture did not share previous server");
        Path backup=game.resolve("previous-private");
        Files.move(folder,backup);Files.createFile(folder);
        try{
            if(shareToggle)SocialClient.setShareServer(false);else SocialClient.disable();
            check(!SocialClient.enabled()&&!SocialClient.shareServer()&&SocialClient.state().self()==null,"failed opt-out kept networking enabled");
            check(SocialClient.disconnectNotSaved()&&"disconnect_not_saved".equals(SocialClient.state().error()),"failed disk write warning missing");
            await(()->offline.get()==1,false);
            int before=polls.get();
            for(int i=0;i<5;i++){SocialClient.pump(LABEL);Thread.sleep(20);}
            check(polls.get()==before,"disabled session still polled");
            // An unrelated error or a failed explicit reconnect must not mask the disk warning.
            SocialClient.send("bbbbbbbbbbbb","Fixture");
            check(SocialClient.disconnectNotSaved(),"unrelated action erased persistence warning");
            SocialClient.configure(origin,"Self");
            await(()->!SocialClient.state().busy(),false);
            check(!SocialClient.enabled()&&SocialClient.disconnectNotSaved(),"failed reconnect masked pending disable write");
        }finally{Files.delete(folder);Files.move(backup,folder);}
        var old=SocialCredentials.load(file);
        check(old.enabled&&old.share,"test did not preserve earlier on-disk sharing; restart risk not reproduced");
        int before=offline.get();
        // A local retry after storage is restored persists opt-out without another remote operation.
        SocialClient.disable();
        check(!SocialClient.disconnectNotSaved()&&SocialClient.state().error().isEmpty(),"successful retry did not clear warning");
        var saved=SocialCredentials.load(file);
        check(!saved.enabled&&!saved.share&&saved.accounts.containsKey(origin),"retry did not save disconnect or lost local identity");
        SocialClient.pump(LABEL);Thread.sleep(100);
        check(offline.get()==before,"local save retry unexpectedly contacted relay");
        System.out.println("SOCIAL_STATUS_PASS "+(shareToggle?"sharing opt-out":"disconnect")+" failure warned, no new polls, old disk risk, explicit retry preserved identity");
    }
    public static void main(String[] args)throws Exception{
        String scenario=args[0];
        Path game=Files.createTempDirectory("cv-social-status-");Path folder=game.resolve(".chromavisuals-private"),file=folder.resolve("social.json");
        System.setProperty("cv.gameDir",game.toString());
        HttpServer server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),8);
        server.createContext("/",SocialStatusChecks::handle);server.start();
        String origin="http://127.0.0.1:"+server.getAddress().getPort();
        try{
            var config=new SocialCredentials(file);config.origin=origin;config.enabled=true;config.share=!scenario.equals("store503");
            config.accounts.put(origin,new SocialCredentials.Account(ID,"Self",TOKEN));
            check(config.save(),"seed config");
            await(()->SocialClient.state().fresh(),true);
            if(scenario.equals("store503"))recovery();else disconnect(game,folder,file,origin,scenario.equals("sharefail"));
            check(errors.isEmpty(),"fixture unexpectedly failed: "+errors);
        }finally{
            server.stop(0);
            try(var paths=Files.walk(game)){for(Path p:paths.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(p);}
        }
    }
}
