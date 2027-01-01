package qa.lifecycle;

import java.nio.file.*;
import java.lang.reflect.*;
import java.util.*;
import com.google.gson.*;
import net.developer.chromavisuals.api.module.*;
import net.developer.chromavisuals.client.gui.ConfigsScreen;
import net.developer.chromavisuals.client.gui.MyModMenuScreen;
import net.developer.chromavisuals.module.effects.OptimizationModule;
import net.developer.chromavisuals.module.effects.ParticlePackModules.RainRipplesModule;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.*;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.screens.TitleScreen;
import org.lwjgl.glfw.GLFW;

/** Disposable data only. No replacement of Options, files, tick, lifecycle or renderer. */
public final class LifecycleProof implements FabricClientGameTest {
    static final String PROFILE="Lifecycle-22", SCENARIO=System.getenv("SCENARIO"), PHASE=System.getenv("PHASE");
    static final boolean STOP="stopping".equals(SCENARIO);
    static final boolean CANDIDATE="candidate".equals(System.getenv("MODE"));
    static final Path PROOF=Path.of(System.getenv("CV_PROOF"));
    // The game-test runner itself overwrites renderDistance/clouds/chunk fade/anisotropy on init.
    // Do not use those values as a cross-process oracle. It does not reset these three to constants.
    static final List<String> COLD=List.of("simulationDistance","entityShadows","menuBackgroundBlurriness");
    static final Gson G=new Gson();
    static String baselineFile,cappedFile; static boolean savedBob;
    static Path optionsFile(){return FabricLoader.getInstance().getGameDir().resolve("options.txt");}
    static Map<String,String> lines(String raw){var m=new TreeMap<String,String>();for(String l:raw.split("\n")){int n=l.indexOf(':');if(n>=0)m.put(l.substring(0,n),l.substring(n+1));}return m;}
    static String unmodified(String raw,Set<String> tracked){var b=new StringBuilder();for(String l:raw.split("(?<=\n)",-1)){int n=l.indexOf(':');if(n<0||!tracked.contains(l.substring(0,n)))b.append(l);}return b.toString();}
    static <T> T mod(Class<T> cls) { return ModuleManager.all().stream().filter(cls::isInstance).map(cls::cast).findFirst().orElseThrow(); }
    static void ck(boolean ok,String why) { if(!ok)throw new AssertionError(why); }
    static NumberSetting density(){return (NumberSetting)mod(RainRipplesModule.class).settings().stream().filter(s->s.name().equals("Density")).findFirst().orElseThrow();}
    static Path cfg(){return FabricLoader.getInstance().getConfigDir().resolve("chromavisuals");}
    static Path backup(){return cfg().resolve("optimization_backup.json");}
    static Path profile(){return ConfigsScreen.profilesDir().resolve(PROFILE+".json");}
    static Map<String,String> data(Path p){
        try{var obj=JsonParser.parseString(Files.readString(p)).getAsJsonObject();var m=new TreeMap<String,String>();obj.entrySet().forEach(e->m.put(e.getKey(),e.getValue().getAsString()));return m;}
        catch(Exception e){throw new AssertionError("File "+p.getFileName(),e);}
    }
    static void write(String file,String s){try{Files.writeString(PROOF.resolve(file),s);}catch(Exception ex){throw new AssertionError(ex);}}
    static String read(Path p){try{return Files.readString(p);}catch(Exception ex){throw new AssertionError(ex);}}
    static Map<String,String> cold(Map<String,String> all){var m=new TreeMap<String,String>();for(String k:COLD){ck(all.containsKey(k),"missing cold field "+k+" "+all.keySet());m.put(k,all.get(k));}return m;}
    static void event(String tag,Object value){System.out.println("CHROMA_LIFE_DATA "+SCENARIO+" "+tag+" "+G.toJson(value));}
    static String s(Object v){return v instanceof Enum<?> e?e.name():String.valueOf(v);}
    // Independent oracle: public options, not OptimizationModule.options()/target()/applied.
    static Map<String,String> actual(Options o){
        var m=new TreeMap<String,String>();m.put("renderDistance",s(o.renderDistance().get()));m.put("simulationDistance",s(o.simulationDistance().get()));
        m.put("entityDistanceScaling",s(o.entityDistanceScaling().get()));m.put("particles",s(o.particles().get()));m.put("cloudStatus",s(o.cloudStatus().get()));
        m.put("cloudRange",s(o.cloudRange().get()));m.put("weatherRadius",s(o.weatherRadius().get()));m.put("cutoutLeaves",s(o.cutoutLeaves().get()));
        m.put("improvedTransparency",s(o.improvedTransparency().get()));m.put("ambientOcclusion",s(o.ambientOcclusion().get()));
        m.put("biomeBlendRadius",s(o.biomeBlendRadius().get()));m.put("mipmapLevels",s(o.mipmapLevels().get()));m.put("maxAnisotropyBit",s(o.maxAnisotropyBit().get()));
        m.put("textureFiltering",s(o.textureFiltering().get()));m.put("entityShadows",s(o.entityShadows().get()));m.put("chunkSectionFadeInTime",s(o.chunkSectionFadeInTime().get()));
        m.put("menuBackgroundBlurriness",s(o.menuBackgroundBlurriness().get()));m.put("inactivityFpsLimit",s(o.inactivityFpsLimit().get()));ck(m.size()==18,"18 tracked vanilla options");return m;
    }
    static Map<String,String> disk(){
        try{var m=new TreeMap<String,String>();for(String line:Files.readAllLines(FabricLoader.getInstance().getGameDir().resolve("options.txt"))){
            int col=line.indexOf(':');if(col>=0&&COLD.contains(line.substring(0,col)))m.put(line.substring(0,col),line.substring(col+1));
        }return cold(m);}catch(Exception e){throw new AssertionError(e);}
    }
    static void checkCap(Minecraft mc,int chunks){
        var o=mc.options;ck(o.renderDistance().get()==chunks && o.simulationDistance().get()==5 && !o.entityShadows().get() && o.menuBackgroundBlurriness().get()==0,"actual capped options "+actual(o));
    }
    static void callback(ConfigsScreen screen,String name){
        try{Method m=ConfigsScreen.class.getDeclaredMethod(name);m.setAccessible(true);m.invoke(screen);}
        catch(Exception ex){throw new AssertionError(name,ex);}
    }
    static String status(ConfigsScreen screen){
        try{var f=ConfigsScreen.class.getDeclaredField("status");f.setAccessible(true);return (String)f.get(screen);}
        catch(Exception e){throw new AssertionError(e);}
    }
    static void recordProfile(Minecraft mc){
        var menu=mc.screen;
        var sc=new ConfigsScreen(menu);mc.setScreen(sc);ck(ConfigsScreen.profileNames().isEmpty(),"profile needs fresh dedicated instance");
        try{var f=ConfigsScreen.class.getDeclaredField("nameText");f.setAccessible(true);f.set(sc,PROFILE);}catch(Exception e){throw new AssertionError(e);}
        // Actual Save and Apply callbacks; API setters arrange the selected cosmetic setting.
        var rain=mod(RainRipplesModule.class);rain.setEnabled(true);density().set(17);
        callback(sc,"onSave");ck(Files.isRegularFile(profile()),"named profile saved; status="+status(sc));
        var saved=JsonParser.parseString(read(profile())).getAsJsonObject().getAsJsonObject("modules").getAsJsonObject("Rain Ripples");
        ck(saved.get("enabled").getAsBoolean()&&Float.parseFloat(saved.get("Density").getAsString())==17,"unexpected persisted profile "+saved);
        // The preview computes a diff against live settings. Changing live settings after
        // a preview makes the summary stale; Apply must refuse once and refresh it.
        rain.setEnabled(false);density().set(2);callback(sc,"onLoad");
        String staleStatus=status(sc);
        ck(!rain.isEnabled()&&density().get()==2&&(staleStatus.equals("Data changed. Review the updated preview.")
                ||staleStatus.equals("Данные изменились, проверьте новый предпросмотр.")),"stale preview did not safely refresh: "+staleStatus);
        event("stale-preview-no-write",staleStatus);
        // Reopen as an ordinary user with a fresh preview of the sole named profile,
        // then Apply once. No direct modification to preview, selection or summary.
        mc.setScreen(menu);
        sc=new ConfigsScreen(menu);mc.setScreen(sc);
        callback(sc,"onLoad");
        ck(rain.isEnabled() && density().get()==17 && (status(sc).startsWith("Applied: "+PROFILE)||status(sc).startsWith("Применён: "+PROFILE)),
                "saved cosmetic profile applied; status="+status(sc)+" enabled="+rain.isEnabled()+" density="+density().get());
        mc.setScreen(null);event("J-profile-save-disturb-apply",List.of(PROFILE,17,status(sc)));
    }
    static void awaitWorld(ClientGameTestContext c){c.waitFor(mc->mc.level!=null&&mc.player!=null&&mc.screen==null,420);c.waitTicks(5);}
    void seed(ClientGameTestContext c){
        var opt=OptimizationModule.INSTANCE;
        ck(!STOP||"stopping".equals(SCENARIO),"scenario");
        try(TestSingleplayerContext w=c.worldBuilder().create()){
            awaitWorld(c);c.getInput().pressKey(GLFW.GLFW_KEY_J);c.waitFor(mc->mc.screen instanceof MyModMenuScreen,180);
            c.runOnClient(mc->{
                ck(!opt.isEnabled()&&!mod(RainRipplesModule.class).isEnabled(),"fresh default module state");
                recordProfile(mc);
                var o=mc.options;o.renderDistance().set(7);o.simulationDistance().set(9);o.entityShadows().set(true);o.menuBackgroundBlurriness().set(7);
                ck(o.renderDistance().get()==7&&o.simulationDistance().get()==9&&o.entityShadows().get()&&o.menuBackgroundBlurriness().get()==7,"baseline was actually accepted");
                var orig=actual(o);write("original.json",G.toJson(orig));o.save();baselineFile=read(optionsFile());ck(disk().equals(cold(orig)),"baseline options not durably written");event("baseline",orig);
                opt.mode.setIndex(5);ck("Laptop 4 GB".equals(opt.mode.get()),"Laptop mode");opt.setEnabled(true);
            });
            c.waitFor(mc->mc.options.renderDistance().get()==4,240);
            c.runOnClient(mc->{checkCap(mc,4);ck(data(backup()).equals(data(PROOF.resolve("original.json"))),"backup must contain all 18 original vanilla values exactly");
                event("laptop-durable-backup-verified",actual(mc.options));opt.mode.setIndex(4);ck("Potato".equals(opt.mode.get()),"Potato mode");});
            c.waitFor(mc->mc.options.renderDistance().get()==3,240);
            c.runOnClient(mc->{checkCap(mc,3);ck(data(backup()).equals(data(PROOF.resolve("original.json"))),"preset switch overwrote the original backup");event("potato",actual(mc.options));});
        }
        c.waitForScreen(TitleScreen.class);
        c.runOnClient(mc->{ck(mc.player==null&&mc.level==null,"left first world");ck(mod(RainRipplesModule.class).isEnabled()&&density().get()==17,"lost cosmetic at title");checkCap(mc,3);});
        try(TestSingleplayerContext w=c.worldBuilder().create()){
            awaitWorld(c);c.getInput().pressKey(GLFW.GLFW_KEY_J);c.waitFor(mc->mc.screen instanceof MyModMenuScreen,180);
            c.runOnClient(mc->{
                checkCap(mc,3);ck(mod(RainRipplesModule.class).isEnabled()&&density().get()==17&&Files.isRegularFile(profile()),"lost cosmetic in second world");
                mc.setScreen(null);
                // Model the vanilla Save action (e.g. user left Options while preset was active).
                // Do not save after disable or on stop: doing so would mask a persistence bug.
                mc.options.save();cappedFile=read(optionsFile()); savedBob=mc.options.bobView().get();
                if(CANDIDATE&&!STOP){mc.options.bobView().set(!savedBob);ck(lines(cappedFile).get("bobView").equals(Boolean.toString(savedBob)),"persisted bobView key");}
                var capped=cold(actual(mc.options));ck(disk().equals(capped),"test did not materialize capped simulation/shadows/blur on disk "+disk());
                write("capped.json",G.toJson(capped));event("second-world-vanilla-save-while-active",capped);
            });
            if(!STOP && CANDIDATE) {
                // Failure-injection in this fresh synthetic runtime only. Keep the actual
                // capped file byte-identical; a directory makes a save to options.txt
                // impossible even on the CI account. No direct production method calls.
                c.runOnClient(mc->blockedSaveThenRetry(mc,opt));
                c.waitFor(mc->mc.options.renderDistance().get()==3,240);
                c.runOnClient(mc->{checkCap(mc,3);ck(data(backup()).equals(data(PROOF.resolve("original.json"))),"retry captured capped values instead of retained originals");
                    event("retry-preset-from-retained-backup",actual(mc.options));});
            }
            if(!STOP) c.runOnClient(mc->{
                opt.setEnabled(false);ck(actual(mc.options).equals(data(PROOF.resolve("original.json"))),"disable failed to restore 18 live vanilla options");
                ck(data(backup()).isEmpty(),"disable failed to clear live backup after restoring");
                event("disable-memory",actual(mc.options));event("immediate-disk-after-disable",disk());
                write("disabled-immediate.json",G.toJson(disk()));
                if(CANDIDATE){
                    String repaired=read(optionsFile());var a=lines(baselineFile);var b=lines(cappedFile);var delta=new HashSet<>(b.keySet());delta.retainAll(a.keySet());delta.removeIf(k->Objects.equals(a.get(k),b.get(k)));
                    ck(delta.containsAll(COLD)&&delta.size()<=18,"fixture changed expected tracked fields");
                    ck(unmodified(repaired,delta).equals(unmodified(cappedFile,delta)),"unrelated options file bytes changed");
                    for(String key:delta)ck(Objects.equals(lines(repaired).get(key),a.get(key)),"disk option not restored: "+key);
                    ck(mc.options.bobView().get()!=savedBob&&lines(repaired).get("bobView").equals(Boolean.toString(savedBob)),"in-memory-only bobView leaked to disk");
                    event("unrelated-preference-isolated",Map.of("disk",savedBob,"memory",!savedBob,"changedTrackedKeys",delta.size()));
                    mc.options.bobView().set(savedBob);
                }
            });
        }
        c.waitForScreen(TitleScreen.class);
        c.runOnClient(mc->{ck(mc.level==null&&mc.player==null&&opt.isEnabled()==STOP,"title/stop flag mismatch");
            ck(STOP?data(backup()).equals(data(PROOF.resolve("original.json"))):data(backup()).isEmpty(),"backup at title");
            write("game-dir.txt",FabricLoader.getInstance().getGameDir().toAbsolutePath().normalize().toString());
            write("seed-pid.txt",Long.toString(ProcessHandle.current().pid()));
            event("before-natural-client-shutdown",Map.of("mode",opt.mode.get(),"enabled",opt.isEnabled(),"disk",disk()));});
    }
    static void blockedSaveThenRetry(Minecraft mc,OptimizationModule opt) {
        Path dir=FabricLoader.getInstance().getGameDir().toAbsolutePath().normalize();
        Path file=dir.resolve("options.txt"), parked=dir.resolve("cv-qa-parked-options.txt");
        try{
            ck(Files.isRegularFile(profile())&&Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS)&&!Files.exists(parked,LinkOption.NOFOLLOW_LINKS),
                "failure fixture is not a fresh disposable instance");
            byte[] capped=Files.readAllBytes(file);
            Files.move(file,parked);
            try{
                Files.createDirectory(file);
                opt.setEnabled(false);
                ck(!opt.isEnabled(),"failure must not re-enable Optimization");
                ck(actual(mc.options).equals(data(PROOF.resolve("original.json"))),"failed save must still restore all 18 live values");
                ck(data(backup()).equals(data(PROOF.resolve("original.json"))),"failed save erased unrecovered originals");
                ck(Files.isDirectory(file,LinkOption.NOFOLLOW_LINKS),"fixture was unexpectedly replaced instead of write failing");
                write("failed-save-backup.json",G.toJson(data(backup())));
                event("blocked-save-live-restored-backup-retained",Map.of("options",actual(mc.options),"backupEntries",data(backup()).size()));
            }finally{
                // Only the empty obstruction created above; never erase actual preferences.
                if(Files.isDirectory(file,LinkOption.NOFOLLOW_LINKS))Files.delete(file);
                ck(!Files.exists(file,LinkOption.NOFOLLOW_LINKS),"failure obstruction not clean");
                Files.move(parked,file);
            }
            ck(Arrays.equals(capped,Files.readAllBytes(file))&&disk().equals(data(PROOF.resolve("capped.json"))),"retry fixture changed capped disk bytes");
            opt.setEnabled(true); // ordinary next world tick, not direct apply/restore
        }catch(Exception ex){throw new AssertionError("failed save test fixture",ex);}
    }
    void reopen(ClientGameTestContext c){
        c.runOnClient(mc->{
            ck(!read(PROOF.resolve("seed-pid.txt")).equals(Long.toString(ProcessHandle.current().pid())),"not a fresh JVM");
            ck(read(PROOF.resolve("game-dir.txt")).equals(FabricLoader.getInstance().getGameDir().toAbsolutePath().normalize().toString()),"different run directory");
            ck(ConfigsScreen.profileNames().contains(PROFILE)&&Files.isRegularFile(profile()),"profile absent on second startup");
            ck(mod(RainRipplesModule.class).isEnabled()&&density().get()==17,"cosmetic enabled/setting not loaded by client startup");
            ck(OptimizationModule.INSTANCE.isEnabled()==STOP&&"Potato".equals(OptimizationModule.INSTANCE.mode.get()),"module prefs after a genuine restart");
            var target=cold(data(PROOF.resolve("original.json")));var observed=cold(actual(mc.options));var onDisk=disk();
            event("second-jvm-cold-options",Map.of("expected",target,"actual",observed,"disk",onDisk));
            // Preserve complete observations even on real failures; final workflow validator enforces them.
            write("cold.json",G.toJson(observed));write("cold-disk.json",G.toJson(onDisk));
        });
    }
    @Override public void runTest(ClientGameTestContext c){
        c.waitForScreen(TitleScreen.class);ck("stopping".equals(SCENARIO)||"disabled".equals(SCENARIO),"unknown scenario");
        if("seed".equals(PHASE))seed(c);else if("reopen".equals(PHASE))reopen(c);else throw new AssertionError("unknown phase");
        c.waitForScreen(TitleScreen.class);System.out.println("CHROMA_LIFE_PHASE_PASS "+SCENARIO+" "+PHASE);
    }
}
