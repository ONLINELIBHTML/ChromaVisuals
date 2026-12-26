package net.developer.chromavisuals.friends;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;

public final class SocialCredentialsChecks {
    private static void yes(boolean x,String what){if(!x)throw new AssertionError(what);}
    public static void main(String[] args)throws Exception{
        Path dir=Files.createTempDirectory("cv-social-choice-");
        try{
            Path file=dir.resolve("private").resolve("social.json");
            String official="https://chroma-social.zeevbac2.workers.dev", custom="http://127.0.0.1:8765";
            var c=SocialCredentials.load(file);
            yes(official.equals(c.suggestedOrigin()),"fresh profile suggests real HTTPS service");
            yes(c.origin.isEmpty()&&!c.enabled&&!c.share&&c.accounts.isEmpty(),"suggestion does not enroll");
            yes(!Files.exists(file)&&c.savedDisplayName(official).isEmpty(),"choice is read-only");
            String tokenA="A".repeat(43),tokenB="B".repeat(43);
            c.origin=custom;c.enabled=true;c.share=true;
            c.accounts.put(custom,new SocialCredentials.Account("111111111111","MyCustom",tokenA));
            c.accounts.put(official,new SocialCredentials.Account("222222222222","MyOfficial",tokenB));
            yes(c.save(),"test fixture saved");
            c=SocialCredentials.load(file);
            yes(c.enabled&&c.share&&c.origin.equals(custom)&&c.suggestedOrigin().equals(custom),"existing custom enrollment unchanged");
            yes("MyCustom".equals(c.savedDisplayName(custom))&&"MyOfficial".equals(c.savedDisplayName(official+"/")),"names isolated by canonical origin");
            yes(!c.accounts.get(official).token().equals(c.accounts.get(custom).token()),"separate per-relay credentials");
            yes(c.savedDisplayName("https://unrelated.example.org").isEmpty(),"unrelated relay gets no inherited name");
            c.enabled=false;c.share=false;yes(c.save(),"disconnected state saved");
            c=SocialCredentials.load(file);
            yes(!c.enabled&&!c.share&&c.suggestedOrigin().equals(custom),"manual reconnect retains old choice but does not connect");
            System.out.println("SOCIAL_RELAY_CHOICE_PASS");
        }finally{try(var walk=Files.walk(dir)){for(Path p:walk.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(p);}}
    }
}
