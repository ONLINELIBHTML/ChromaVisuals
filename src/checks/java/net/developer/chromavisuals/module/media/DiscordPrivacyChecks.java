package net.developer.chromavisuals.module.media;

import java.nio.file.*;
import java.util.Comparator;
import java.util.function.Supplier;
import static net.developer.chromavisuals.module.media.DiscordPermission.*;

/** Deterministic, no Minecraft player/account, network, Discord socket or external image request. */
public final class DiscordPrivacyChecks {
    private static void require(boolean b, String why) { if (!b) throw new AssertionError(why); }
    private static final Supplier<String> NEVER = () -> { throw new AssertionError("private value accessed before permission"); };

    private static void marker() throws Exception {
        Path dir = Files.createTempDirectory("cv-discord-permission");
        try {
            Path file = dir.resolve("presence.txt");
            Files.writeString(dir.resolve("presence.txt.bak"), "CV-DISCORD-PERMISSION-V1\n255\n2\n");
            DiscordPermission p = new DiscordPermission(file);
            require(p.state().flags()==0 && p.state().line()==LINE_OFF, "fresh/legacy backup must be denied");
            require(p.setFlag(HEAD,true) && !p.state().has(ALLOW), "scopes do not grant master permission");
            require(p.setLine(2) && !p.state().has(ALLOW), "mode must not grant master permission");
            require(p.setFlag(ALLOW,true), "explicit allow");
            DiscordPermission loaded = new DiscordPermission(file);
            require(loaded.state().has(ALLOW)&&loaded.state().has(HEAD)&&loaded.state().line()==2, "saved device scopes");
            require(!loaded.state().has(WORLD)&&!loaded.state().has(SERVER)&&!loaded.state().has(PLAYERS), "individual toggles isolated");
            require(loaded.setFlag(ALLOW,false)&&!new DiscordPermission(file).state().has(ALLOW), "revoke persists");
            Files.delete(file);
            require(!new DiscordPermission(file).state().has(ALLOW), "removed primary cannot restore backup");
            for (String corrupt : new String[]{"true","CV-DISCORD-PERMISSION-V1\n256\n0\n","CV-DISCORD-PERMISSION-V1\n1\n4\n",
                    "CV-DISCORD-PERMISSION-V1\n1\n3\ntrailing","x".repeat(65)}) {
                Files.writeString(file, corrupt);
                require(new DiscordPermission(file).state().flags()==0, "malformed marker granted permission");
            }
            Files.delete(file);
            boolean linked=false;
            try{Files.createSymbolicLink(file,dir.resolve("presence.txt.bak"));linked=true;}
            catch (UnsupportedOperationException | java.io.IOException ignored) {}
            if(linked){
                require(new DiscordPermission(file).state().flags()==0,"symlink imported permission");
                Files.delete(file);
            }
            Path impossible = dir.resolve("blocked");
            Files.writeString(impossible, "not a directory");
            DiscordPermission denied = new DiscordPermission(impossible.resolve("consent.txt"));
            require(!denied.setFlag(ALLOW,true)&&!denied.state().has(ALLOW), "failed grant enabled sharing");
        } finally {
            try(var paths = Files.walk(dir)) { for(Path path:paths.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(path); }
        }
    }

    private static void payload() {
        // Synthetic values only. Neither identity supplier is evaluated unless its scope explicitly allows.
        var safe = DiscordPresencePolicy.assets("",true,false,false,false,false,"Minecraft",NEVER,NEVER);
        require(safe.toString().equals("{\"large_image\":\"logo\",\"large_text\":\"Minecraft\"}"), "default assets leak");
        require(DiscordPresencePolicy.assets("",false,false,false,false,false,"Minecraft",NEVER,NEVER).size()==0,
                "custom app with no image must not fall back to player avatar");
        Supplier<String> avatar = () -> "https://mc-heads.net/avatar/00000000000000000000000000000000/128";
        Supplier<String> nickname = () -> "SyntheticPlayer";
        var enabled = DiscordPresencePolicy.assets("",false,true,false,false,false,"Minecraft",avatar,nickname);
        require(enabled.get("large_image").getAsString().equals(avatar.get())&&enabled.get("large_text").getAsString().equals(nickname.get()), "explicit avatar");
        require(DiscordPresencePolicy.assets("",false,true,false,true,true,"Minecraft",NEVER,NEVER).size()==0, "streamer mode avatar leak");
        require(!DiscordPresencePolicy.assets("https://example.invalid/pic",true,false,false,false,false,"Minecraft",NEVER,NEVER).toString().contains("example.invalid"), "unapproved external art");
        require(DiscordPresencePolicy.assets("https://example.invalid/pic",true,false,true,false,false,"Minecraft",NEVER,NEVER).get("large_image").getAsString().equals("https://example.invalid/pic"), "explicit external art");
        require(!DiscordPresencePolicy.assets("https://example.invalid/pic",true,false,true,true,false,"Minecraft",NEVER,NEVER).toString().contains("example.invalid"), "streamer external art leak");
        require(DiscordPresencePolicy.assets("https://user:secret@example.invalid/pic",false,false,true,false,false,"Minecraft",NEVER,NEVER).size()==0, "userinfo URL rejected");
        require(DiscordPresencePolicy.singleplayer("Solo",false,false,NEVER).equals("Solo"), "world default");
        require(DiscordPresencePolicy.singleplayer("Solo",true,true,NEVER).equals("Solo"), "world streamer");
        require(DiscordPresencePolicy.singleplayer("Solo",true,false,()->"SyntheticWorld").equals("Solo · SyntheticWorld"), "world explicit");
        String full = DiscordPresencePolicy.multiplayer("Multi","On ",true,false,true,()->"mc.example.invalid",12,100);
        require(full.equals("On mc.example.invalid · 12/100"), "server & count explicit");
        String hidden = DiscordPresencePolicy.multiplayer("Multi","On ",false,false,true,NEVER,12,100);
        require(hidden.equals("Multi · 12/100"),"count must not consult or fingerprint private server address");
        require(DiscordPresencePolicy.multiplayer("Multi","On ",true,true,true,NEVER,12,100).equals("Multi"), "streamer server/count leak");
        require(DiscordPresencePolicy.multiplayer("Multi","On ",false,false,false,NEVER,12,100).equals("Multi"), "counts default");
    }

    public static void main(String[] args) throws Exception {
        marker(); payload();
        System.out.println("DiscordPrivacyChecks: absent/invalid/backup/symlink markers denied, explicit scopes/revoke, failed save and synthetic payload privacy passed.");
    }
}
