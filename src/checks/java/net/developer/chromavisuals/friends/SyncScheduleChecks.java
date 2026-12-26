package net.developer.chromavisuals.friends;

import static net.developer.chromavisuals.friends.SyncSchedule.seconds;

public final class SyncScheduleChecks {
    private static int checked;
    private static void test(boolean b,String name){checked++;if(!b)throw new AssertionError(name);}
    public static void main(String[] args){
        var p=new SyncSchedule();long now=seconds(1000);
        test(p.ready(now),"initial");
        p.begin(now,false,4);p.success();
        test(!p.ready(now+seconds(39)),"background bounded spacing");
        test(p.ready(now+seconds(40)),"within presence TTL");
        p.soon();
        test(!p.ready(now+seconds(2)),"ordinary hint throttle");
        test(p.ready(now+seconds(3)),"ordinary hint sooner");
        p.begin(now+seconds(3),false,2);
        p.presenceChanged(true);
        test(!p.ready(now+seconds(3)),"withdraw updates coalesced");
        test(p.ready(now+seconds(4)),"withdraw sooner than other hints");
        p.begin(now+seconds(4),false,2);
        p.failure(now+seconds(4),429,180);
        p.presenceChanged(true);
        test(!p.mayContact(now+seconds(183))&&!p.ready(now+seconds(183)),"429 prevents explicit and background bypass");
        test(p.ready(now+seconds(184)),"retry after respected");
        p.begin(now+seconds(184),false,0);
        p.failure(now+seconds(184),0,0);
        test(!p.ready(now+seconds(191)),"second failure longer");
        test(p.ready(now+seconds(192)),"second failure eventually retries");
        p.success();p.failure(now+seconds(192),0,0);
        test(p.ready(now+seconds(196)),"success resets backoff");
        p.reset();
        p.chatActivity(now);
        p.begin(now,true,0);
        test(!p.ready(now+seconds(7)),"chat paced");
        test(p.ready(now+seconds(8)),"chat responsive");
        p.begin(now+seconds(121),true,4);
        test(!p.ready(now+seconds(140)),"idle open DM conserves host");
        test(p.ready(now+seconds(141)),"idle open DM still polls");
        p.chatActivity(now+seconds(141));p.begin(now+seconds(141),true,2);
        test(p.ready(now+seconds(149)),"new chat activity resumes fast cadence");
        test(SyncSchedule.MAX_STALE<seconds(75),"freshness expires before service TTL");
        System.out.println("SYNC_SCHEDULE_PASS "+checked);
    }
}
