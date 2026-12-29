package qa.map;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.api.module.*;
import net.developer.chromavisuals.module.world.MinimapModule;
import net.developer.chromavisuals.client.gui.MyModMenuScreen;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.*;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.*;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.renderer.texture.DynamicTexture;
import org.lwjgl.glfw.GLFW;

/** Real singleplayer and production HUD; known test texture isolates sampling from terrain generation. */
public final class Viewport implements FabricClientGameTest {
  ClientGameTestContext ctx;
  MinimapModule m;
  Case c;
  record Case(String name, int sz, float zoom, int dx, int dz,int gs){}
  static final java.util.List<Case> all=List.of(
    new Case("central",84,1,0,0,1), new Case("east",84,1,14,0,1),
    new Case("west",84,1,-14,0,1),new Case("north",84,1,0,-14,1),new Case("south",84,1,0,14,1),
    new Case("diagonal",84,1,14,-14,1),new Case("small",48,.5f,-6,6,2),
    new Case("large",160,2.25f,-30,29,2),new Case("widezoom",84,4,52,-50,1));
  static void ok(boolean a,String why){if(!a)throw new AssertionError(why);}
  java.lang.reflect.Field field(String name){try{var f=MinimapModule.class.getDeclaredField(name);f.setAccessible(true);return f;}catch(Exception e){throw new AssertionError(e);}}
  Object get(String name){try{return field(name).get(m);}catch(Exception e){throw new AssertionError(e);}}
  void set(String name,Object value){try{field(name).set(m,value);}catch(Exception e){throw new AssertionError(e);}}
  void textureWitness(Minecraft mc){
    if(c==null||mc.player==null||m==null||!m.isEnabled())return;
    DynamicTexture tex=(DynamicTexture)get("texture"); if(tex==null||tex.getPixels()==null)return;
    set("centerX",mc.player.getBlockX()-c.dx);set("centerZ",mc.player.getBlockZ()-c.dz);
    // Preserve production zoom/scan path, verify it was updated from the real Zoom setting.
    if(Math.abs((float)get("shownZoom")-c.zoom)>1e-6)return;
    var im=tex.getPixels();for(int y=0;y<128;y++)for(int x=0;x<128;x++)im.setPixel(x,y,0xff000000|((32+x)<<16)|(205<<8)|(40+y));
    tex.upload();
  }
  static void shot(ClientGameTestContext ctx,String name){AtomicBoolean done=new AtomicBoolean();ctx.runOnClient(mc->Screenshot.takeScreenshot(mc.getMainRenderTarget(),im->{try(im){im.writeToFile(Path.of(System.getenv("CV_PROOF"),name+".png"));done.set(true);}catch(Exception e){throw new AssertionError(e);}}));ctx.waitFor(mc->done.get(),100);}
  void one(Case sample){
    ctx.runOnClient(mc->{c=null;mc.options.guiScale().set(sample.gs);});
    ctx.getInput().resizeWindow(sample.gs==1?854:640,480);ctx.waitTicks(3);
    ctx.runOnClient(mc->{m.setHudPosition(75,57);((NumberSetting)get("size")).set(sample.sz);((NumberSetting)get("zoom")).set(sample.zoom);c=sample;});
    ctx.waitTicks(6);
    ctx.runOnClient(mc->{var p=mc.player;int x=(int)get("centerX"),z=(int)get("centerZ");float zoom=(float)get("shownZoom");var w=mc.getWindow();
      ok(x==p.getBlockX()-sample.dx&&z==p.getBlockZ()-sample.dz,"input initial centre");ok(zoom==sample.zoom,"zoom setting");
      System.out.printf(Locale.ROOT,"VIEWPORT_FRAME %s %d %d %d %.8f %.8f %d %d %d %d%n",sample.name,m.hudX()+3,m.hudY()+3,sample.sz,(p.getX()-x-.5)/zoom,(p.getZ()-z-.5)/zoom,w.getWidth(),w.getHeight(),w.getGuiScaledWidth(),w.getGuiScaledHeight());});
    shot(ctx,sample.name);
  }
  public void runTest(ClientGameTestContext p){ctx=p;ctx.waitForScreen(TitleScreen.class);
    try(TestSingleplayerContext world=ctx.worldBuilder().create()){
      world.getClientLevel().waitForChunksRender();ctx.waitFor(mc->mc.screen==null&&mc.player!=null,300);
      ctx.runOnClient(mc->{for(var mod:ModuleManager.all())if(mod.isEnabled())mod.setEnabled(false);
        m=(MinimapModule)ModuleManager.all().stream().filter(mm->mm.name().equals("Minimap")).findFirst().orElseThrow();
        ModConfig.hudEnabled=true;ModConfig.battery=false;mc.options.hideGui=false;((BooleanSetting)get("north")).set(false);
        ((BooleanSetting)get("waypoints")).set(false);((BooleanSetting)get("coords")).set(false);m.setEnabled(true);
        ClientTickEvents.END_CLIENT_TICK.register(this::textureWitness);});
      ctx.waitFor(mc->get("texture")!=null,150);
      ctx.getInput().pressKey(GLFW.GLFW_KEY_J);ctx.waitForScreen(MyModMenuScreen.class);ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);ctx.waitFor(mc->mc.screen==null,100);
      // Actual displacement with scanner intact before controlled sampling cases.
      ctx.runOnClient(mc->{var pl=mc.player;int cx=(int)get("centerX"),cz=(int)get("centerZ");double x=pl.getX(),y=pl.getY(),z=pl.getZ();pl.setPos(x+4,y,z-4);m.onTick();ok((int)get("centerX")==cx&&(int)get("centerZ")==cz,"premature recenter");ok(Math.abs((pl.getX()-x)-4)<.001&&Math.abs((pl.getZ()-z)+4)<.001,"actual displacement");pl.setPos(x,y,z);System.out.println("VIEWPORT_REAL_MOVE four blocks each axis; same cached map");});
      for(var sample:all)one(sample);
      ctx.runOnClient(mc->{c=null;m.setEnabled(false);ok(get("texture")==null,"map texture not retired");});
    }
    System.out.println("VIEWPORT_NATIVE_PASS exact="+net.developer.chromavisuals.BuildInfo.VERSION);
  }
}