package qa.extra;

import com.google.gson.*;
import java.nio.file.*;
import java.nio.file.attribute.*;
import java.security.MessageDigest;
import java.util.*;
import java.io.IOException;
import net.caffeinemc.mods.sodium.client.SodiumClientMod;
import net.caffeinemc.mods.sodium.client.config.ConfigManager;
import net.caffeinemc.mods.sodium.client.config.structure.IntegerOption;
import net.caffeinemc.mods.sodium.client.config.structure.BooleanOption;
import net.caffeinemc.mods.sodium.client.gui.SodiumOptions;
import net.caffeinemc.mods.sodium.client.gui.VideoSettingsScreen;
import net.caffeinemc.mods.sodium.client.render.chunk.DeferMode;
import net.developer.chromavisuals.module.effects.OptimizationModule;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.*;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

public final class SupplementalSodiumDurability implements FabricClientGameTest {
    static final Path PROOF=Path.of(System.getenv("CV_PROOF"));
    static final String CASE=System.getenv("EXTRA_CASE"), PHASE=System.getenv("PHASE");
    static final String[] KEYS={"use_entity_culling","use_fog_occlusion","use_block_face_culling","animate_only_visible_textures","chunk_build_defer_mode"};
    static final JsonObject EVIDENCE=new JsonObject();
    static OptimizationModule OPT;
    static Path cfg(){return FabricLoader.getInstance().getConfigDir();}
    static Path file(){return cfg().resolve("sodium-options.json");}
    static Path backup(){return cfg().resolve("chromavisuals/optimization_backup.json");}
    static String read(Path p){try{return Files.readString(p);}catch(IOException e){throw new AssertionError(p.toString(),e);}}
    static void save(String name,String v){try{Files.writeString(PROOF.resolve(name),v);}catch(IOException e){throw new AssertionError(name,e);}}
    static JsonObject obj(Path p){return JsonParser.parseString(read(p)).getAsJsonObject();}
    static void ck(boolean b,String reason){if(!b)throw new AssertionError(reason);}
    static JsonObject vector(boolean cap,boolean face){
        var j=new JsonObject();for(int i=0;i<4;i++)j.addProperty(KEYS[i],i==2?face:cap);
        j.addProperty(KEYS[4],cap?"ALWAYS":"ZERO_FRAMES");return j;
    }
    static JsonObject live(){
        var p=SodiumClientMod.options().performance;var j=new JsonObject();
        j.addProperty(KEYS[0],p.useEntityCulling);j.addProperty(KEYS[1],p.useFogOcclusion);j.addProperty(KEYS[2],p.useBlockFaceCulling);
        j.addProperty(KEYS[3],p.animateOnlyVisibleTextures);j.addProperty(KEYS[4],p.chunkBuildDeferMode.name());return j;
    }
    static JsonObject snapshot(boolean blocked){
        var j=new JsonObject();j.add("memory",live());j.addProperty("guard",SodiumClientMod.options().advanced.cpuRenderAheadLimit);
        j.add("backup",Files.exists(backup())?obj(backup()):new JsonObject());
        if(!blocked)try{
            j.add("disk",obj(file()));
            j.addProperty("mtime",Files.getLastModifiedTime(file()).toString());
            var key=Files.readAttributes(file(),BasicFileAttributes.class).fileKey();if(key!=null)j.addProperty("fileKey",key.toString());
            j.addProperty("sha256",HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(file()))));
        }catch(Exception e){throw new AssertionError("actual config attrs",e);}
        return j;
    }
    static void observe(String phase){var j=snapshot(false);EVIDENCE.add(phase,j);System.out.println("SODIUM_EXTRA_STATE "+CASE+" "+phase+" "+j);}
    static void seedFixture(){
        ck(!OPT.isEnabled(),"fresh optimization off");
        var opts=SodiumClientMod.options();var p=opts.performance;
        p.useEntityCulling=p.useFogOcclusion=p.animateOnlyVisibleTextures=p.useBlockFaceCulling=false;p.chunkBuildDeferMode=DeferMode.ZERO_FRAMES;
        opts.advanced.cpuRenderAheadLimit=3;
        try{SodiumOptions.writeToDisk(opts);}catch(IOException e){throw new AssertionError(e);}
        observe("baseline");
    }
    static void applyUi(ClientGameTestContext c, Boolean face, int guard){
        c.runOnClient(mc->{
            mc.setScreen(VideoSettingsScreen.createScreen(mc.screen));
            ck(mc.screen instanceof VideoSettingsScreen,"Sodium actual menu");
            var setting=(IntegerOption)ConfigManager.CONFIG.getOption(Identifier.parse("sodium:advanced.cpu_render_ahead_limit"));
            ck(setting.isEnabled()&&setting.getAppliedValue()!=guard,"real unowned change");
            setting.modifyValue(guard);
            if(face!=null){
                var tracked=(BooleanOption)ConfigManager.CONFIG.getOption(Identifier.parse("sodium:performance.use_block_face_culling"));
                ck(tracked.isEnabled()&&!Objects.equals(tracked.getAppliedValue(),face),"real tracked change");
                tracked.modifyValue(face); ck(tracked.hasChanged(),"pending tracked edit");
            }
            ck(setting.hasChanged(),"pending unowned edit");
        });
        c.waitTicks(8);
        c.runOnClient(mc->{
            var sc=(VideoSettingsScreen)mc.screen;
            ck(sc.keyReleased(new KeyEvent(GLFW.GLFW_KEY_A,0,GLFW.GLFW_MOD_ALT)),"actual Apply shortcut");
            ck(!ConfigManager.CONFIG.anyOptionChanged()&&SodiumClientMod.options().advanced.cpuRenderAheadLimit==guard&&obj(file()).getAsJsonObject("advanced").get("cpu_render_ahead_limit").getAsInt()==guard,"actual Apply persisted");
            if(face!=null)ck(SodiumClientMod.options().performance.useBlockFaceCulling==face&&obj(file()).getAsJsonObject("performance").get("use_block_face_culling").getAsBoolean()==face,"tracked edit persisted");
            sc.onClose();mc.setScreen(null);
        });
    }
    static void await(ClientGameTestContext c,boolean cap,boolean face){
        c.waitFor(mc->live().equals(vector(cap,face)),240);
    }
    static void awaitApply(ClientGameTestContext c){
        c.waitFor(mc->mc.options.simulationDistance().get()==5,240);
    }
    static void mark(ClientGameTestContext c,String label){c.runOnClient(mc->observe(label));}
    static void disable(ClientGameTestContext c){c.runOnClient(mc->{OPT.setEnabled(false);ck(mc.options.simulationDistance().get()==9,"vanilla memory restored");observe("final");});}
    static void oneCase(ClientGameTestContext c){
        c.runOnClient(mc->{
            seedFixture();mc.options.simulationDistance().set(9);mc.options.entityShadows().set(true);mc.options.menuBackgroundBlurriness().set(7);mc.options.save();
            OPT.sodium.set(!CASE.equals("initially-off"));OPT.mode.setIndex(4);OPT.setEnabled(true);
        });
        awaitApply(c);
        if(CASE.equals("initially-off")){
            await(c,false,false);mark(c,"active");applyUi(c,true,2);mark(c,"edited");disable(c);
        }else{
            await(c,true,true);
            if(CASE.equals("no-save")){mark(c,"active");disable(c);}
            else if(CASE.equals("release-reclaim")){
                applyUi(c,null,2);mark(c,"applied");c.runOnClient(mc->OPT.sodium.set(false));await(c,false,false);mark(c,"released");
                applyUi(c,true,4);mark(c,"edited");c.runOnClient(mc->OPT.sodium.set(true));await(c,true,true);mark(c,"recapped");
                applyUi(c,null,5);mark(c,"applied_again");disable(c);
            }else if(CASE.equals("blocked-then-retry")){
                applyUi(c,null,2);mark(c,"applied");
                c.runOnClient(mc->{
                    Path parked=cfg().resolve("cv-supplemental-parked.json");
                    try{
                        byte[] original=Files.readAllBytes(file());ck(!Files.exists(parked),"fresh fixture");
                        Files.move(file(),parked);
                        try{
                            Files.createDirectory(file());OPT.setEnabled(false);
                            var blocked=snapshot(true);blocked.addProperty("blockedUnchanged",Files.isDirectory(file())&&Arrays.equals(original,Files.readAllBytes(parked)));
                            EVIDENCE.add("blocked",blocked);
                        }finally{
                            if(Files.isDirectory(file()))Files.delete(file());
                            ck(!Files.exists(file()),"obstruction replaced");
                            Files.move(parked,file());
                        }
                        ck(Arrays.equals(original,Files.readAllBytes(file())),"fixture changed parked data");
                        OPT.setEnabled(true);
                    }catch(IOException e){throw new AssertionError(e);}
                });
                awaitApply(c);await(c,true,true);mark(c,"retried");disable(c);
            }else throw new AssertionError(CASE);
        }
    }
    @Override public void runTest(ClientGameTestContext c){
        c.waitForScreen(TitleScreen.class);
        OPT=OptimizationModule.INSTANCE;ck(OPT!=null,"live Optimization initialized");
        var loader=FabricLoader.getInstance();
        String v=loader.getModContainer("chromavisuals").orElseThrow().getMetadata().getVersion().getFriendlyString();
        String sodium=loader.getModContainer("sodium").orElseThrow().getMetadata().getVersion().getFriendlyString();
        ck(v.equals(System.getenv("CV_VERSION"))&&sodium.equals("0.9.2+mc26.1.2")&&!loader.isModLoaded("iris")&&!loader.isModLoaded("sodium-extra"),"exact dependencies");
        if(PHASE.equals("seed")){
            try(TestSingleplayerContext w=c.worldBuilder().create()){
                c.waitFor(mc->mc.level!=null&&mc.player!=null&&mc.screen==null,420);c.waitTicks(5);oneCase(c);
            }
            c.waitForScreen(TitleScreen.class);
            c.runOnClient(mc->{save("extra-"+CASE+".json",EVIDENCE.toString());save("extra-pid.txt",Long.toString(ProcessHandle.current().pid()));save("extra-game-dir.txt",loader.getGameDir().toAbsolutePath().normalize().toString());});
        }else if(PHASE.equals("cold")){
            c.runOnClient(mc->{
                ck(!read(PROOF.resolve("extra-pid.txt")).equals(Long.toString(ProcessHandle.current().pid()))&&read(PROOF.resolve("extra-game-dir.txt")).equals(loader.getGameDir().toAbsolutePath().normalize().toString()),"genuine cold same directory");
                var recorded=obj(PROOF.resolve("extra-"+CASE+".json"));recorded.add("cold",snapshot(false));save("extra-"+CASE+".json",recorded.toString());
            });
        }else throw new AssertionError(PHASE);
        System.out.println("SODIUM_EXTRA_PHASE_PASS "+CASE+" "+PHASE);
    }
}
