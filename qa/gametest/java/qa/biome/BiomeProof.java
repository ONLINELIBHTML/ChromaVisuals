package qa.biome;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.api.module.ModuleManager;
import net.developer.chromavisuals.module.hud.BiomeTitleModule;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.*;
import net.minecraft.client.*;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.resources.language.I18n;
import org.lwjgl.glfw.GLFW;
public final class BiomeProof implements FabricClientGameTest{
 static final boolean NEW="candidate".equals(System.getenv("SCENARIO"));
 static boolean inTitle;public static boolean inside(){return inTitle;} public static void entering(boolean b){inTitle=b;}
 static int draws;static String text="";static int firstTick=-1,ticksAfterChange; static String watched="";
 public static void titleDraw(String s){draws++;text=s;if(firstTick<0&&s.equals(watched))firstTick=ticksAfterChange;}
 public static void tickDone(){ticksAfterChange++;}
 ClientGameTestContext c;TestSingleplayerContext w;BiomeTitleModule title;
 static void insist(boolean b,String msg){if(!b)throw new AssertionError(msg);}
 void resetView(){c.runOnClient(mc->{title.setEnabled(false);text="";draws=0;watched="";firstTick=-1;ticksAfterChange=0;title.setEnabled(true);title.onTick();});c.waitTicks(3);insist(c.computeOnClient(mc->draws)==0,"title on join/reset");}
 void fill(String id){w.getServer().runCommand("execute at @p run fillbiome ~-12 -64 ~-12 ~12 -36 ~12 "+id);
 c.waitFor(mc->mc.level.getBiome(mc.player.blockPosition()).unwrapKey().orElseThrow().identifier().toString().equals(id),350);}
 void awaitText(String expected){c.waitFor(mc->draws>0&&text.equals(expected),160);}
 void transition(String id,String expected,String tag){c.runOnClient(mc->{text="";draws=0;firstTick=-1;ticksAfterChange=0;watched=expected;});fill(id);awaitText(expected);System.out.println("BIOME_TRANSITION "+tag+" "+id+" text="+expected+" firstObservedTick="+firstTick);}
 void language(String code){CompletableFuture<?> f=c.computeOnClient(mc->{try{var mgr=mc.getLanguageManager();var matches=Arrays.stream(mgr.getClass().getMethods()).filter(m->m.getName().startsWith("set")&&m.getReturnType()==void.class&&Arrays.equals(m.getParameterTypes(),new Class<?>[]{String.class})).toList();insist(matches.size()==1,"language setters "+matches);matches.getFirst().invoke(mgr,code);}catch(ReflectiveOperationException e){throw new AssertionError(e);}mc.options.languageCode=code;return mc.reloadResourcePacks();});c.waitFor(mc->f.isDone(),600);insist(!f.isCompletedExceptionally(),"language reload");}
 void shot(String name){c.waitTicks(7);AtomicBoolean done=new AtomicBoolean();c.runOnClient(mc->Screenshot.takeScreenshot(mc.getMainRenderTarget(),im->{try(im){Files.createDirectories(Path.of(System.getenv("CV_PROOF")));im.writeToFile(Path.of(System.getenv("CV_PROOF"),name+".png"));done.set(true);}catch(Exception e){throw new AssertionError(e);}}));c.waitFor(mc->done.get(),100);}
 void resetTo(String id){c.runOnClient(mc->{title.setEnabled(false);text="";draws=0;});fill(id);resetView();}
 public void runTest(ClientGameTestContext ctx){c=ctx;c.waitForScreen(TitleScreen.class);
 try(TestSingleplayerContext local=c.worldBuilder().create()){w=local;w.getClientLevel().waitForChunksRender();c.waitFor(mc->mc.screen==null&&mc.player!=null,300);
 c.runOnClient(mc->{for(var m:ModuleManager.all())if(m.isEnabled())m.setEnabled(false);title=(BiomeTitleModule)ModuleManager.all().stream().filter(m->m instanceof BiomeTitleModule).findFirst().orElseThrow();ModConfig.hudEnabled=true;ModConfig.descriptionsRussian=false;mc.options.hideGui=false;});
 resetTo("minecraft:plains");transition("minecraft:cherry_grove","Cherry Grove","en-stock");shot("01-en-stock");
 language("ru_ru");String ru=c.computeOnClient(mc->I18n.get("biome.minecraft.cherry_grove"));insist(!ru.equals("Cherry Grove")&&!ru.equals("biome.minecraft.cherry_grove"),"missing genuine RU game language: "+ru);
 resetTo("minecraft:plains");transition("minecraft:cherry_grove",NEW?ru:"Cherry Grove","ru-stock");shot("02-ru-stock");
 transition("qa_west:hidden_grove",NEW?"Западная роща":"Hidden Grove","ru-custom");shot("03-ru-custom");
 resetView();fill("qa_east:hidden_grove");c.waitTicks(25);
 if(NEW){awaitText("Восточная роща");}else{insist(c.computeOnClient(mc->draws)==0,"baseline should incorrectly merge namespaces");}
 System.out.println("BIOME_NAMESPACE same path west -> east, draws="+draws+" text="+text);shot("04-namespace");
 resetView();transition("qa_west:caverns/silver_pine",NEW?"Caverns Silver Pine":"Caverns/silver Pine","translated-key-absent");
 c.getInput().pressKey(GLFW.GLFW_KEY_F1);c.waitFor(mc->mc.options.hideGui,60);int hiddenBase=c.computeOnClient(mc->draws);c.waitTicks(3);insist(c.computeOnClient(mc->draws)==hiddenBase,"title visible under F1");c.getInput().pressKey(GLFW.GLFW_KEY_F1);c.waitFor(mc->!mc.options.hideGui,60);
 language("en_us");resetTo("minecraft:plains");transition("qa_east:hidden_grove",NEW?"East Grove QA":"Hidden Grove","en-custom");shot("05-en-custom");
 c.runOnClient(mc->{ModConfig.descriptionsRussian=true;insist(!net.developer.chromavisuals.Translations.hudText("Clear").equals("Clear"),"test collision key not in RU HUD glossary");});
 transition("qa_west:clear",NEW?"Clear":net.developer.chromavisuals.Translations.hudText("Clear"),"localized-literal-vs-Chroma-RU");shot("06-glossary");
 c.runOnClient(mc->{title.setEnabled(false);text="";draws=0;});c.waitTicks(3);insist(draws==0,"visible while disabled");
 }c.waitForScreen(TitleScreen.class);System.out.println("BIOME_NATIVE_PASS "+System.getenv("SCENARIO"));}}
