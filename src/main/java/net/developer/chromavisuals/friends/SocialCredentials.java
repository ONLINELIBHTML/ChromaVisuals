package net.developer.chromavisuals.friends;

import com.google.gson.*;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.*;
import java.nio.file.attribute.*;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Contains a credential. Kept OUTSIDE shareable configs/profiles; never log or back up its content. */
final class SocialCredentials {
    record Account(String uid,String name,String token) {}
    static final String OFFICIAL_ORIGIN="https://chroma-social.zeevbac2.workers.dev";
    // The suggested service is a UI convenience, never a stored enrollment or network instruction.
    String origin="";
    boolean enabled, share;
    final Map<String,Account> accounts=new HashMap<>();
    final Path path;
    SocialCredentials(Path path) { this.path=path; }
    static SocialCredentials load(Path path) {
        var c=new SocialCredentials(path);
        try {
            if (!Files.isRegularFile(path,LinkOption.NOFOLLOW_LINKS)||Files.size(path)>64*1024)return c;
            var obj=JsonParser.parseString(Files.readString(path)).getAsJsonObject();
            for(var e:obj.getAsJsonObject("accounts").entrySet()) {
                if(c.accounts.size()>=32)break;
                String origin=SocialHttp.origin(e.getKey());if(origin.isEmpty() || !origin.equals(e.getKey()))continue;
                var a=e.getValue().getAsJsonObject();String id=a.get("id").getAsString(), name=a.get("name").getAsString(), token=a.get("token").getAsString();
                if(id.matches("[0-9a-f]{12}") && name.matches("[a-zA-Z0-9_]{1,16}") && token.matches("[a-zA-Z0-9_-]{32,128}"))
                    c.accounts.put(origin,new Account(id,name,token));
            }
            c.origin=SocialHttp.origin(obj.get("origin").getAsString());
            c.enabled=c.accounts.containsKey(c.origin) && obj.get("enabled").getAsBoolean();
            c.share=c.enabled && obj.get("share").getAsBoolean();
            return c;
        }catch(RuntimeException|IOException ignored){ return new SocialCredentials(path); }
    }
    String suggestedOrigin(){return origin.isEmpty()?OFFICIAL_ORIGIN:origin;}
    String savedDisplayName(String rawOrigin){
        var known=accounts.get(SocialHttp.origin(rawOrigin));
        return known==null?"":known.name;
    }
    boolean save(){
        Path temp=null;
        try {
            Files.createDirectories(path.getParent());
            var obj=new JsonObject();obj.addProperty("origin",origin);obj.addProperty("enabled",enabled);obj.addProperty("share",share);
            var saved=new JsonObject();accounts.forEach((k,a)->saved.add(k,SocialHttp.json("id",a.uid,"name",a.name,"token",a.token)));
            obj.add("accounts",saved);
            var permissions=PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------"));
            temp=Files.getFileStore(path.getParent()).supportsFileAttributeView("posix")
                    ?Files.createTempFile(path.getParent(),".chroma-social-",".tmp",permissions)
                    :Files.createTempFile(path.getParent(),".chroma-social-",".tmp");
            try(var chan=FileChannel.open(temp,StandardOpenOption.WRITE)) {
                var bytes=ByteBuffer.wrap(obj.toString().getBytes(StandardCharsets.UTF_8));
                while(bytes.hasRemaining())chan.write(bytes);chan.force(true);
            }
            try{Files.move(temp,path,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}
            catch(AtomicMoveNotSupportedException unsupported){Files.move(temp,path,StandardCopyOption.REPLACE_EXISTING);}
            return true;
        }catch(IOException|RuntimeException bad){return false;}
        finally{if(temp!=null)try{Files.deleteIfExists(temp);}catch(IOException ignored){}}
    }
}
