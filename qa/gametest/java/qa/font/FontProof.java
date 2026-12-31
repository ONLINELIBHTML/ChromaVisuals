package qa.font;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.*;
import java.util.concurrent.atomic.AtomicBoolean;
import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.Translations;
import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.client.gui.MyModMenuScreen;
import net.developer.chromavisuals.client.gui.components.TextField;
import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.developer.chromavisuals.module.visuals.NeonStudioModule;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.*;
import net.minecraft.client.*;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.network.chat.*;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import org.lwjgl.glfw.GLFW;

/** QA overlay only. Gameplay, source, content and live service are not modified. */
public final class FontProof implements FabricClientGameTest {
 static final boolean FIXED="candidate".equals(System.getenv("SCENARIO"));
 static final Style UI=Style.EMPTY.withFont(new FontDescription.Resource(Identifier.fromNamespaceAndPath("chromavisuals","ui")));
 static TextField target;
 static boolean inside;static String seen="";static int caret=-1;static int rendered;static String drawn="",suffix="";static int realCaret;
 static final ThreadLocal<Long> mockNanos=new ThreadLocal<>();
 public static long sampleTime(){Long t=mockNanos.get();return t==null?System.nanoTime():t;}
 public static void begin(Object field){inside=field==target;if(inside){seen="";caret=-1;}}
 public static void end(Object field){if(field==target){inside=false;if(caret>=0){rendered++;drawn=seen;realCaret=caret;}}}
 public static void shape(FormattedCharSequence sequence){if(inside){StringBuilder s=new StringBuilder();sequence.accept((i,st,cp)->{s.appendCodePoint(cp);return true;});seen=s.toString();}}
 public static void rectangle(int x,int y,int ex,int ey,int c){if(inside&&c==UiTheme.TEXT&&ex==x+1&&ey-y==Minecraft.getInstance().font.lineHeight+1)caret=x;}
 static void require(boolean b,String why){if(!b)throw new AssertionError(why);}
 static Field field(Class<?> k,String name)throws Exception{Field f=k.getDeclaredField(name);f.setAccessible(true);return f;}
 static int width(Font f,String s){return f.width(Component.literal(s).withStyle(UI));}
 static void type(Minecraft mc,String s){for(int cp:s.codePoints().toArray())require(mc.screen.charTyped(new CharacterEvent(cp)),"menu rejected cp "+cp);}
 static void phaseProof(){
  try{
   Method phase=NeonStudioModule.class.getDeclaredMethod("phase");phase.setAccessible(true);
   BooleanSetting on=(BooleanSetting)field(NeonStudioModule.class,"motion").get(NeonStudioModule.get());
   boolean original=on.get();double max=0;float last=0;
   try{
    on.set(true);
    for(int i=0;i<=400;i++){
     long t=i*25_000_000L;mockNanos.set(t);float actual=(float)phase.invoke(null);
     double wanted=Math.sin((FIXED?.85:850.0)*(t/1e9));require(Math.abs(actual-wanted)<.00001,"phase "+t+" "+actual+" vs "+wanted);
     if(i>0)max=Math.max(max,Math.abs(actual-last));last=actual;
    }
    on.set(false);for(long t:new long[]{-123,0,1_234_567_890L}){mockNanos.set(t);require((float)phase.invoke(null)==0,"disabled");}
    require(FIXED?max<=.021251:max>1,"movement unexpectedly "+max);
    System.out.println("CHROMA19_NATIVE_DATA ColorFlow 401 deterministic phase samples at 40Hz; maxDelta="+max+" maxShineFractionDelta="+.32*max+" disabled=0");
   }finally{mockNanos.remove();on.set(original);}
  }catch(ReflectiveOperationException e){throw new AssertionError(e);}catch(Exception e){throw new AssertionError(e);}
 }
 ClientGameTestContext c;
 void shot(String tag){AtomicBoolean done=new AtomicBoolean();c.runOnClient(mc->Screenshot.takeScreenshot(mc.getMainRenderTarget(),im->{try(im){Path p=Path.of(System.getenv("CV_PROOF"));Files.createDirectories(p);im.writeToFile(p.resolve(tag+".png"));done.set(true);}catch(Exception e){throw new AssertionError(e);}}));c.waitFor(mc->done.get(),180);}
 void verify(String expectedRaw,String expectedShown){
  int from=c.computeOnClient(mc->rendered);
  c.waitFor(mc->rendered>from&&drawn.equals(expectedShown),300);
  c.runOnClient(mc->{
   require(target.value().equals(expectedRaw),"raw changed to "+target.value());
   int cx=realCaret-(target.x+8),glyph=width(mc.font,expectedShown),raw=width(mc.font,expectedRaw);
   require(cx==raw,"real caret "+cx+" vs raw "+raw);
   if(FIXED||expectedRaw.equals(expectedShown))require(cx==glyph,"glyph end != caret");
   else require(cx!=glyph,"baseline glyphs accidentally same width (missing oracle)");
   System.out.println("CHROMA19_NATIVE_DATA raw="+target.value()+" draw="+drawn+" caretOffset="+cx+" realGlyphWidth="+glyph+" menu="+mc.screen.getClass().getSimpleName());
  });
 }
 public void runTest(ClientGameTestContext ctx){
  c=ctx;c.waitForScreen(TitleScreen.class);
  try(TestSingleplayerContext w=c.worldBuilder().create()){
   w.getClientLevel().waitForChunksRender();c.waitFor(mc->mc.player!=null&&mc.screen==null,300);
   boolean previous=c.computeOnClient(mc->ModConfig.descriptionsRussian);
   c.runOnClient(mc->{ModConfig.descriptionsRussian=true;phaseProof();});c.getInput().pressKey(GLFW.GLFW_KEY_J);
   c.waitFor(mc->mc.screen instanceof MyModMenuScreen,180);
   c.runOnClient(mc->{try{target=(TextField)field(MyModMenuScreen.class,"search").get(mc.screen);}catch(Exception e){throw new AssertionError(e);}target.setFocused(true);type(mc,"Save");});
   verify("Save",FIXED?"Save":"Сохранить");shot("01-russian-save");
   c.runOnClient(mc->{ModConfig.descriptionsRussian=false;});verify("Save","Save");shot("02-english-save");
   c.runOnClient(mc->{ModConfig.descriptionsRussian=true;target.setValue("Thunderstorm");String full=target.value();int fullW=width(mc.font,full),hudW=width(mc.font,Translations.hudText(full)),limit=Math.max(width(mc.font,"storm"),hudW);require(fullW>limit,"fixture cannot distinguish literal and HUD widths: "+fullW+"/"+limit);suffix=full;while(width(mc.font,suffix)>limit)suffix=suffix.substring(1);target.w=16+limit;});
   c.waitFor(mc->drawn.equals(suffix),300);shot("03-russian-clipped");
   c.runOnClient(mc->{require(!UiTheme.menuActive,"click incorrectly inside render pass");target.placeCursorAt(mc.font,target.x+8);type(mc,"X");String actual=target.value();String want=FIXED?"Thunderstorm".substring(0,"Thunderstorm".length()-suffix.length())+"X"+suffix:"XThunderstorm";require(actual.equals(want),"click inserted at wrong boundary "+actual);System.out.println("CHROMA19_NATIVE_DATA real menu click at start of suffix "+suffix+": "+actual);target.setFocused(false);target=null;ModConfig.descriptionsRussian=previous;mc.screen.onClose();});
   c.waitFor(mc->mc.screen==null,160);
  }
  c.waitForScreen(TitleScreen.class);System.out.println("CHROMA19_NATIVE_PASS "+System.getenv("SCENARIO"));
 }
}
