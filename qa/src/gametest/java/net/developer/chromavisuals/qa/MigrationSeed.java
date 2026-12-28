package net.developer.chromavisuals.qa;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.HexFormat;
public final class MigrationSeed implements PreLaunchEntrypoint {
 static final String[] FILES={"options.txt","config/chromavisuals/legacy.json","config/chromavisuals/modules.json","config/chromavisuals/hud_layout.json","config/chromavisuals/configs/Legacy Silk to Jewels.json"};
 static void ok(boolean b,String msg){if(!b)throw new AssertionError(msg);}
 static Path instance() throws Exception {Path d=FabricLoader.getInstance().getGameDir().toRealPath();
  ok("true".equals(System.getenv("GITHUB_ACTIONS"))&&d.startsWith(Path.of(System.getenv("GITHUB_WORKSPACE")).resolve("game").toRealPath())&&FabricLoader.getInstance().getConfigDir().toAbsolutePath().normalize().equals(d.resolve("config")), "isolated CI only: "+d);return d;}
 static Path snapshots(){return Path.of(System.getenv("CV_PROOF")).resolve("native-snapshots");}
 static String digest(Path f)throws Exception{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(f)));}
 static void copy(Path from,Path to)throws Exception{ok(Files.isRegularFile(from),"missing data: "+from);Files.createDirectories(to.getParent());Files.copy(from,to,StandardCopyOption.REPLACE_EXISTING);ok(Files.mismatch(from,to)==-1,"copy changed: "+to.getFileName());}
 public static void save(String tag){
  try{Path root=instance(),snap=snapshots().resolve(tag);
   for(String n:FILES){if(tag.equals("vanilla")&&!n.equals("options.txt"))continue;Path a=root.resolve(n),b=snap.resolve(n);copy(a,b);Files.writeString(snap.resolve(n+".sha256"),digest(a));System.out.println("CV_MIGRATION_SNAPSHOT "+tag+" "+n+" "+digest(b));}
  }catch(Exception e){throw new AssertionError(e);}
 }
 public void onPreLaunch(){
  try{String phase=System.getenv("CV_PHASE");Path root=instance();
   if(!phase.equals("bootstrap")){
    String tag=phase.equals("upgrade")?"vanilla":"edited";Path snap=snapshots().resolve(tag),fixture=Path.of(System.getenv("CV_FIXTURE"));
    for(String n:FILES){Path existing=root.resolve(n);
     if(phase.equals("upgrade")&&!n.equals("options.txt")){copy(fixture.resolve(n),existing);continue;}
     Path saved=snap.resolve(n);String recorded=Files.readString(snap.resolve(n+".sha256"));
     ok(digest(saved).equals(recorded),"snapshot changed: "+n);copy(saved,existing);ok(digest(existing).equals(recorded),"snapshot restore: "+n);
     System.out.println("CV_MIGRATION_RESTORED "+tag+" "+n+" "+recorded);}
   } System.out.println("CV_MIGRATION_PRELAUNCH phase="+phase+" dir="+root.getFileName());
  }catch(Exception e){throw new AssertionError(e);}
 }
}