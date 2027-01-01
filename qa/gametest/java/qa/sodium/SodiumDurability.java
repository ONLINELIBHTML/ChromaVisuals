package qa.sodium;

import com.google.gson.*;
import java.nio.file.*;
import java.io.IOException;
import net.caffeinemc.mods.sodium.client.SodiumClientMod;
import net.caffeinemc.mods.sodium.client.config.ConfigManager;
import net.caffeinemc.mods.sodium.client.config.structure.IntegerOption;
import net.caffeinemc.mods.sodium.client.gui.SodiumOptions;
import net.caffeinemc.mods.sodium.client.gui.VideoSettingsScreen;
import net.caffeinemc.mods.sodium.client.render.chunk.DeferMode;
import net.developer.chromavisuals.client.gui.MyModMenuScreen;
import net.developer.chromavisuals.module.effects.OptimizationModule;
import net.developer.chromavisuals.compat.IrisCompat;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.*;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

/** Isolated instance: two genuine processes, external mod's public models and actual Apply UI shortcut. */
public final class SodiumDurability implements FabricClientGameTest {
    private static final Path PROOF=Path.of(System.getenv("CV_PROOF"));
    private static final String MATRIX=System.getenv("CV_MATRIX"), PHASE=System.getenv("PHASE"), SCENARIO=System.getenv("SCENARIO");
    private static final boolean STOP="stopping".equals(SCENARIO);
    static void ck(boolean ok,String reason){if(!ok)throw new AssertionError(reason);}
    static Path config(){return FabricLoader.getInstance().getConfigDir();}
    static Path file(){return config().resolve("sodium-options.json");}
    static String read(Path path){try{return Files.readString(path);}catch(IOException e){throw new AssertionError(path.toString(),e);}}
    static void save(String name,String s){try{Files.writeString(PROOF.resolve(name),s);}catch(IOException e){throw new AssertionError(name,e);}}
    static JsonObject object(Path path){return JsonParser.parseString(read(path)).getAsJsonObject();}
    static String version(String mod){return FabricLoader.getInstance().getModContainer(mod).orElseThrow().getMetadata().getVersion().getFriendlyString();}
    static final String[] OWN={"use_entity_culling","use_fog_occlusion","use_block_face_culling","animate_only_visible_textures","chunk_build_defer_mode"};
    static JsonObject owned(JsonObject d){var p=d.getAsJsonObject("performance");var j=new JsonObject();for(String k:OWN)j.add(k,p.get(k).deepCopy());return j;}
    static JsonObject live(){
        var p=SodiumClientMod.options().performance;var j=new JsonObject();
        j.addProperty(OWN[0],p.useEntityCulling);j.addProperty(OWN[1],p.useFogOcclusion);j.addProperty(OWN[2],p.useBlockFaceCulling);
        j.addProperty(OWN[3],p.animateOnlyVisibleTextures);j.addProperty(OWN[4],p.chunkBuildDeferMode.name());return j;
    }
    static void snapshot(String label,Minecraft mc){
        var values=new JsonObject(); values.add("sodiumMemory",live());values.add("sodiumDisk",object(file()));
        var vanilla=new JsonObject();vanilla.addProperty("simulationDistance",mc.options.simulationDistance().get());
        vanilla.addProperty("entityShadows",mc.options.entityShadows().get());vanilla.addProperty("menuBackgroundBlurriness",mc.options.menuBackgroundBlurriness().get());
        values.add("vanillaMemory",vanilla);values.addProperty("unrelatedMemory",SodiumClientMod.options().advanced.cpuRenderAheadLimit);
        save(label+".json",values.toString());System.out.println("SODIUM_SETTINGS "+MATRIX+" "+SCENARIO+" "+label+" "+live()+" guard="+SodiumClientMod.options().advanced.cpuRenderAheadLimit+" vanilla="+vanilla);
    }
    void seed(ClientGameTestContext c){
        var opt=OptimizationModule.INSTANCE;
        try(TestSingleplayerContext w=c.worldBuilder().create()){
            c.waitFor(mc->mc.player!=null&&mc.level!=null&&mc.screen==null,420);c.waitTicks(5);
            c.getInput().pressKey(GLFW.GLFW_KEY_J);c.waitFor(mc->mc.screen instanceof MyModMenuScreen,180);
            c.runOnClient(mc->{
                ck(!opt.isEnabled()&&opt.sodium.get(),"expected Optimization off and Sodium integration default");
                mc.setScreen(null); var so=SodiumClientMod.options();var p=so.performance;
                p.useEntityCulling=p.useFogOcclusion=p.useBlockFaceCulling=p.animateOnlyVisibleTextures=false;p.chunkBuildDeferMode=DeferMode.ZERO_FRAMES;
                so.advanced.cpuRenderAheadLimit=3;
                try{SodiumOptions.writeToDisk(so);}catch(IOException e){throw new AssertionError(e);}
                mc.options.simulationDistance().set(9);mc.options.entityShadows().set(true);mc.options.menuBackgroundBlurriness().set(7);mc.options.save();
                ck(owned(object(file())).equals(live()),"preseeded options not durable");
                snapshot("baseline",mc);opt.mode.setIndex(4);ck(opt.mode.get().equals("Potato"),"wrong preset");opt.setEnabled(true);
            });
            c.waitFor(mc->mc.options.simulationDistance().get()==5 && SodiumClientMod.options().performance.chunkBuildDeferMode==DeferMode.ALWAYS,240);
            c.runOnClient(mc->{
                var capped=live();for(int i=0;i<4;i++)ck(capped.get(OWN[i]).getAsBoolean(),"not capped: "+OWN[i]);
                ck(owned(object(file())).equals(object(PROOF.resolve("baseline.json")).getAsJsonObject("sodiumMemory")),"apply changed Sodium file before the user's settings save");
                backupProof();mc.options.save();mc.setScreen(VideoSettingsScreen.createScreen(mc.screen));
                ck(mc.screen instanceof VideoSettingsScreen,"did not open Sodium's real video settings screen");
                var setting=(IntegerOption)ConfigManager.CONFIG.getOption(Identifier.parse("sodium:advanced.cpu_render_ahead_limit"));
                ck(setting.isEnabled()&&setting.getAppliedValue()==3,"unrelated ordinary setting cannot be changed");
                setting.modifyValue(2);ck(setting.hasChanged(),"Sodium didn't register the user's pending change");
            });
            // Screen render enables/disables its actual Apply button based on dirty option state.
            c.waitTicks(8);
            c.runOnClient(mc->{
                var screen=(VideoSettingsScreen)mc.screen;
                ck(screen.keyReleased(new KeyEvent(GLFW.GLFW_KEY_A,0,GLFW.GLFW_MOD_ALT)),"Sodium Apply shortcut not dispatched");
                ck(!ConfigManager.CONFIG.anyOptionChanged(),"Sodium didn't apply pending edit");
                var stored=object(file());ck(stored.getAsJsonObject("advanced").get("cpu_render_ahead_limit").getAsInt()==2 && SodiumClientMod.options().advanced.cpuRenderAheadLimit==2,"unrelated actual Apply not persisted");
                snapshot("after-apply",mc);screen.onClose();mc.setScreen(null);
                if(!STOP){
                    opt.setEnabled(false);
                    ck(live().equals(object(PROOF.resolve("baseline.json")).get("sodiumMemory")),"runtime Sodium values not restored on disable");
                    snapshot("after-disable",mc);
                }
            });
        }
        c.waitForScreen(TitleScreen.class);
        c.runOnClient(mc->{
            ck(opt.isEnabled()==STOP,"unexpected enabled flag on leaving world");
            save("game-dir.txt",FabricLoader.getInstance().getGameDir().toAbsolutePath().normalize().toString());save("seed-pid.txt",Long.toString(ProcessHandle.current().pid()));
        });
    }
    static void backupProof(){
        var backup=object(config().resolve("chromavisuals/optimization_backup.json"));
        for(String f:new String[]{"useEntityCulling","useFogOcclusion","useBlockFaceCulling","animateOnlyVisibleTextures"})
            ck(backup.get("sodium:performance."+f).getAsString().equals("false"),"wrong unmodified Sodium original: "+f);
        ck(backup.get("sodium:performance.chunkBuildDeferMode").getAsString().equals("ZERO_FRAMES"),"wrong original defer mode");
    }
    @Override public void runTest(ClientGameTestContext c){
        c.waitForScreen(TitleScreen.class);
        ck(version("chromavisuals").equals(System.getenv("CV_VERSION")),"unexpected product "+version("chromavisuals"));
        ck(version("sodium").contains("0.9.2"),"unexpected Sodium "+version("sodium"));
        ck(FabricLoader.getInstance().isModLoaded("iris")==MATRIX.equals("C"),"wrong matrix "+MATRIX);
        ck(!FabricLoader.getInstance().isModLoaded("sodium-extra"),"unrequested extra");
        if(MATRIX.equals("C"))ck(version("iris").contains("1.11.4")&&!IrisCompat.shaderActive(),"unexpected Iris version or shader state");
        if(PHASE.equals("seed"))seed(c);else if(PHASE.equals("cold"))c.runOnClient(mc->{
            ck(!read(PROOF.resolve("seed-pid.txt")).equals(Long.toString(ProcessHandle.current().pid())),"not new JVM");
            ck(read(PROOF.resolve("game-dir.txt")).equals(FabricLoader.getInstance().getGameDir().toAbsolutePath().normalize().toString()),"not same directory");snapshot("cold",mc);
        });else throw new AssertionError(PHASE);
        System.out.println("SODIUM_PHASE_PASS "+MATRIX+" "+SCENARIO+" "+PHASE+" sodium="+version("sodium")+" iris="+(MATRIX.equals("C")?version("iris"):"absent"));
    }
}
