package qa.font;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import net.developer.chromavisuals.client.ModFont;
import net.minecraft.client.*;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.*;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.*;
import org.lwjgl.glfw.GLFW;
public final class FontProof implements FabricClientGameTest{
 static final boolean NEW="candidate".equals(System.getenv("SCENARIO"));
 static final String WORD="WWWW", BI="!? 42", PACK="font-reload-qa";
 static final Style R=style(false),B=style(true);
 static Style style(boolean bold){return Style.EMPTY.withFont(new FontDescription.Resource(Identifier.fromNamespaceAndPath("chromavisuals",bold?"ui_bold":"ui")));}
 static void insist(boolean b,String msg){if(!b)throw new AssertionError(msg);}
 static Component comp(String text,boolean bold){return Component.literal(text).withStyle(bold?B:R);}
 static String plain(FormattedCharSequence s){StringBuilder out=new StringBuilder();s.accept((i,st,cp)->{out.appendCodePoint(cp);return true;});return out.toString();}
 static int first=0,second=0,frames=0;static FormattedCharSequence regular,bold;static boolean probing;
 public static void saw(String text,boolean b,FormattedCharSequence seq){if(probing&&BI.equals(text)){if(b)bold=seq;else regular=seq;}}
 static final class ProofScreen extends Screen{
 ProofScreen(){super(Component.literal("Chroma font QA"));}
 @Override public void extractRenderState(GuiGraphicsExtractor g,int x,int y,float delta){
  g.fill(0,0,width,height,0xff151520);probing=true;
  try{
   first=ModFont.width(font,WORD);second=ModFont.widthBold(font,WORD);
   g.fill(10,15,11,65,0xffaaaaaa);g.fill(10+first,15,11+first,35,0xff00ff00);g.fill(10+second,40,11+second,60,0xffff0000);
   ModFont.draw(g,font,WORD+"X",10,20,-1,false);
   ModFont.drawBoldLiteral(g,font,WORD+"X",10,45,-1,false);
   ModFont.draw(g,font,BI,10,70,-1,false);ModFont.drawBoldLiteral(g,font,BI,10,85,-1,false);frames++;
  }finally{probing=false;}
 }
 }
 ClientGameTestContext c;
 void shot(String tag){AtomicBoolean done=new AtomicBoolean();c.runOnClient(mc->Screenshot.takeScreenshot(mc.getMainRenderTarget(),im->{try(im){Path p=Path.of(System.getenv("CV_PROOF"));Files.createDirectories(p);im.writeToFile(p.resolve(tag+".png"));done.set(true);}catch(Exception e){throw new AssertionError(e);}}));c.waitFor(mc->done.get(),120);}
 void post(){int f=c.computeOnClient(mc->frames);c.waitFor(mc->frames>f+2,300);}
 void reload(boolean on,String language){CompletableFuture<?> future=c.computeOnClient(mc->{try{
  var repo=mc.getResourcePackRepository();repo.reload();var selected=new ArrayList<>(repo.getSelectedIds());String id="file/"+PACK;insist(repo.isAvailable(id),"generated pack not found: "+repo.getAvailableIds());selected.remove(id);if(on)selected.add(id);repo.setSelected(selected);mc.options.updateResourcePacks(repo);
  var lm=mc.getLanguageManager();var methods=Arrays.stream(lm.getClass().getMethods()).filter(m->m.getName().startsWith("set")&&m.getReturnType()==void.class&&Arrays.equals(m.getParameterTypes(),new Class<?>[]{String.class})).toList();insist(methods.size()==1,"language setter "+methods);methods.getFirst().invoke(lm,language);mc.options.languageCode=language;return mc.reloadResourcePacks();
 }catch(Exception e){throw new AssertionError(e);}});c.waitFor(mc->future.isDone(),750);insist(!future.isCompletedExceptionally(),"reload failed");post();}
 void fixture(Minecraft mc){try{Path dir=mc.getResourcePackDirectory().resolve(PACK);Path files=dir.resolve("assets/chromavisuals/font");Files.createDirectories(files);Files.writeString(dir.resolve("pack.mcmeta"),"{\"pack\":{\"description\":\"QA controlled metrics\",\"min_format\":84,\"max_format\":999}}");for(boolean b:new boolean[]{false,true})Files.writeString(files.resolve(b?"ui_bold.json":"ui.json"),"{\"providers\":[{\"type\":\"space\",\"advances\":{\"W\":"+(b?29:23)+"}}]}");}catch(Exception e){throw new AssertionError(e);}}
 record Sample(int reg,int rgOracle,int bold,int bOracle,String head,String headOracle,String tail,String tailOracle,String rtl,String ro,String rb,String bo,boolean right){}
 Sample sample(String tag){Sample s=c.computeOnClient(mc->{Font f=mc.font;int wr=f.width(comp(WORD,false)),wb=f.width(comp(WORD,true));String h=ModFont.head(f,WORD,49),t=ModFont.tail(f,WORD,49),oh="",ot="";for(int k=1;k<=WORD.length();k++){String a=WORD.substring(0,k),b=WORD.substring(WORD.length()-k);if(f.width(comp(a,false))<=49)oh=a;if(f.width(comp(b,false))<=49)ot=b;}insist(regular!=null&&bold!=null,"draw methods were not exercised");return new Sample(first,wr,second,wb,h,oh,t,ot,plain(regular),plain(comp(BI,false).getVisualOrderText()),plain(bold),plain(comp(BI,true).getVisualOrderText()),Language.getInstance().isDefaultRightToLeft());});System.out.println("FONT_SAMPLE "+tag+" "+s);return s;}
 void steady(){var a=c.computeOnClient(mc->List.of(regular,bold));post();insist(c.computeOnClient(mc->a.get(0)==regular&&a.get(1)==bold),"sequence not reused across unchanged frames");}
 static boolean exact(Sample a){return a.reg==a.rgOracle&&a.bold==a.bOracle&&a.head.equals(a.headOracle)&&a.tail.equals(a.tailOracle)&&a.rtl.equals(a.ro)&&a.rb.equals(a.bo);}
 public void runTest(ClientGameTestContext ctx){c=ctx;c.waitForScreen(TitleScreen.class);
 try(TestSingleplayerContext world=c.worldBuilder().create()){
  world.getClientLevel().waitForChunksRender();c.waitFor(mc->mc.screen==null&&mc.player!=null,300);c.getInput().pressKey(GLFW.GLFW_KEY_J);c.waitFor(mc->mc.screen!=null&&mc.screen.getClass().getName().contains("MyModMenu"),150);c.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);c.waitFor(mc->mc.screen==null,120);
  c.runOnClient(mc->{fixture(mc);mc.setScreen(new ProofScreen());});post();Sample base=sample("stock-en");insist(exact(base)&&!base.right&&base.rgOracle<49&&base.bOracle<100,"baseline control "+base);steady();shot("01-stock");
  reload(true,"en_us");Sample pack=sample("pack-en");insist(pack.rgOracle==92&&pack.bOracle==116&&pack.headOracle.equals("WW"),"pack did not win "+pack);if(NEW)insist(exact(pack),"stale widths or crop under pack "+pack);else insist(pack.reg==base.reg&&pack.bold==base.bold&&!pack.head.equals(pack.headOracle)&&!pack.tail.equals(pack.tailOracle),"expected earlier measured stale metric and clipping "+pack);steady();shot("02-pack");
  reload(true,"he_il");Sample rtl=sample("pack-rtl");insist(rtl.right&&!rtl.ro.equals(base.ro),"oracle did not reorder "+rtl);if(NEW)insist(exact(rtl),"stale rtl or pack widths "+rtl);else insist(rtl.rtl.equals(base.rtl)&&!rtl.rtl.equals(rtl.ro)&&rtl.rb.equals(base.rb),"baseline sequence did not exhibit stale bidi "+rtl);steady();shot("03-rtl");
  reload(false,"en_us");Sample back=sample("restore-stock");insist(exact(back)&&back.reg==base.reg&&back.bold==base.bold,"restore differs "+back);steady();shot("04-restore");c.runOnClient(mc->mc.setScreen(null));
 }c.waitForScreen(TitleScreen.class);System.out.println("FONT_NATIVE_PASS "+System.getenv("SCENARIO"));}}
