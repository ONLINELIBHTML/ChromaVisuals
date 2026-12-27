package net.developer.chromavisuals.client.gui;

import java.util.List;
import java.util.regex.Pattern;
import net.developer.chromavisuals.qa.performance.PresetFunctional;
import net.developer.chromavisuals.client.render.WorldDraw;
import java.util.function.Predicate;
import java.util.function.Function;
import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.client.ChromaEngine;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.client.gui.components.UiElement;
import net.developer.chromavisuals.client.gui.components.Widgets;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.TitleScreen;
import org.lwjgl.glfw.GLFW;

/** UI interactions travel through Fabric's simulated keyboard/mouse, not widget callbacks.
 * Reflection reads layout and observed state; fixture changes are explicitly marked.
 * This mod is compiled only in the disposable QA source set. */
public final class ChromaBenchmarkFunctional implements FabricClientGameTest {
    private ClientGameTestContext ctx;
    private static int workloadFrames;
    private static boolean workload;
    @Override public void runTest(ClientGameTestContext context) {
        ctx = context;
        ctx.waitForScreen(TitleScreen.class);
        ctx.getInput().resizeWindow(1280,720);
        ctx.waitTicks(4);
        try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
            world.getClientLevel().waitForChunksRender();
            ctx.waitFor(mc -> mc.level != null && mc.player != null && mc.screen == null, 300);
            ctx.runOnClient(mc -> {
                PresetFunctional.check(mc);
                ModConfig.battery=false;
                mc.options.renderDistance().set(6);
                mc.options.simulationDistance().set(5);
                mc.options.framerateLimit().set(120);
                mc.options.enableVsync().set(false);
                net.developer.chromavisuals.api.module.ModuleManager.all().stream()
                        .filter(m->m.name().equals("Motion Blur")||m.name().equals("Minimap")).forEach(m->m.setEnabled(true));
                WorldDraw.add(f->{
                    if(!workload) return;
                    var v=f.glow();
                    for(int i=0;i<512;i++){
                        // Camera-relative, fixed count and coordinates on every real world render.
                        float x=(i%32)*.02f-.32f,y=(i/32)*.02f-.16f,z=-3f;
                        WorldDraw.quad(v,f.pose,x,y,z,x+.015f,y,z,x+.015f,y+.015f,z,x,y+.015f,z,0x40AA66FF);
                    }
                    workloadFrames++;
                });
                workload=true;
                ModConfig.hudEnabled=true;
                ModConfig.currentTab=Category.STUDIO.ordinal();
                ModConfig.menuSize=0; ModConfig.menuUiScale=1; ModConfig.dock=0;
                ModConfig.descriptionsRussian=false;
            });
            world.getClientLevel().waitForChunksRender();
            ctx.waitTicks(20);
            open();
            start();
            require(ctx.computeOnClient(mc -> ChromaEngine.meter.warmingUp()),"button didn't arm a warmup");
            pass("START_FROM_UI");
            close();
            until(() -> ctx.computeOnClient(mc -> ChromaEngine.meter.running() && !ChromaEngine.meter.warmingUp()), "warmup never finished");
            open();
            until(() -> ctx.computeOnClient(mc -> !ChromaEngine.meter.running()),"menu failed to interrupt sampling");
            require(ctx.computeOnClient(mc -> ChromaEngine.meter.result().contains("interrupted") && ChromaEngine.benchmarkReport().isEmpty()),"incomplete result after interruption");
            pass("INTERRUPT_REPORT");
            start();
            close();
            int before=ctx.computeOnClient(mc->workloadFrames);
            until(() -> ctx.computeOnClient(mc -> !ChromaEngine.meter.running()),"run didn't finish");
            String report = ctx.computeOnClient(mc -> ChromaEngine.benchmarkReport());
            require(ctx.computeOnClient(mc -> ChromaEngine.meter.complete()),"run interrupted: " + report);
            for (String token: new String[]{"Minecraft 26.1.2"," FPS; P95 ","; P99 ","; >=50 ms: ","At request: ","At finish: ", "VSync=", "; Optimization=", "; enabled modules="})
                require(report.contains(token),"missing report column: " + token + " in " + report);
            var m=Pattern.compile("(\\d+) frames / ([\\d.]+) s; avg ([\\d.]+) FPS; P95 (>?\\d+) ms; P99 (>?\\d+) ms; >=50 ms: (\\d+)").matcher(report);
            require(m.find(),"metrics format");
            int frames=Integer.parseInt(m.group(1));
            double duration=Double.parseDouble(m.group(2)),fps=Double.parseDouble(m.group(3));
            int p95=bound(m.group(4)),p99=bound(m.group(5)),slow=Integer.parseInt(m.group(6));
            require(frames>0 && duration>=20 && Math.abs(fps-frames/duration)<0.02 && p99>=p95 && slow>=0 && slow<=frames, "metric arithmetic/bounds");
            int realWorldFrames=ctx.computeOnClient(mc->workloadFrames)-before;
            require(realWorldFrames>0 && realWorldFrames>=frames-5, "missing world workload on measured frames");
            System.out.println("CV_BENCH_RESULT: " + report.replace("\n"," | ") + " | syntheticQuadsPerWorldFrame=512 worldFramesObserved="+realWorldFrames);
            
            pass("COMPLETE_REPORT");
            open();
            clickScrolled(e -> button(e,"Copy result and settings"), ChromaBenchmarkFunctional::center);
            require(ctx.computeOnClient(mc -> mc.keyboardHandler.getClipboard().equals(report)), "copied value differs from completed result");
            pass("CLIPBOARD_MATCH");
            close();
            ctx.runOnClient(mc->workload=false);
        }
        ctx.waitFor(mc -> mc.player==null && mc.level==null, 200);
        pass("DISCONNECT");
    }
    private static int bound(String s){return s.startsWith(">")?1001:Integer.parseInt(s);}
    private void open() {
        ctx.getInput().pressKey(GLFW.GLFW_KEY_J);
        ctx.waitForScreen(MyModMenuScreen.class);
        ctx.waitTicks(10);
    }
    private void close() {
        ctx.getInput().pressKey(GLFW.GLFW_KEY_J);
        ctx.waitFor(mc -> mc.screen==null, 100);
        ctx.waitTicks(3);
    }
    private void start() {
        clickScrolled(e -> e instanceof Widgets.Button && String.valueOf(read(e,"label")).startsWith("Benchmark FPS and P99"), ChromaBenchmarkFunctional::center);
    }
    private void until(java.util.function.BooleanSupplier ready, String why) {
        long end=System.nanoTime()+90_000_000_000L;
        while (!ready.getAsBoolean()) {
            require(System.nanoTime()<end, why + ": " + ctx.computeOnClient(mc -> "active="+mc.isWindowActive()+" paused="+mc.isPaused()+" warm="+ChromaEngine.meter.warmingUp()+" seconds="+ChromaEngine.meter.seconds()+" result="+ChromaEngine.meter.result()));
            ctx.waitTicks(3);
        }
    }
    private static boolean button(UiElement e,String label) { return e instanceof Widgets.Button && label.equals(read(e,"label")); }
    private record XY(int x,int y) {}
    private record Position(double x,double y) {}
    private static XY center(UiElement e) { return new XY(e.x+e.w/2,e.y+e.h/2); }
    private static MenuScreenBase menu() {
        var screen=net.minecraft.client.Minecraft.getInstance().screen;
        require(screen instanceof MenuScreenBase,"expected Chroma screen, got "+screen);
        return (MenuScreenBase)screen;
    }
    @SuppressWarnings("unchecked")
    private static List<UiElement> items(MenuScreenBase s) { return (List<UiElement>) read(s.scroll,"items"); }
    private static UiElement find(List<UiElement> rows,Predicate<UiElement> target) {
        return rows.stream().filter(target).findFirst().orElseThrow(() -> new AssertionError("UI target not found"));
    }
    private static Position pixel(MenuScreenBase s, XY p) {
        var w=net.minecraft.client.Minecraft.getInstance().getWindow();
        require(p.x>=0 && p.y>=0 && p.x<s.width && p.y<s.height,"target offscreen "+p);
        return new Position(p.x*s.ui*w.getWidth()/w.getGuiScaledWidth(),p.y*s.ui*w.getHeight()/w.getGuiScaledHeight());
    }
    private void move(Position p) { ctx.getInput().setCursorPos(p.x,p.y); }
    private void click(Position p) { move(p); ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT); ctx.waitTicks(4); }
    /** Reveal via real wheel events, observing the actual animated geometry on each retry. */
    private void clickScrolled(Predicate<UiElement> target,Function<UiElement,XY> point) {
        for (int attempt=0;attempt<12;attempt++) {
            Object[] place=ctx.computeOnClient(client -> {
                var s=menu(); var e=find(items(s),target);
                require(e.visible && e.enabled,"scrolled target disabled/hidden");
                XY p=point.apply(e);
                if(s.scroll.contains(p.x,p.y) && p.y>=s.scroll.y+1 && p.y<s.scroll.y+s.scroll.h-1) return new Object[]{pixel(s,p),0d};
                int mid=s.scroll.y+s.scroll.h/2;
                return new Object[]{pixel(s,new XY(s.scroll.x+s.scroll.w/2,mid)), (mid-p.y)/34d};
            });
            if((double)place[1]==0d) { click((Position)place[0]); return; }
            move((Position)place[0]); ctx.getInput().scroll((double)place[1]); ctx.waitTicks(8);
        }
        throw new AssertionError("scrolled target could not be revealed by wheel");
    }
    private static Object read(Object obj,String field) {
        for (Class<?> c=obj.getClass();c!=null;c=c.getSuperclass()) {
            try { var f=c.getDeclaredField(field); f.setAccessible(true); return f.get(obj); }
            catch(NoSuchFieldException ignored) {}
            catch(ReflectiveOperationException e) { throw new AssertionError("read "+field,e); }
        }
        throw new AssertionError("missing field "+field+" on "+obj.getClass());
    }
    private static void pass(String stage) { System.out.println("CV_BENCH_"+stage+"_PASS"); }
    private static void require(boolean condition,String message) { if(!condition) throw new AssertionError(message); }
}
