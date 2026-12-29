package qa.map;
import java.nio.file.*;
import java.util.Locale;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.api.module.*;
import net.developer.chromavisuals.module.world.MinimapModule;
import net.developer.chromavisuals.client.gui.*;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.*;
import net.minecraft.client.*;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import org.lwjgl.glfw.GLFW;

public final class HiddenMap implements FabricClientGameTest {
 public static long ticks,rows,samples,uploadCalls,submissions,draws;
 static int stale,expected; static boolean markerWatch;
 static BlockPos marker; static MinimapModule map;
 static final boolean patched="candidate".equals(System.getenv("SCENARIO"));
 ClientGameTestContext ctx;
 static void ok(boolean b,String why){if(!b)throw new AssertionError(why);}
 static Object value(String name){try{var f=MinimapModule.class.getDeclaredField(name);f.setAccessible(true);return f.get(map);}catch(Exception e){throw new AssertionError(e);}}
 static boolean hasMap(){return map!=null&&value("texture")!=null;}
 public static boolean owns(Object tex){return map!=null&&tex==value("texture");}
 static int markerColor(){
  if(!hasMap())return -1;
  int cx=(int)value("centerX"),cz=(int)value("centerZ");
  if(cx==Integer.MIN_VALUE)return -1;
  int u=64+marker.getX()-cx,v=64+marker.getZ()-cz;
  if(u<0||v<0||u>=128||v>=128)return -1;
  var im=((DynamicTexture)value("texture")).getPixels();return im==null?-1:im.getPixel(u,v);
 }
 public static void drawn(){draws++;if(markerWatch&&markerColor()!=expected)stale++;}
 record C(long t,long r,long s,long h,long u,long d){
  C diff(C b){return new C(t-b.t,r-b.r,s-b.s,h-b.h,u-b.u,d-b.d);}
 }
 static C snapshot(){return new C(ticks,rows,samples,uploadCalls,submissions,draws);}
 void window(String name,int count,boolean hidden){
  C b=ctx.computeOnClient(mc->snapshot());ctx.waitTicks(count);
  C a=ctx.computeOnClient(mc->snapshot().diff(b));System.out.println("HIDDEN_COUNTS "+name+" "+a);
  ok(a.t>=count-1&&a.t<=count+2,"ordinary client ticks "+name+" "+a);
  if(patched&&hidden){ok(a.r==0&&a.s==0&&a.h==0&&a.u==0,"hidden work "+name+" "+a);}
  else{ok(a.s==a.r*128&&a.r==16*a.t&&a.h==a.t,"steady mapping "+name+" "+a);}
  if(hidden)ok(a.d==0,"map drawn while hidden "+name);else ok(a.d>0,"no visible map draw "+name);
 }
 static void range(String name,C a,int expectedRows){System.out.println("HIDDEN_COUNTS "+name+" "+a);ok(a.r==expectedRows&&a.s==expectedRows*128L,"scan size "+name+" "+a);}
 void setProfile(boolean on){ctx.runOnClient(mc->{HudProfileFixture.show(on);ok(ModConfig.hudEnabled==on&&map.isEnabled(),"settings after applying profile");});}
 static void inspectFresh(Minecraft mc){ok(value("world")==mc.level&&(int)value("centerX")==mc.player.getBlockX()&&(int)value("centerZ")==mc.player.getBlockZ(),"first visible scan not current world/center");}
 public void runTest(ClientGameTestContext c){ctx=c;ctx.waitForScreen(TitleScreen.class);
  try(TestSingleplayerContext w=ctx.worldBuilder().create()){
   w.getClientLevel().waitForChunksRender();ctx.waitFor(mc->mc.player!=null&&mc.screen==null,400);
   ctx.runOnClient(mc->{for(var m:ModuleManager.all())if(m.isEnabled())m.setEnabled(false);
    ModConfig.hudEnabled=true;ModConfig.battery=false;mc.options.hideGui=false;
    map=(MinimapModule)ModuleManager.all().stream().filter(m->m.name().equals("Minimap")).findFirst().orElseThrow();
    map.setEnabled(true);});
   ctx.waitFor(mc->hasMap()&&draws>0,300);ctx.waitTicks(12);window("visible-steady",8,false);
   ctx.getInput().pressKey(GLFW.GLFW_KEY_J);ctx.waitForScreen(MyModMenuScreen.class);ctx.waitTicks(3);window("J-menu",5,false);
   ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);ctx.waitFor(mc->mc.screen==null,120);
   ctx.getInput().pressKey(GLFW.GLFW_KEY_T);ctx.waitForScreen(ChatScreen.class);ctx.waitTicks(2);window("chat-HUD-editor",5,false);
   ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);ctx.waitFor(mc->mc.screen==null,120);
   ctx.getInput().pressKey(GLFW.GLFW_KEY_F1);ctx.waitFor(mc->mc.options.hideGui,120);ctx.waitTicks(2);window("F1-stationary",8,true);
   // Significantly move inside a real overworld and invoke exactly one production module tick.
   ctx.runOnClient(mc->{var p=mc.player;double x=p.getX(),y=p.getY(),z=p.getZ();p.setPos(x+30,y,z-30);
    C b=snapshot();ModuleManager.tickAll();range("F1-recenter",snapshot().diff(b),patched?0:128);
    p.setPos(x,y,z);ModuleManager.tickAll();marker=new BlockPos(p.getBlockX()+9,300,p.getBlockZ()+24);
    expected=0xff000000|Blocks.LIME_CONCRETE.defaultBlockState().getMapColor(mc.level,marker).col;});
   int mx=marker.getX(),mz=marker.getZ();
   w.getServer().runCommand("fill "+(mx-1)+" 300 "+(mz-1)+" "+(mx+1)+" 300 "+(mz+1)+" minecraft:lime_concrete");
   ctx.waitFor(mc->mc.level.getBlockState(marker).is(Blocks.LIME_CONCRETE),260);ctx.waitTicks(10);
   ctx.runOnClient(mc->{System.out.println("HIDDEN_MARKER hidden cached="+markerColor()+" expected="+expected);if(!patched)ok(markerColor()==expected,"baseline should reconverge while hidden");else ok(markerColor()!=expected,"candidate unexpectedly refreshed cached marker");});
   long before=ctx.computeOnClient(mc->draws);
   ctx.runOnClient(mc->{markerWatch=true;stale=0;});ctx.getInput().pressKey(GLFW.GLFW_KEY_F1);ctx.waitFor(mc->!mc.options.hideGui&&draws>before,150);
   ctx.runOnClient(mc->{ok(stale==0&&markerColor()==expected,"first visible image stale "+stale);markerWatch=false;System.out.println("HIDDEN_FRAME first-visible real marker="+markerColor()+" staleDraws="+stale);});
   setProfile(false);ctx.waitTicks(2);window("profile-off",8,true);
   ctx.getInput().pressKey(GLFW.GLFW_KEY_T);ctx.waitForScreen(ChatScreen.class);window("hidden-chat-editor",6,true);ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);ctx.waitFor(mc->mc.screen==null,100);
   // Resource-pack refresh invokes the production reload listener, still invisible.
   C reloadBefore=ctx.computeOnClient(mc->snapshot());CompletableFuture<?> reload=ctx.computeOnClient(mc->mc.reloadResourcePacks());ctx.waitFor(mc->reload.isDone(),1000);
   ok(!reload.isCompletedExceptionally(),"reload failed");ctx.waitTicks(4);
   C re=ctx.computeOnClient(mc->snapshot().diff(reloadBefore));System.out.println("HIDDEN_LIFECYCLE resource-reload "+re);
   if(patched)ok(re.s==0&&re.h==0&&re.u==0,"work during hidden resource reload: "+re);
   ctx.runOnClient(mc->{C b=snapshot();HudProfileFixture.show(true);ModuleManager.tickAll();C a=snapshot().diff(b);range("after-reload-first-visible",a,patched?128:16);if(patched)ok(a.u==1,"expected one dirty reload upload "+a);ok(markerColor()==expected,"marker after reload");});
   ctx.waitTicks(3);window("visible-after-reload",5,false);setProfile(false);ctx.waitTicks(2);
   w.getServer().runCommand("execute in minecraft:the_nether run tp @a 0 90 0");
   ctx.waitFor(mc->mc.player!=null&&mc.level!=null&&mc.level.dimension().identifier().toString().equals("minecraft:the_nether"),500);ctx.waitTicks(8);
   window("hidden-nether",5,true);
   ctx.runOnClient(mc->{C b=snapshot();HudProfileFixture.show(true);ModuleManager.tickAll();C a=snapshot().diff(b);range("new-dimension-show",a,patched?128:16);inspectFresh(mc);ok(hasMap(),"no new dimension map");});
   ctx.waitTicks(4);window("nether-visible",4,false);
   setProfile(false);ctx.waitTicks(2);ctx.runOnClient(mc->{map.setEnabled(false);ok(value("texture")==null&&value("world")==null,"hidden disable failed to release cache");
    map.setEnabled(true);C b=snapshot();ModuleManager.tickAll();range("enabled-under-hidden-HUD",snapshot().diff(b),patched?0:128);if(patched)ok(!hasMap(),"hidden re-enable allocated texture");});
   ctx.waitTicks(3);setProfile(true);ctx.waitFor(mc->hasMap(),120);ctx.waitTicks(3);ctx.runOnClient(mc->{map.setEnabled(false);ok(value("texture")==null&&value("world")==null,"disable cleanup");});
  }ctx.waitForScreen(TitleScreen.class);System.out.println("HIDDEN_NATIVE_PASS "+net.developer.chromavisuals.BuildInfo.VERSION+" software-only");
 }
}