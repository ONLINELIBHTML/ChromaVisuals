package net.developer.chromavisuals.friends;

import java.util.concurrent.TimeUnit;

/** Client-thread/lock-owned, monotonic pacing; testable without real waits or a Minecraft instance. */
final class SyncSchedule {
    static final long MAX_STALE = seconds(65);
    private static final long MIN = seconds(3), PRIVACY_MIN = seconds(1), ACTIVE_CHAT = seconds(120);
    private long due, lastStart, retryAt, lastChatActivity;
    private int failures;
    private boolean started, revoke;

    static long seconds(long n){return TimeUnit.SECONDS.toNanos(n);}
    private static boolean reached(long now,long at){return at==0 || now-at>=0;}
    record Retry(long at,int failures){boolean active(long now){return !reached(now,at);}}
    Retry retry(){return new Retry(retryAt,failures);}
    void respect(Retry pause,long now){
        if(pause.active(now)){
            if(reached(now,retryAt)||pause.at-retryAt>0)retryAt=pause.at;
            failures=Math.max(failures,pause.failures);
        }
    }
    void reset(){due=lastStart=retryAt=lastChatActivity=0;failures=0;started=revoke=false;}
    void soon(){due=0;}
    void presenceChanged(boolean withdrawing){soon();revoke|=withdrawing;}
    void chatActivity(long now){lastChatActivity=now;}
    boolean mayContact(long now){return reached(now,retryAt);}
    boolean ready(long now){
        return reached(now,due)&&mayContact(now)
            &&(!started||now-lastStart>=(revoke?PRIVACY_MIN:MIN));
    }
    void begin(long now,boolean chatting,int jitterSeconds){
        lastStart=now;started=true;revoke=false;
        // 36–40s normally (<75s service presence TTL); fast only for a recently active conversation.
        long interval=chatting?(now-lastChatActivity<ACTIVE_CHAT?8:20):36+Math.clamp(jitterSeconds,0,4);
        due=now+seconds(interval);
    }
    void success(){failures=0;retryAt=0;}
    void failure(long now,int status,long retryAfterSeconds){
        // Never let a navigation/toggle or a privacy hint evade the relay's throttle.
        failures=Math.min(failures+1,5);
        long exponential=Math.min(60,4L<<(failures-1));
        long floor=status==429?60:status==401||status==403?120:0;
        retryAt=now+seconds(Math.max(Math.max(exponential,floor),Math.clamp(retryAfterSeconds,0,86400)));
        soon();
    }
}
