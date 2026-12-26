package net.developer.chromavisuals.friends;

import com.google.gson.*;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.developer.chromavisuals.module.overview.StreamerModeModule;
import java.util.*;
import java.util.concurrent.*;

import static net.developer.chromavisuals.friends.SocialHttp.*;

/** Asynchronous, opt-in service client. All state published to Minecraft is an immutable snapshot. */
public final class SocialClient {
    public record Peer(String id,String name,boolean online,String server) {}
    public record Message(long id,String from,String to,String text,long ts) {}
    public record Snapshot(Peer self,List<Peer> friends,List<Peer> incoming,List<Peer> outgoing,
                           List<Peer> blocked,String error,boolean busy,boolean fresh) {}
    private record Session(long generation,String origin,SocialCredentials.Account account) {}
    private static final class Local {
        static final SocialCredentials C=SocialCredentials.load(FabricLoader.getInstance().getGameDir().resolve(".chromavisuals-private").resolve("social.json"));
    }
    private static SocialCredentials config(){return Local.C;}
    private static final ExecutorService IO=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"Chroma Social");t.setDaemon(true);return t;});
    private static long generation,chatEpoch,nextPoll,acknowledgedSendId;
    private static boolean polling,busy;
    private static String currentServer,chatPeer="",error="";
    private static Peer self;
    private static List<Peer> friends=List.of(),incoming=List.of(),outgoing=List.of(),blocked=List.of();
    private static volatile List<Message> messages=List.of();
    private static boolean fresh;
    private static volatile Snapshot view=new Snapshot(null,List.of(),List.of(),List.of(),List.of(),"",false,false);
    private SocialClient(){}
    public static synchronized boolean enabled(){return config().enabled;}
    public static synchronized String origin(){return config().origin;}
    public static synchronized boolean shareServer(){return config().share;}
    /** Evaluate on the game thread or while drawing: Hide Server masks peer addresses immediately. */
    public static String visibleServer(String address){return StreamerModeModule.hideServer()?null:address;}
    public static Snapshot state(){return view;}
    public static List<Message> messages(){return messages;}
    public static synchronized String chatPeer(){return chatPeer;}
    public static synchronized long acknowledgedSendId(){return acknowledgedSendId;}
    private static void publish(){view=new Snapshot(self,friends,incoming,outgoing,blocked,error,busy,fresh);}
    private static void err(String code){error=code;publish();}
    private static void fail(Throwable t){err(t instanceof Failure f?f.code:"service_error");}
    private static boolean id(String s){return s!=null && s.matches("[0-9a-f]{12}");}
    private static boolean name(String s){return s!=null && s.matches("[A-Za-z0-9_]{1,16}");}
    public static boolean validMessage(String s){
        if(s==null||s.isBlank()||s.codePointCount(0,s.length())>500)return false;
        return s.codePoints().noneMatch(c->Character.isISOControl(c)||(Character.getType(c)==Character.FORMAT && c!=0x200c && c!=0x200d)
                ||Character.getType(c)==Character.SURROGATE||c==0x2028||c==0x2029);
    }
    private static String text(JsonObject o,String k){var j=o.get(k);return j!=null&&j.isJsonPrimitive()&&j.getAsJsonPrimitive().isString()?j.getAsString():"";}
    private static Peer peer(JsonObject o){
        String i=text(o,"id"),n=text(o,"name");
        if(!id(i)||!name(n))throw new Failure("invalid_response");
        boolean on=o.has("online")&&o.get("online").isJsonPrimitive()&&o.get("online").getAsJsonPrimitive().isBoolean()&&o.get("online").getAsBoolean();
        return new Peer(i,n,on,on?displayServer(text(o,"server")):null);
    }
    private static List<Peer> peers(JsonObject o,String k){
        var a=o.getAsJsonArray(k); if(a.size()>512)throw new Failure("invalid_response");
        List<Peer> out=new ArrayList<>();Set<String> seen=new HashSet<>();
        for(var j:a){var p=peer(j.getAsJsonObject());if(seen.add(p.id))out.add(p);}
        out.sort(Comparator.comparing(Peer::online).reversed().thenComparing(Peer::name,String.CASE_INSENSITIVE_ORDER).thenComparing(Peer::id));
        return List.copyOf(out);
    }
    private static synchronized Session session(){
        var c=config();var a=c.accounts.get(c.origin);
        return c.enabled&&a!=null?new Session(generation,c.origin,a):null;
    }
    private static synchronized boolean current(Session s){return s!=null&&s.generation==generation&&config().enabled;}
    public static synchronized void configure(String raw,String displayName){
        if(busy||enabled())return;
        String origin=SocialHttp.origin(raw);
        if(origin.isEmpty()){err("invalid_origin");return;}
        var c=config();var known=c.accounts.get(origin);
        if(known==null&&!name(displayName)){err("invalid_name");return;}
        if(known==null&&c.accounts.size()>=32){err("limit_reached");return;}
        long g=++generation;
        busy=true;error="";publish();
        IO.execute(()->{
            try {
                SocialCredentials.Account a=known;
                if(a==null){
                    var r=exchange(origin,null,"/v1/register",json("name",displayName));
                    String i=text(r,"id"),n=text(r,"name"),t=text(r,"token");
                    if(!id(i)||!name(n)||!t.matches("[A-Za-z0-9_-]{32,128}"))throw new Failure("invalid_response");
                    a=new SocialCredentials.Account(i,n,t);
                }
                synchronized(SocialClient.class){
                    // Preserve the per-origin identity even if the user cancels while registration is in flight.
                    c.accounts.put(origin,a);
                    if(g!=generation){c.save();return;}
                    c.origin=origin;c.enabled=true;c.share=false;
                    if(!c.save()){c.enabled=false;throw new Failure("save_failed");}
                    self=new Peer(a.uid(),a.name(),true,null);fresh=false;error="";busy=false;nextPoll=0;publish();
                }
            }catch(RuntimeException e){synchronized(SocialClient.class){if(g==generation){busy=false;fail(e);}}}
        });
    }
    private static void clearState(){
        chatEpoch++;acknowledgedSendId=0;chatPeer="";messages=List.of();self=null;friends=incoming=outgoing=blocked=List.of();fresh=false;busy=false;polling=false;
    }
    private static void offline(Session s){if(s!=null)try{exchange(s.origin,s.account.token(),"/v1/presence",json("online",false,"shareServer",false,"server",null));}catch(RuntimeException ignored){}}
    public static synchronized void disable(){
        Session old=session();generation++;clearState();var c=config();c.enabled=false;c.share=false;currentServer=null;
        error=c.save()?"":"save_failed";publish();if(old!=null)IO.execute(()->offline(old));
    }
    public static synchronized void shutdown(){
        Session old=session();generation++;clearState();publish();
        if(old!=null)IO.execute(()->offline(old)); // best effort; TTL clears presence after an unclean exit.
    }
    public static synchronized void setShareServer(boolean value){
        var c=config();if(!c.enabled||c.share==value)return;
        c.share=value;
        if(!c.save()){
            c.share=false;err("save_failed");
            // Do not continue sharing if the opt-out cannot be saved.
            if(!value){disable();return;}
        }
        nextPoll=0;
    }
    /** Called from the game thread, including title/menu. No requests, name lookups or waits on the render thread. */
    public static synchronized void tick(Minecraft mc){
        if(!enabled())return;
        String host=null;
        if(config().share&&!StreamerModeModule.hideServer()&&mc.player!=null&&mc.level!=null&&mc.getCurrentServer()!=null)
            host=displayServer(mc.getCurrentServer().ip);
        pump(host);
    }
    static synchronized void pump(String publicServer){
        Session s=session();if(s==null)return;
        publicServer=config().share?visibleServer(publicServer):null;
        if(!Objects.equals(publicServer,currentServer)){currentServer=publicServer;nextPoll=0;}
        long now=System.nanoTime();
        if(polling||busy||(nextPoll!=0&&now-nextPoll<0))return;
        polling=true;
        nextPoll=now+TimeUnit.SECONDS.toNanos(chatPeer.isEmpty()?12:3);
        IO.execute(()->{
            try{
                boolean share;String host;
                synchronized(SocialClient.class){if(!current(s))return;share=config().share&&currentServer!=null;host=share?currentServer:null;}
                exchange(s.origin,s.account.token(),"/v1/presence",json("online",true,"shareServer",share,"server",host));
                refresh(s);
                String peer;long cursor,e;
                synchronized(SocialClient.class){
                    if(!current(s))return;
                    peer=chatPeer;e=chatEpoch;cursor=messages.isEmpty()?0:messages.get(messages.size()-1).id;
                }
                if(!peer.isEmpty())loadChat(s,peer,cursor,e);
            }catch(RuntimeException ex){
                synchronized(SocialClient.class){
                    if(current(s)){
                        fresh=false;
                        if(ex instanceof Failure f&&f.code.equals("not_friends")){closeChat();nextPoll=0;}
                        if(ex instanceof Failure f&&f.code.equals("rate_limited"))nextPoll=System.nanoTime()+TimeUnit.SECONDS.toNanos(60);
                        fail(ex);
                    }
                }
            }finally{synchronized(SocialClient.class){if(current(s))polling=false;}}
        });
    }
    private static void refresh(Session s){
        if(!current(s))return;
        var r=exchange(s.origin,s.account.token(),"/v1/state",null);
        var mine=peer(r.getAsJsonObject("self"));if(!mine.id.equals(s.account.uid()))throw new Failure("invalid_response");
        var f=peers(r,"friends");var i=peers(r,"incoming");var o=peers(r,"outgoing");var b=peers(r,"blocked");
        synchronized(SocialClient.class){
            if(!current(s))return;
            self=mine;friends=f;incoming=i;outgoing=o;blocked=b;fresh=true;
            if(!chatPeer.isEmpty()&&!hasPeer(chatPeer))closeChat();
            if(Set.of("service_offline","service_error","invalid_response","rate_limited","unauthorized").contains(error))error="";
            publish();
        }
    }
    private static boolean hasPeer(String id){return friends.stream().anyMatch(p->p.id.equals(id));}
    private static void loadChat(Session s,String peer,long cursor,long e){
        if(!current(s))return;
        var a=exchange(s.origin,s.account.token(),"/v1/messages?peer="+peer+"&after="+cursor,null).getAsJsonArray("messages");
        if(a.size()>100)throw new Failure("invalid_response");
        var fetched=new ArrayList<Message>();long last=cursor;
        for(var j:a){
            var o=j.getAsJsonObject();long n=o.get("id").getAsLong(),ts=o.get("ts").getAsLong();String from=text(o,"from"),to=text(o,"to"),v=text(o,"text");
            if(n<=last||!validMessage(v)||ts<0||!((from.equals(s.account.uid())&&to.equals(peer))||(from.equals(peer)&&to.equals(s.account.uid()))))
                throw new Failure("invalid_response");
            fetched.add(new Message(n,from,to,v,ts));last=n;
        }
        synchronized(SocialClient.class){
            if(!current(s)||!peer.equals(chatPeer)||e!=chatEpoch||fetched.isEmpty())return;
            var merged=new ArrayList<>(messages);merged.addAll(fetched);
            messages=List.copyOf(merged.subList(Math.max(0,merged.size()-200),merged.size()));
            if(fetched.size()==100)nextPoll=0;
        }
    }
    public static synchronized void openChat(String p){if(!id(p)||!hasPeer(p)){err("not_friends");return;}if(!p.equals(chatPeer)){chatEpoch++;chatPeer=p;messages=List.of();nextPoll=0;}}
    public static synchronized void closeChat(){chatEpoch++;chatPeer="";messages=List.of();}
    public static void request(String p){act("request",p,null);}
    public static void accept(String p){act("accept",p,null);}
    public static void remove(String p){act("remove",p,null);}
    public static void block(String p){act("block",p,null);}
    public static void unblock(String p){act("unblock",p,null);}
    public static void send(String peerId,String body){act("messages",peerId,body);}
    public static void deleteAccount(){act("account/delete",null,null);}
    private static synchronized void act(String action,String p,String body){
        Session s=session();if(s==null){err("not_connected");return;}
        if(busy){return;}
        boolean deletion="account/delete".equals(action),dm="messages".equals(action);
        if(!deletion&&(!id(p)||p.equals(s.account.uid()))){err("invalid_peer");return;}
        if(dm&&(!validMessage(body)||!hasPeer(p))){err(hasPeer(p)?"invalid_message":"not_friends");return;}
        busy=true;error="";publish();
        IO.execute(()->{
            try{
                if(!current(s))return;
                var data=deletion?json("confirm","DELETE"):(dm?json("id",p,"text",body):json("id",p));
                var response=exchange(s.origin,s.account.token(),"/v1/"+action,data);
                long ack=0;
                if(dm){
                    var message=response.getAsJsonObject("message");
                    ack=message.get("id").getAsLong();
                    if(ack<=0 || !text(message,"from").equals(s.account.uid()) || !text(message,"to").equals(p)
                            || !text(message,"text").equals(body.strip()))throw new Failure("invalid_response");
                }
                synchronized(SocialClient.class){
                    if(deletion){
                        var c=config();c.accounts.remove(s.origin,s.account);
                        if(current(s)){c.enabled=false;c.share=false;generation++;clearState();error="";}
                        if(!c.save())error="save_failed";publish();return;
                    }
                    if(!current(s))return;
                    if(dm)acknowledgedSendId=ack;
                    if(("remove".equals(action)||"block".equals(action))&&Objects.equals(p,chatPeer))closeChat();
                    nextPoll=0;
                }
                if(!dm)refresh(s);
            }catch(RuntimeException ex){synchronized(SocialClient.class){if(current(s))fail(ex);}}
            finally{synchronized(SocialClient.class){if(current(s)){busy=false;publish();}}}
        });
    }
}
