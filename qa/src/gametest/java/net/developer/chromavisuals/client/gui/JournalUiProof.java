package net.developer.chromavisuals.client.gui;

import java.nio.file.*;
import java.util.*;
import java.util.function.Predicate;
import java.util.concurrent.atomic.AtomicBoolean;
import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.client.gui.components.*;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.*;
import org.lwjgl.glfw.GLFW;

/** Against the production commit, via vanilla title buttons and a real J key in a local world. */
public final class JournalUiProof implements FabricClientGameTest {
    ClientGameTestContext ctx;
    record Bounds(String label,int x,int y,int w,int h,boolean active){
        boolean overlaps(Bounds other){return x<other.x+other.w&&other.x<x+w&&y<other.y+other.h&&other.y<y+h;}
    }
    static void ok(boolean yes,String why){if(!yes)throw new AssertionError(why);}
    static Object read(Object object,String name){for(Class<?> c=object.getClass();c!=null;c=c.getSuperclass()){try{var f=c.getDeclaredField(name);f.setAccessible(true);return f.get(object);}catch(NoSuchFieldException ignored){}catch(Exception e){throw new AssertionError(e);}}throw new AssertionError(name);}
    static List<Bounds> nativeBtns(Minecraft mc){return mc.screen.children().stream().filter(e->e instanceof AbstractWidget).map(e->(AbstractWidget)e).filter(e->e.visible).map(e->new Bounds(e.getMessage().getString(),e.getX(),e.getY(),e.getWidth(),e.getHeight(),e.active)).toList();}
    List<Bounds> buttons(){return ctx.computeOnClient(JournalUiProof::nativeBtns);}
    Bounds find(Predicate<Bounds> predicate){var bs=buttons();return bs.stream().filter(predicate).findFirst().orElseThrow(()->new AssertionError("Button not found among "+bs));}
    boolean journal(String s){s=s.toLowerCase(Locale.ROOT);return s.contains("changelog")||s.contains("измен")||s.contains("journal")||s.contains("журнал")||s.contains("архив")||s.contains("archive")||s.contains("открыть")||s.contains("open")||s.startsWith("read")||s.startsWith("читать");}
    boolean next(String s){return Set.of(">","›","→","next","далее","вперёд","след.","▶").contains(s.toLowerCase(Locale.ROOT));}
    boolean prev(String s){return Set.of("<","‹","←","previous","назад","пред.","◀").contains(s.toLowerCase(Locale.ROOT));}
    void click(Bounds b,double scale){ok(b.active,"unavailable: "+b);var pixel=ctx.computeOnClient(mc->{var win=mc.getWindow();return new double[]{(b.x+b.w*.5)*scale*win.getWidth()/win.getGuiScaledWidth(),(b.y+b.h*.5)*scale*win.getHeight()/win.getGuiScaledHeight()};});ctx.getInput().setCursorPos(pixel[0],pixel[1]);ctx.getInput().pressMouse(0);ctx.waitTicks(5);}
    void shot(String name){ctx.getInput().setCursorPos(0,0);ctx.waitTicks(8);AtomicBoolean done=new AtomicBoolean();ctx.runOnClient(mc->Screenshot.takeScreenshot(mc.getMainRenderTarget(),im->{try(im){Path dir=Path.of(System.getenv("CV_PROOF"));Files.createDirectories(dir);im.writeToFile(dir.resolve(name+".png"));done.set(true);}catch(Exception e){throw new AssertionError(e);}}));ctx.waitFor(mc->done.get(),100);}
    void reader(){ctx.waitFor(mc->mc.screen!=null&&mc.screen.getClass().getSimpleName().equals("ChangelogScreen"),80);}
    void within(String route){var wh=ctx.computeOnClient(mc->new int[]{mc.screen.width,mc.screen.height});var bs=buttons();for(var b:bs){ok(b.w>0&&b.h>0&&b.x>=0&&b.y>=0&&b.x+b.w<=wh[0]&&b.y+b.h<=wh[1],route+" widget off screen "+b+" gui="+Arrays.toString(wh));}System.out.println("CV_JOURNAL_WIDGETS "+route+" "+Arrays.toString(wh)+" "+bs);}
    void title(String tag){
        ctx.waitForScreen(TitleScreen.class);ctx.waitTicks(30);within(tag);shot(tag+"-title");
        var bs=buttons();var open=find(b->journal(b.label));int width=ctx.computeOnClient(mc->mc.screen.width), height=ctx.computeOnClient(mc->mc.screen.height);
        ok(open.x<width*.5&&open.y<height*.72,"not upper left: "+open);
        // On stock TitleScreen no added button may conceal or steal clicks from the user's normal choices.
        for(var b:bs)if(!journal(b.label)&&!next(b.label)&&!prev(b.label))ok(!b.overlaps(open),"journal covers vanilla "+b);
        var original=ctx.computeOnClient(mc->mc.screen);
        var forward=bs.stream().filter(b->b.active&&next(b.label)).findFirst();
        if(tag.contains("mid")) ok(forward.isPresent(),"No inline second page at 960x400");
        if(forward.isPresent()){String before=open.label;click(forward.get(),1);var after=find(b->journal(b.label));ok(!before.equals(after.label),"title Next did not change page label "+before);shot(tag+"-title-next");click(find(b->b.active&&b.label.equals("<")),1);open=find(b->journal(b.label));ok(open.label.equals(before),"title previous did not restore first page");System.out.println("CV_JOURNAL_INLINE_ROUNDTRIP "+tag+" "+before+" -> "+after.label+" -> "+open.label);}
        click(open,1);reader();within(tag+"-reader");checkReader(tag);shot(tag+"-reader");
        var n=buttons().stream().filter(b->b.active&&next(b.label)).findFirst();
        if(n.isPresent()){click(n.get(),1);reader();ok(page()==1,"reader Next did not change page");shot(tag+"-reader-next");var p=find(b->b.active&&b.label.equals("<"));click(p,1);reader();ok(page()==0,"reader previous did not return to first page");}
        var archive=find(b->Set.of("archive","архив").contains(b.label.toLowerCase(Locale.ROOT)));click(archive,1);reader();int pages=ctx.computeOnClient(mc->((List<?>)read(mc.screen,"pages")).size());for(int i=1;i<pages;i++){var nb=find(b->b.active&&next(b.label));click(nb,1);ok(page()==i,"archive stalled before last page");}ok(buttons().stream().filter(b->next(b.label)).noneMatch(Bounds::active),"last page allows overflow");shot(tag+"-archive-last");
        if(tag.contains("mid")){click(find(b->b.label.equals("Back")),1);}else{ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);}ctx.waitFor(mc->mc.screen==original,80);
    }
    int page(){return ctx.computeOnClient(mc->(Integer)read(mc.screen,"page"));}
    void checkReader(String tag){ctx.runOnClient(mc->{var s=mc.screen;int x=(int)read(s,"x"),y=(int)read(s,"y"),w=(int)read(s,"w"),h=(int)read(s,"h");ok(x>=0&&y>=0&&x+w<=s.width&&y+h<=s.height,"reader outside screen");ok(h<=Math.ceil(s.height*.7),"height exceeds 70%: "+h+"/"+s.height);System.out.println("CV_JOURNAL_READER_BOUNDS "+tag+" x="+x+" y="+y+" width="+w+" height="+h+" screen="+s.width+"x"+s.height);});}
    void fromWorld(String tag){
        ctx.getInput().pressKey(GLFW.GLFW_KEY_J);ctx.waitForScreen(MyModMenuScreen.class);ctx.waitTicks(14);
        var menu=ctx.computeOnClient(mc->(MyModMenuScreen)mc.screen);
        var b=ctx.computeOnClient(mc->{return menu.fixed.stream().filter(e->e instanceof Widgets.Button).map(e->new Bounds((String)read(e,"label"),e.x,e.y,e.w,e.h,e.enabled&&e.visible)).filter(row->journal(row.label)).findFirst().orElseThrow(()->new AssertionError("No journal in J menu"));});
        ok(b.x>=menu.winX&&b.y>=menu.winY&&b.x+b.w<=menu.winX+menu.winW&&b.y+b.h<=menu.winY+menu.winH,"menu button outside parent "+b);
        for(var other:ctx.computeOnClient(mc->menu.fixed.stream().filter(e->e.visible&&e.enabled).map(e->new Bounds("",e.x,e.y,e.w,e.h,true)).toList()))if(!(b.x==other.x&&b.y==other.y&&b.w==other.w&&b.h==other.h))ok(!b.overlaps(other),"menu journal covers "+other);
        shot(tag+"-J");click(b,menu.ui);reader();within(tag+"-world-reader");checkReader(tag);shot(tag+"-world-reader");
        ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);ctx.waitFor(mc->mc.screen==menu,80);
        ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);ctx.waitFor(mc->mc.screen==null&&mc.player!=null,100);
    }
    @Override public void runTest(ClientGameTestContext c){ctx=c;ctx.waitForScreen(TitleScreen.class);
        ctx.runOnClient(mc->{ModConfig.descriptionsRussian=false;ModConfig.menuSize=0;ModConfig.menuUiScale=1;ModConfig.menuTheme=0;ModConfig.dock=0;mc.options.guiScale().set(1);});
        ctx.getInput().resizeWindow(1280,720);title("01-en-large");
        ctx.getInput().resizeWindow(960,400);title("05-en-mid");
        ctx.runOnClient(mc->{mc.options.guiScale().set(2);ModConfig.descriptionsRussian=true;});ctx.getInput().resizeWindow(640,480);title("02-ru-small");
        try(TestSingleplayerContext world=ctx.worldBuilder().create()){world.getClientLevel().waitForChunksRender();ctx.waitFor(mc->mc.screen==null&&mc.player!=null,200);fromWorld("03-ru-small");
          ctx.runOnClient(mc->{mc.options.guiScale().set(1);ModConfig.descriptionsRussian=false;});ctx.getInput().resizeWindow(1280,720);ctx.waitTicks(10);fromWorld("04-en-large");}
        System.out.println("CV_JOURNAL_NATIVE_PASS actual title+J, independent screenshots, 1280 EN/640 RU, mouse/keyboard return");
    }
}
