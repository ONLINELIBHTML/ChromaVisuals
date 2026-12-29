package net.developer.chromavisuals.friends;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import static net.developer.chromavisuals.friends.IndependentCooldownChecks.*;

/** Explicit cycle of a saved account must not shorten the relay backoff for online requests. */
public final class IndependentSessionPauseChecks {
    static int count(String key){return Collections.frequency(trace,key);}
    static void active(String a)throws Exception{if(!SocialClient.enabled())connect(a,"Self");}
    public static void main(String[] args)throws Exception{
        scenario="dm-503";boolean cross=args[0].equals("auth-cycle-cross");
        var game=Files.createTempDirectory("cv-auth-cycle-");System.setProperty("cv.gameDir",game.toString());
        var A=serve(false);var B=serve(true);
        try{
            String a="http://127.0.0.1:"+A.getAddress().getPort(),b="http://127.0.0.1:"+B.getAddress().getPort();
            connect(a,"Self");SocialClient.pump(null);waitFor(()->SocialClient.state().fresh(),5000);
            SocialClient.openChat(F);SocialClient.send(F,DRAFT);settled();
            check(dm.get()==1&&"store_unavailable".equals(SocialClient.state().error()),"setup failed");long time=System.nanoTime();
            SocialClient.disable();
            if(cross){connect(b,"Other");SocialClient.pump(null);waitFor(()->count("B/v1/sync")==1&&SocialClient.state().fresh(),3000);SocialClient.disable();}
            healthy=true;connect(a+"/","Self");SocialClient.requestByName("NewFriend");settled();SocialClient.refreshSoon();SocialClient.pump(null);Thread.sleep(150);
            check(count("A/v1/sync")==1&&relations.get()==0&&dm.get()==1,"manual restart bypassed existing deadline");
            check(aReg.get()==1&&SocialCredentials.load(game.resolve(".chromavisuals-private/social.json")).accounts.containsKey(a),"identity lost");
            long waitMillis=7200-TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-time);if(waitMillis>0)Thread.sleep(waitMillis);
            active(a);SocialClient.pump(null);waitFor(()->count("A/v1/sync")==2&&SocialClient.state().fresh(),5000);
            check(dm.get()==1&&SocialClient.acknowledgedSendId()==0,"lost-response DM replayed after switch");
            check(errors.isEmpty(),"fixture: "+errors);System.out.println("CV_INDEPENDENT_PASS "+args[0]+" "+trace);
        }finally{A.stop(0);B.stop(0);try(var w=Files.walk(game)){for(var v:w.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(v);}}
    }
}
