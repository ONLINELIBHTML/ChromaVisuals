package net.developer.chromavisuals.client.gui;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.*;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.client.ChromaVisualsClient;
import net.developer.chromavisuals.api.module.*;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.config.HudLayout;
import net.developer.chromavisuals.module.effects.OptimizationModule;
import net.developer.chromavisuals.friends.SocialClient;
import org.lwjgl.glfw.GLFW;
import java.nio.file.*;
import java.util.*;
public final class MigrationProof implements FabricClientGameTest{
 static void ok(boolean b,String message){if(!b)throw new AssertionError(message);}
 static Module aura(){return ModuleManager.all().stream().filter(a->a.name().equals("Aura")).findFirst().orElseThrow();}
 static Setting setting(String key){return aura().settings().stream().filter(s->s.name().equals(key)).findFirst().orElseThrow();}
 static void verify(int key,int accent,int x,int y){
  ok(aura().isEnabled()&&aura().keybind().key()==key,"Aura enabled/key "+aura().keybind().key()+" expected "+key);
  ok(((ModeSetting)setting("Shape")).get().equals("Wings")&&((ModeSetting)setting("Aura Finish")).get().equals("Jewels"),"Wings/Jewels");
  ok(setting("Color").serialize().equals("24,70,110,150,c")&&setting("In First Person").serialize().equals("false"),"RGBA and perspective");
  ok(ModConfig.hudStyle==2&&ModConfig.menuAccentR==accent&&ModConfig.menuUiScale==.8f,"global:"+ModConfig.hudStyle+","+ModConfig.menuAccentR+","+ModConfig.menuUiScale);
  ok(ModConfig.descriptionsRussian&&ModConfig.favorites.containsAll(List.of("Aura","Fog")),"RU/favorites");
  ok(Arrays.equals(HudLayout.get("group:1",-1,-1),new int[]{x,y})&&HudLayout.scale("group:1")==1.5f,"HUD position and scale");
 }
 static void guard(){
  ok(!SocialClient.enabled()&&ShortcutProbe.CALLS.get()==0,"unexpected Social activity");
  try{var m=net.developer.chromavisuals.friends.SocialHttp.class.getDeclaredMethod("exchange",String.class,String.class,String.class,com.google.gson.JsonObject.class);m.setAccessible(true);m.invoke(null,"",null,"",null);throw new AssertionError("no tripwire");}
  catch(java.lang.reflect.InvocationTargetException e){ok(e.getCause() instanceof ShortcutProbe.Stop && ShortcutProbe.CALLS.getAndSet(0)==1,"failed calibration");}
  catch(ReflectiveOperationException e){throw new AssertionError(e);}
 }
 static void options(Minecraft mc,boolean shadows,int blur){
  ok(mc.options.entityShadows().get()==shadows&&mc.options.menuBackgroundBlurriness().get()==blur,"vanilla options actual "+mc.options.entityShadows().get()+","+mc.options.menuBackgroundBlurriness().get()+" expected "+shadows+","+blur);
 }
 @Override public void runTest(ClientGameTestContext c){
  String phase=System.getenv("CV_PHASE");c.waitForScreen(TitleScreen.class);c.runOnClient(mc->guard());
  if(phase.equals("bootstrap")){
   c.runOnClient(mc->{mc.options.entityShadows().set(true);mc.options.menuBackgroundBlurriness().set(7);mc.options.save();options(mc,true,7);net.developer.chromavisuals.qa.MigrationSeed.save("vanilla");});
   System.out.println("CV_MIGRATION_PASS bootstrap vanilla saved");return;
  }
  boolean up=phase.equals("upgrade");
  c.runOnClient(mc->{verify(up?78:82,up?81:104,up?189:126,up?74:43);options(mc,true,7);});
  try(TestSingleplayerContext world=c.worldBuilder().create()){
   world.getClientLevel().waitForChunksRender(); c.waitFor(mc->mc.player!=null&&mc.screen==null,180);
   c.getInput().pressKey(GLFW.GLFW_KEY_J);c.waitForScreen(MyModMenuScreen.class);
   c.runOnClient(mc->verify(up?78:82,up?81:104,up?189:126,up?74:43));
   c.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);c.waitFor(mc->mc.screen==null&&mc.player!=null,120);
   if(up){
    c.runOnClient(mc->{try{
     var profile=LocalProfiles.readForPreview(ConfigsScreen.profilesDir().resolve("Legacy Silk to Jewels.json"));ok(!profile.backup(),"profile not primary");
     setting("Shape").deserialize("0");aura().keybind().setKey(79);
     ok(LocalProfiles.applySafely(profile.data(),false).error()==null,"profile application rejected");verify(78,81,189,74);
     OptimizationModule opt=OptimizationModule.INSTANCE;ok(!opt.isEnabled(),"unexpected Optimization default");opt.mode.setIndex(4);opt.setEnabled(true);
    }catch(Exception e){throw new AssertionError(e);}});
    c.waitFor(mc->!mc.options.entityShadows().get() && mc.options.menuBackgroundBlurriness().get()==0,160);
    c.runOnClient(mc->{options(mc,false,0);OptimizationModule.INSTANCE.setEnabled(false);options(mc,true,7);mc.options.save();aura().keybind().setKey(82);HudLayout.set("group:1",126,43);ModConfig.menuAccentR=104;ChromaVisualsClient.saveAll();verify(82,104,126,43);net.developer.chromavisuals.qa.MigrationSeed.save("edited");});
   }
  }
  c.runOnClient(mc->{ok(ShortcutProbe.CALLS.get()==0&&!SocialClient.enabled(),"outbound traffic");ok(!Files.exists(FabricLoader.getInstance().getGameDir().resolve(".chromavisuals-private/social.json")),"credential created");});
  System.out.println("CV_MIGRATION_PASS "+phase+" real J/world; "+(up?"original Wings/Jewels, profile, HUD; Optimization restored entityShadows true,false,true and menuBackgroundBlurriness 7,0,7; changed settings saved":"fresh JVM recovered edited key 82/HUD 126,43/accent104 and vanilla options")+"; social attempts=0");
 }
}