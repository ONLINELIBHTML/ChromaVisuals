package net.developer.chromavisuals.friends;

import com.sun.net.httpserver.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;

/** Exact production client + on-disk credentials against a synthetic loopback auth-rejection fixture.
 * No requests leave loopback, and no real account data or credentials are used. */
public final class SocialRecoveryChecks {
    static final String OLD="aaaaaaaaaaaa", NEW="eeeeeeeeeeee", OTHER="dddddddddddd";
    static final String OLD_TOKEN="o".repeat(40), NEW_TOKEN="n".repeat(40), OTHER_TOKEN="z".repeat(40);
    static final String OTHER_ORIGIN="https://unused.example.org";
    static volatile int oldStatus=401;
    static final Map<String,Integer> calls=new ConcurrentHashMap<>();
    static final List<Throwable> errors=new CopyOnWriteArrayList<>();
    static void check(boolean b,String message){if(!b)throw new AssertionError(message);}
    static void await(BooleanSupplier ready,boolean tick) throws Exception{
        long until=System.nanoTime()+12_000_000_000L;
        do{
            if(tick) SocialClient.pump(null);
            if(ready.getAsBoolean())return;
            Thread.sleep(20);
        }while(System.nanoTime()<until);
        throw new AssertionError("timeout: "+SocialClient.state().error());
    }
    static void reply(HttpExchange x,int status,String json) throws Exception{
        byte[] bytes=json.getBytes(StandardCharsets.UTF_8);
        x.getResponseHeaders().set("Content-Type","application/json");
        x.sendResponseHeaders(status,bytes.length);
        x.getResponseBody().write(bytes);
    }
    static String state(String id,String nickname){
        return "{\"self\":{\"id\":\""+id+"\",\"name\":\""+nickname+"\",\"online\":true},\"friends\":[],\"incoming\":[],\"outgoing\":[],\"blocked\":[],\"messagesError\":null,\"messages\":[]}";
    }
    static void handle(HttpExchange x){
        try(x){
            String path=x.getRequestURI().getPath();
            calls.merge(path,1,Integer::sum);x.getRequestBody().readAllBytes();
            String auth=x.getRequestHeaders().getFirst("Authorization");
            if(path.equals("/v1/register")){
                check(auth==null,"unexpected auth on new registration");
                reply(x,201,"{\"id\":\""+NEW+"\",\"name\":\"Self\",\"token\":\""+NEW_TOKEN+"\"}");return;
            }
            if(path.equals("/v1/presence")){reply(x,401,"{\"error\":\"unauthorized\"}");return;}
            check(path.equals("/v1/sync"),"unexpected mutation: "+path);
            if(("Bearer "+NEW_TOKEN).equals(auth)){reply(x,200,state(NEW,"Self"));return;}
            check(("Bearer "+OLD_TOKEN).equals(auth),"unexpected credentials on relay");
            switch(oldStatus){
                case 401->reply(x,401,"{\"error\":\"unauthorized\"}");
                case 503->reply(x,503,"{\"error\":\"service_error\"}");
                case 200->reply(x,200,state(OLD,"Self"));
                default->throw new AssertionError("fault status");
            }
        }catch(Throwable t){errors.add(t);}
    }
    static boolean rejected(){return "unauthorized".equals(SocialClient.state().error());}
    static void rejectedSnapshot(){
        check(SocialClient.state().self()==null&&!SocialClient.state().fresh(),"private state after rejected account");
    }
    static void otherUnchanged(SocialCredentials c){
        check(new SocialCredentials.Account(OTHER,"Other",OTHER_TOKEN).equals(c.accounts.get(OTHER_ORIGIN)),"unrelated saved profile changed");
    }
    public static void main(String[] args)throws Exception{
        boolean outage=args.length>0&&args[0].equals("outage");
        Path game=Files.createTempDirectory("cv-recovery-fixture-");
        Path folder=game.resolve(".chromavisuals-private"), file=folder.resolve("social.json");
        System.setProperty("cv.gameDir",game.toString());
        HttpServer server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),8);
        server.createContext("/",SocialRecoveryChecks::handle);server.start();
        String origin="http://127.0.0.1:"+server.getAddress().getPort();
        try{
            var initial=new SocialCredentials(file);
            initial.origin=origin;initial.enabled=true;initial.share=true;
            initial.accounts.put(origin,new SocialCredentials.Account(OLD,"Self",OLD_TOKEN));
            initial.accounts.put(OTHER_ORIGIN,new SocialCredentials.Account(OTHER,"Other",OTHER_TOKEN));
            check(initial.save(),"seed local config");
            oldStatus=outage?503:401;
            check(!SocialClient.canForgetRejectedAccount()&&!SocialClient.forgetRejectedAccount(),"recovery without authenticated rejection");
            await(()->!SocialClient.state().error().isEmpty(),true);
            check(!calls.containsKey("/v1/register")&&initial.accounts.equals(SocialCredentials.load(file).accounts),"automatic registration or credential deletion");
            if(outage){
                check(!SocialClient.canForgetRejectedAccount()&&!SocialClient.forgetRejectedAccount(),"outage offered destructive recovery");
                oldStatus=200;
                SocialClient.refreshSoon();
                await(()->SocialClient.state().fresh()&&SocialClient.state().self()!=null,true);
                check(OLD.equals(SocialClient.state().self().id())&&!calls.containsKey("/v1/register"),"transient outage changed identity");
                otherUnchanged(SocialCredentials.load(file));
                System.out.println("SOCIAL_RECOVERY_PASS outage retained account");
                return;
            }
            rejectedSnapshot();
            check(rejected()&&SocialClient.canForgetRejectedAccount(),"authenticated rejection not actionable");
            // Reproduce the real old UI trap: disconnect + reconnect retains the rejected bearer.
            SocialClient.disable();
            SocialClient.configure(origin,"Self");
            await(()->SocialClient.enabled()&&!SocialClient.state().busy(),false);
            await(SocialRecoveryChecks::rejected,true);
            check(calls.getOrDefault("/v1/sync",0)>=2&&!calls.containsKey("/v1/register"),"reconnect unexpectedly fixed credentials");
            check(SocialClient.canForgetRejectedAccount(),"recovery missing after failed reconnect");
            // Simulate unwritable settings: a regular file replaces the parent directory temporarily.
            Path backup=game.resolve("private-backup");
            Files.move(folder,backup);Files.createFile(folder);
            try{
                check(!SocialClient.forgetRejectedAccount(),"false success on failed persistence");
                check(SocialClient.enabled()&&SocialClient.savedDisplayName(origin).equals("Self"),"failed save lost memory identity");
                check("save_failed".equals(SocialClient.state().error()),"failed save not reported");
                otherUnchanged(SocialCredentials.load(backup.resolve("social.json")));
            }finally{Files.delete(folder);Files.move(backup,folder);}
            check(SocialClient.canForgetRejectedAccount()&&SocialClient.forgetRejectedAccount(),"explicit local reset failed");
            var saved=SocialCredentials.load(file);
            check(!saved.enabled&&!saved.share&&!saved.accounts.containsKey(origin)&&origin.equals(saved.origin),"forgotten account still registered locally");
            otherUnchanged(saved);
            check(!SocialClient.enabled()&&!SocialClient.canForgetRejectedAccount()&&SocialClient.savedDisplayName(origin).isEmpty(),"local state not reset");
            SocialClient.pump(null);
            check(!calls.containsKey("/v1/register")&&!calls.containsKey("/v1/account/delete"),"local recovery silently contacted account endpoint");
            // Separate explicit opt-in creates one new account, no other relay impacted.
            SocialClient.configure(origin,"Self");
            await(()->SocialClient.enabled()&&!SocialClient.state().busy(),false);
            await(()->SocialClient.state().fresh()&&SocialClient.state().self()!=null,true);
            check(NEW.equals(SocialClient.state().self().id())&&calls.getOrDefault("/v1/register",0)==1,"manual reconnect did not create fresh identity");
            saved=SocialCredentials.load(file);
            check(saved.enabled&&!saved.share&&saved.accounts.get(origin).uid().equals(NEW)&&!SocialClient.canForgetRejectedAccount(),"new account did not persist safely");
            otherUnchanged(saved);
            check(errors.isEmpty(),"unexpected relay request: "+errors);
            System.out.println("SOCIAL_RECOVERY_PASS rejected reconnect, failed-save rollback, explicit reset, new consent and isolated credentials");
        }finally{
            server.stop(0);
            try(var paths=Files.walk(game)){for(Path p:paths.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(p);}
        }
    }
}
