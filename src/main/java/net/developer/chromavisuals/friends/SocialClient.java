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
    private record ChatPoll(String peer,long cursor,long epoch) {}
    private enum Protocol { UNKNOWN, COMBINED, LEGACY }
    private static final class Local {
        static final SocialCredentials C=SocialCredentials.load(FabricLoader.getInstance().getGameDir().resolve(".chromavisuals-private").resolve("social.json"));
    }
    private static SocialCredentials config(){return Local.C;}
    private static final ExecutorService IO=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"Chroma Social");t.setDaemon(true);return t;});
    private static final SyncSchedule schedule=new SyncSchedule();
    private record RegistrationPause(SyncSchedule clock,String code) {}
    // First opt-in has no session yet. Pace only deliberate attempts at the same normalized relay.
    private static final Map<String,RegistrationPause> registrationPauses=new HashMap<>();
    private static boolean transientFailure(Failure f){
        return f.status==429||(f.status>=500&&f.status<600)||f.linkProblem();
    }
    // Caller holds the client lock. Never evict a live cooldown to make room for a new origin.
    private static String registrationBlock(String origin){
        long now=System.nanoTime();
        var pause=registrationPauses.get(origin);
        if(pause!=null)return pause.clock.mayContact(now)?null:pause.code;
        if(registrationPauses.size()>=32)registrationPauses.values().removeIf(p->p.clock.mayContact(now));
        return registrationPauses.size()>=32?"limit_reached":null;
    }
    private static void registrationFailed(String origin,Failure f){
        if(!transientFailure(f)){registrationPauses.remove(origin);return;}
        var prior=registrationPauses.get(origin);
        var clock=prior==null?new SyncSchedule():prior.clock;
        clock.failure(System.nanoTime(),f.status,f.retryAfterSeconds);
        registrationPauses.put(origin,new RegistrationPause(clock,f.code));
    }
    private record AccountPause(String uid,SyncSchedule.Retry retry,String reason) {}
    // Only the transient deadline follows the same saved account. No token, chat or presence state here.
    private static final Map<String,AccountPause> accountPauses=new HashMap<>();
    private static long generation,chatEpoch,acknowledgedSendId,lastRefresh;
    private static Protocol protocol=Protocol.UNKNOWN;
    private static boolean polling,busy,rejectedAccount,disconnectNotSaved;
    private static String currentServer,chatPeer="",error="";
    private static Peer self;
    private static List<Peer> friends=List.of(),incoming=List.of(),outgoing=List.of(),blocked=List.of();
    private static volatile List<Message> messages=List.of();
    private static boolean fresh;
    private static volatile Snapshot view=new Snapshot(null,List.of(),List.of(),List.of(),List.of(),"",false,false);
    private SocialClient(){}
    public static synchronized boolean enabled(){return config().enabled;}
    public static synchronized String origin(){return config().origin;}
    public static final String OFFICIAL_ORIGIN=SocialCredentials.OFFICIAL_ORIGIN;
    public static synchronized String suggestedOrigin(){return config().suggestedOrigin();}
    public static synchronized String savedDisplayName(String origin){return config().savedDisplayName(origin);}
    public static synchronized boolean shareServer(){return config().share;}
    /** A failed local disconnect save stays visible until a successful retry or explicit re-connect. */
    public static synchronized boolean disconnectNotSaved(){return disconnectNotSaved;}
    /** Only a real authenticated HTTP 401 makes local account recovery available. */
    public static synchronized boolean canForgetRejectedAccount(){
        return rejectedAccount&&self==null&&!busy&&session()!=null;
    }
    /**
     * Explicitly confirmed LOCAL recovery. No account-delete request, no automatic registration,
     * and no change to credentials belonging to another origin. Keep the saved profile on disk
     * and in memory if the new settings cannot be persisted.
     */
    public static synchronized boolean forgetRejectedAccount(){
        if(!canForgetRejectedAccount())return false;
        Session old=session();var c=config();
        boolean share=c.share;
        c.accounts.remove(old.origin);c.enabled=false;c.share=false;
        if(!c.save()){
            c.accounts.put(old.origin,old.account);c.enabled=true;c.share=share;
            err("save_failed");return false;
        }
        generation++;clearState();disconnectNotSaved=false;error="";publish();return true;
    }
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
    public static boolean validNickname(String s){return name(s);}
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
        if(known==null){String block=registrationBlock(origin);if(block!=null){err(block);return;}}
        long g=++generation;
        busy=true;error="";publish();
        IO.execute(()->{
            try {
                SocialCredentials.Account a;
                synchronized(SocialClient.class){
                    if(g!=generation)return;
                    // A prior in-flight registration can finish after cancel/reconnect. Reuse its identity or cooldown.
                    a=c.accounts.get(origin);
                    if(a==null){String block=registrationBlock(origin);if(block!=null)throw new Failure(block);}
                }
                if(a==null){
                    JsonObject r;
                    try{r=exchange(origin,null,"/v1/register",json("name",displayName));}
                    catch(Failure f){synchronized(SocialClient.class){registrationFailed(origin,f);}throw f;}
                    String i=text(r,"id"),n=text(r,"name"),t=text(r,"token");
                    if(!id(i)||!name(n)||!t.matches("[A-Za-z0-9_-]{32,128}"))throw new Failure("invalid_response");
                    a=new SocialCredentials.Account(i,n,t);
                }
                synchronized(SocialClient.class){
                    // Preserve the per-origin identity even if the user cancels while registration is in flight.
                    registrationPauses.remove(origin);c.accounts.put(origin,a);
                    if(g!=generation){c.save();return;}
                    c.origin=origin;c.enabled=true;c.share=false;
                    if(!c.save()){c.enabled=false;throw new Failure("save_failed");}
                    disconnectNotSaved=false; // This newly opted-in configuration is now on disk.
                    self=new Peer(a.uid(),a.name(),true,null);fresh=false;lastRefresh=0;protocol=Protocol.UNKNOWN;rejectedAccount=false;
                    schedule.reset();error="";
                    long now=System.nanoTime();
                    var pause=accountPauses.get(origin);
                    if(pause!=null&&pause.uid.equals(a.uid())&&pause.retry.active(now)){
                        schedule.respect(pause.retry,now);error=pause.reason;
                    }
                    busy=false;publish();
                }
            }catch(RuntimeException e){synchronized(SocialClient.class){if(g==generation){busy=false;fail(e);}}}
        });
    }
    private static void clearState(){
        chatEpoch++;acknowledgedSendId=0;chatPeer="";messages=List.of();self=null;friends=incoming=outgoing=blocked=List.of();fresh=false;lastRefresh=0;busy=false;polling=false;currentServer=null;
        schedule.reset();protocol=Protocol.UNKNOWN;rejectedAccount=false;
    }
    private static void offline(Session s){if(s!=null)try{exchange(s.origin,s.account.token(),"/v1/presence",json("online",false,"shareServer",false,"server",null));}catch(RuntimeException ignored){}}
    public static synchronized void disable(){
        Session old=session();generation++;clearState();var c=config();c.enabled=false;c.share=false;currentServer=null;
        // In-memory opt-out and generation retirement happen even if storage is unavailable.
        // A stale file could re-enable connection/sharing after restart: never present that as saved.
        disconnectNotSaved=!c.save();
        error=disconnectNotSaved?"disconnect_not_saved":"";
        publish();if(old!=null)IO.execute(()->offline(old));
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
        if(!c.share){schedule.presenceChanged(currentServer!=null);currentServer=null;}
        else schedule.soon();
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
        if(!Objects.equals(publicServer,currentServer)){
            schedule.presenceChanged(currentServer!=null);currentServer=publicServer;
        }
        long now=System.nanoTime();
        if(fresh&&now-lastRefresh>=SyncSchedule.MAX_STALE){fresh=false;publish();}
        if(polling||busy||!schedule.ready(now))return;
        polling=true;
        schedule.begin(now,!chatPeer.isEmpty(),ThreadLocalRandom.current().nextInt(5));
        IO.execute(()->{
            try{
                synchronize(s);
                synchronized(SocialClient.class){if(current(s))schedule.success();}
            }catch(RuntimeException ex){
                synchronized(SocialClient.class){
                    penalize(s,ex);
                    if(current(s)){
                        fresh=false;
                        if(ex instanceof Failure f && f.accountRejected()) forgetPrivateView();
                        else if(ex instanceof Failure f&&f.code.equals("not_friends"))closeChat();
                        fail(ex);
                    }
                }
            }finally{synchronized(SocialClient.class){if(current(s))polling=false;}}
        });
    }
    /** Called under the client lock; late transient results affect only the same saved identity. */
    private static void penalize(Session s,RuntimeException ex){
        boolean active=current(s);
        Failure f=ex instanceof Failure failure?failure:null;
        boolean temporary=f!=null&&transientFailure(f);
        if(!active&&!temporary)return;
        long now=System.nanoTime();
        var clock=active?schedule:new SyncSchedule();
        if(!temporary){clock.failure(now,f==null?0:f.status,f==null?0:f.retryAfterSeconds);return;}
        var saved=config().accounts.get(s.origin);
        if(saved==null||!saved.uid().equals(s.account.uid())||!saved.token().equals(s.account.token()))return;
        // No retained entry for an expired or removed account; at most the saved relays can remain.
        accountPauses.entrySet().removeIf(e->!e.getValue().retry.active(now)||!config().accounts.containsKey(e.getKey()));
        var prior=accountPauses.get(s.origin);
        if(prior!=null&&prior.uid.equals(saved.uid()))clock.respect(prior.retry,now);
        clock.failure(now,f.status,f.retryAfterSeconds);
        if(prior!=null&&prior.uid.equals(saved.uid()))clock.respect(prior.retry,now); // never shorten a live deadline
        String reason=f.status==429?"rate_limited":("store_unavailable".equals(f.code)||f.linkProblem())?f.code:"service_offline";
        accountPauses.put(s.origin,new AccountPause(saved.uid(),clock.retry(),reason));
    }
    /** Used by deliberate UI navigation. Hints obey the same pacing and backoff as background polls. */
    public static synchronized void refreshSoon(){if(config().enabled)schedule.soon();}
    private static synchronized ChatPoll chatPoll(){
        return new ChatPoll(chatPeer,messages.isEmpty()?0:messages.get(messages.size()-1).id,chatEpoch);
    }
    private static void synchronize(Session s){
        boolean share;String host;Protocol mode;ChatPoll chat;
        synchronized(SocialClient.class){
            if(!current(s))return;
            share=config().share&&currentServer!=null;host=share?currentServer:null;
            mode=protocol;chat=chatPoll();
        }
        if(mode!=Protocol.LEGACY){
            var body=json("online",true,"shareServer",share,"server",host);
            if(!chat.peer.isEmpty()){body.addProperty("peer",chat.peer);body.addProperty("after",chat.cursor);}
            JsonObject result=null;
            try{result=exchange(s.origin,s.account.token(),"/v1/sync",body);}
            catch(Failure e){
                // A positively identified legacy endpoint alone is allowed to fall back.
                // Never retry a denied/throttled or uncertain side-effect as a different request.
                if(mode!=Protocol.UNKNOWN||e.status!=404||!e.code.equals("not_found"))throw e;
                synchronized(SocialClient.class){if(!current(s))return;protocol=Protocol.LEGACY;}
            }
            if(result!=null){
                if(!result.has("messagesError"))throw new Failure("invalid_response");
                var me=result.get("messagesError");
                if(!me.isJsonNull()&&(!me.isJsonPrimitive()||!me.getAsJsonPrimitive().isString()||!me.getAsString().equals("not_friends")||chat.peer.isEmpty()))
                    throw new Failure("invalid_response");
                var fetched=decodeChat(s,chat,result.getAsJsonArray("messages"));
                if((chat.peer.isEmpty()||!me.isJsonNull())&&!fetched.isEmpty())throw new Failure("invalid_response");
                // State, chat and pending epoch checks are applied atomically, not half-published.
                synchronized(SocialClient.class){
                    if(!current(s))return;
                    applyState(s,result);protocol=Protocol.COMBINED;
                    if(!me.isJsonNull()&&chat.epoch==chatEpoch&&chat.peer.equals(chatPeer))closeChat();
                    else appendChat(s,chat,fetched);
                    publish();
                }
                return;
            }
        }
        synchronized(SocialClient.class){
            if(!current(s))return;
            // If privacy changed while probing a legacy relay, never reuse the older address.
            share=config().share&&currentServer!=null;host=share?currentServer:null;
        }
        exchange(s.origin,s.account.token(),"/v1/presence",json("online",true,"shareServer",share,"server",host));
        refresh(s);
        synchronized(SocialClient.class){if(!current(s))return;chat=chatPoll();}
        if(!chat.peer.isEmpty())loadChat(s,chat);
    }
    private static void refresh(Session s){
        if(!current(s))return;
        var r=exchange(s.origin,s.account.token(),"/v1/state",null);
        synchronized(SocialClient.class){if(current(s)){applyState(s,r);publish();}}
    }
    private static void applyState(Session s,JsonObject r){
        var mine=peer(r.getAsJsonObject("self"));if(!mine.id.equals(s.account.uid()))throw new Failure("invalid_response");
        var f=peers(r,"friends");var i=peers(r,"incoming");var o=peers(r,"outgoing");var b=peers(r,"blocked");
        self=mine;friends=f;incoming=i;outgoing=o;blocked=b;fresh=true;lastRefresh=System.nanoTime();rejectedAccount=false;
        var c=config();var saved=c.accounts.get(s.origin);
        // Authoritative name can change without changing ID or token (including after a local save failure).
        if(saved!=null&&saved.uid().equals(mine.id)&&!saved.name().equals(mine.name)){
            c.accounts.put(s.origin,new SocialCredentials.Account(saved.uid(),mine.name,saved.token()));
            if(!c.save())error="save_failed";
        }
        if(!chatPeer.isEmpty()&&!hasPeer(chatPeer))closeChat();
        if(SocialHttp.isLinkCode(error)||Set.of("request_cancelled","service_error","store_unavailable","invalid_response","rate_limited","unauthorized","state_refresh_pending").contains(error))error="";
    }
    // Drop access-dependent data without deleting the saved account or resetting HTTP backoff.
    private static void forgetPrivateView(){
        closeChat();self=null;friends=incoming=outgoing=blocked=List.of();fresh=false;lastRefresh=0;rejectedAccount=true;
    }
    private static List<Peer> without(List<Peer> peers,String id){
        return peers.stream().anyMatch(p->p.id.equals(id))?peers.stream().filter(p->!p.id.equals(id)).toList():peers;
    }
    // The authenticated relay already acknowledged this relationship no longer exists.
    // Do not depend on a second network round-trip before revoking local access.
    private static void forgetRelation(String id){
        friends=without(friends,id);incoming=without(incoming,id);outgoing=without(outgoing,id);
        if(Objects.equals(id,chatPeer))closeChat();
        publish();
    }
    private static boolean hasPeer(String id){return friends.stream().anyMatch(p->p.id.equals(id));}
    private static void loadChat(Session s,ChatPoll chat){
        if(!current(s))return;
        var a=exchange(s.origin,s.account.token(),"/v1/messages?peer="+chat.peer+"&after="+chat.cursor,null).getAsJsonArray("messages");
        var fetched=decodeChat(s,chat,a);
        synchronized(SocialClient.class){appendChat(s,chat,fetched);}
    }
    private static List<Message> decodeChat(Session s,ChatPoll chat,JsonArray a){
        if(a==null||a.size()>100)throw new Failure("invalid_response");
        var fetched=new ArrayList<Message>();long last=chat.cursor;
        for(var j:a){
            var o=j.getAsJsonObject();long n=o.get("id").getAsLong(),ts=o.get("ts").getAsLong();String from=text(o,"from"),to=text(o,"to"),v=text(o,"text");
            if(chat.peer.isEmpty()||n<=last||!validMessage(v)||ts<0
                    ||!((from.equals(s.account.uid())&&to.equals(chat.peer))||(from.equals(chat.peer)&&to.equals(s.account.uid()))))
                throw new Failure("invalid_response");
            fetched.add(new Message(n,from,to,v,ts));last=n;
        }
        return fetched;
    }
    private static void appendChat(Session s,ChatPoll chat,List<Message> fetched){
        if(!current(s)||!chat.peer.equals(chatPeer)||chat.epoch!=chatEpoch||fetched.isEmpty())return;
        var merged=new ArrayList<>(messages);merged.addAll(fetched);
        messages=List.copyOf(merged.subList(Math.max(0,merged.size()-200),merged.size()));
        schedule.chatActivity(System.nanoTime());
        if(fetched.size()==100)schedule.soon();
    }
    public static synchronized void openChat(String p){
        if(!id(p)||!hasPeer(p)){err("not_friends");return;}
        if(!p.equals(chatPeer)){chatEpoch++;chatPeer=p;messages=List.of();schedule.chatActivity(System.nanoTime());schedule.soon();}
    }
    public static synchronized void closeChat(){chatEpoch++;chatPeer="";messages=List.of();}
    public static void request(String p){act("request",p,null);}
    public static void requestByName(String nickname){act("request",null,nickname);}
    public static void renameCurrent(String nickname){act("account/name",null,nickname);}
    public static void accept(String p){act("accept",p,null);}
    public static void remove(String p){act("remove",p,null);}
    public static void block(String p){act("block",p,null);}
    public static void unblock(String p){act("unblock",p,null);}
    public static void send(String peerId,String body){act("messages",peerId,body);}
    public static void deleteAccount(){act("account/delete",null,null);}
    private static synchronized void act(String action,String p,String body){
        Session s=session();if(s==null){err("not_connected");return;}
        if(busy){return;}
        if(!schedule.mayContact(System.nanoTime())){
            if(error.isEmpty())err("rate_limited");
            return;
        }
        boolean deletion="account/delete".equals(action),dm="messages".equals(action);
        boolean byName="request".equals(action)&&p==null,rename="account/name".equals(action);
        if((byName||rename)&&!name(body)){err("invalid_name");return;}
        if(!deletion&&!byName&&!rename&&(!id(p)||p.equals(s.account.uid()))){err("invalid_peer");return;}
        if(dm&&(!validMessage(body)||!hasPeer(p))){err(hasPeer(p)?"invalid_message":"not_friends");return;}
        busy=true;error="";publish();
        IO.execute(()->{
            try{
                synchronized(SocialClient.class){
                    if(!current(s))return;
                    // A preceding in-flight poll may have learned of a throttle after this action was queued.
                    if(!schedule.mayContact(System.nanoTime())){
                        if(error.isEmpty())err("rate_limited");
                        return;
                    }
                }
                var data=deletion?json("confirm","DELETE"):byName||rename?json("name",body):(dm?json("id",p,"text",body):json("id",p));
                var response=exchange(s.origin,s.account.token(),"/v1/"+action,data);
                if(!dm&&(!response.has("ok")||!response.get("ok").isJsonPrimitive()
                        ||!response.get("ok").getAsJsonPrimitive().isBoolean()||!response.get("ok").getAsBoolean()))throw new Failure("invalid_response");
                long ack=0;
                if(dm){
                    var message=response.getAsJsonObject("message");
                    ack=message.get("id").getAsLong();
                    if(ack<=0 || !text(message,"from").equals(s.account.uid()) || !text(message,"to").equals(p)
                            || !text(message,"text").equals(body.strip()))throw new Failure("invalid_response");
                }
                synchronized(SocialClient.class){
                    if(deletion){
                        var c=config();var saved=c.accounts.get(s.origin);
                        if(saved!=null&&saved.uid().equals(s.account.uid())&&saved.token().equals(s.account.token()))c.accounts.remove(s.origin);
                        if(current(s)){c.enabled=false;c.share=false;generation++;clearState();error="";}
                        if(!c.save())error="save_failed";publish();return;
                    }
                    if(!current(s))return;
                    if(dm){acknowledgedSendId=ack;schedule.chatActivity(System.nanoTime());schedule.soon();}
                    if("remove".equals(action)||"block".equals(action))forgetRelation(p);
                }
                if(!dm){
                    try{refresh(s);}
                    catch(RuntimeException ex){synchronized(SocialClient.class){
                        penalize(s,ex);
                        if(current(s)){
                            fresh=false;
                            if(ex instanceof Failure f&&f.accountRejected()){forgetPrivateView();err("unauthorized");}
                            else err("state_refresh_pending"); // The write succeeded; only retry the read.
                        }
                    }}
                }
            }catch(RuntimeException ex){synchronized(SocialClient.class){
                // A write may have reached the relay even if the player disconnected before its response.
                if(ex instanceof Failure f&&transientFailure(f))penalize(s,ex);
                if(current(s)){
                    if(ex instanceof Failure f){
                        if(f.accountRejected()){forgetPrivateView();penalize(s,ex);}
                        else if(dm&&f.status==403&&"not_friends".equals(f.code)){forgetRelation(p);schedule.soon();}
                    }
                    fail(ex);
                }
            }}
            finally{synchronized(SocialClient.class){if(current(s)){busy=false;publish();}}}
        });
    }
}
