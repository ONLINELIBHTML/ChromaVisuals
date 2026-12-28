package net.developer.chromavisuals.qa;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;
import java.nio.file.*;
public final class MigrationSeed implements PreLaunchEntrypoint {
 public void onPreLaunch() {
  try {
   String phase=System.getenv("CV_PHASE"); Path root=FabricLoader.getInstance().getGameDir().toRealPath(), cfg=FabricLoader.getInstance().getConfigDir().toAbsolutePath().normalize();
   if (!"true".equals(System.getenv("GITHUB_ACTIONS"))||!root.startsWith(Path.of(System.getenv("GITHUB_WORKSPACE")).resolve("game").toRealPath())||!cfg.startsWith(root)) throw new AssertionError("QA only in isolated checked-out CI workspace: "+root+" cfg="+cfg);
   Path proof=Path.of(System.getenv("CV_PROOF")), id=proof.resolve("instance-id.txt"),opts=root.resolve("options.txt");
   if(phase.equals("bootstrap")){ Files.writeString(id,root.toString()); }
   else if(!Files.readString(id).equals(root.toString()))throw new AssertionError("instance changed");
   if(phase.equals("upgrade")){
    Path fixture=Path.of(System.getenv("CV_FIXTURE"));
    for(String n:new String[]{"legacy.json","modules.json","hud_layout.json","configs/Legacy Silk to Jewels.json"}){
     Path dest=cfg.resolve("chromavisuals").resolve(n);Files.createDirectories(dest.getParent());Files.copy(fixture.resolve("config/chromavisuals").resolve(n),dest,StandardCopyOption.REPLACE_EXISTING);
    }
    // Full options.txt written by real vanilla options in the disposable bootstrap instance; retain it unchanged.
    if(!Files.isRegularFile(opts)||!Files.readString(opts).contains("entityShadows:true")) throw new AssertionError("missing bootstrap options in live instance");
   }
   if(phase.equals("restart")&&(!Files.exists(cfg.resolve("chromavisuals/legacy.json"))||!Files.isRegularFile(opts))) throw new AssertionError("instance not retained");
   System.out.println("CV_MIGRATION_PRELAUNCH phase="+phase+" dir="+root.getFileName());
  }catch(Exception e){throw new AssertionError(e);}
 }
}