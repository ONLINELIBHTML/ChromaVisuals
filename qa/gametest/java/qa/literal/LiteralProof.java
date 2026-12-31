package qa.literal;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.client.gui.ConfigsScreen;
import net.developer.chromavisuals.client.gui.MenuScreenBase;
import net.developer.chromavisuals.client.gui.MyModMenuScreen;
import net.developer.chromavisuals.client.gui.NotepadScreen;
import net.developer.chromavisuals.client.gui.WaypointListScreen;
import net.developer.chromavisuals.client.gui.components.ScrollView;
import net.developer.chromavisuals.notepad.Notepad;
import net.developer.chromavisuals.waypoint.WaypointManager;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.util.FormattedCharSequence;
import org.lwjgl.glfw.GLFW;

/** Test-only client mod. Uses actual screen rendering; never records real player data. */
public final class LiteralProof implements FabricClientGameTest {
    static final boolean FIXED = "candidate".equals(System.getenv("SCENARIO"));
    static final String GUI = "net.developer.chromavisuals.client.gui.";
    static final String FONT = "net.developer.chromavisuals.client.ModFont";
    static final StackWalker WALK = StackWalker.getInstance();
    static String row;
    static final Set<String> cells = new LinkedHashSet<>(), controls = new LinkedHashSet<>();
    ClientGameTestContext ctx;
    Screen menu;

    /** Collect draw calls only (not width checks). Distinguish actual action buttons from user text. */
    public static void glyphs(FormattedCharSequence seq) {
        if (row == null) return;
        int flags = WALK.walk(frames -> frames.limit(85).mapToInt(f -> {
            String c = f.getClassName(), m = f.getMethodName();
            if (c.equals(FONT) && (m.equals("draw") || m.equals("drawLiteral") || m.equals("drawBold"))) return 1;
            if (c.equals(row) && m.equals("render")) return 2;
            if (c.equals(GUI + "NotepadScreen$Row") && m.equals("button")) return 4;
            if (c.equals(GUI + "components.Widgets$Button") && m.equals("render")) return 8;
            return 0;
        }).reduce(0, (a,b) -> a|b));
        if ((flags & 1) == 0 || (flags & 10) == 0) return;
        StringBuilder s = new StringBuilder();
        seq.accept((i,style,cp) -> { s.appendCodePoint(cp); return true; });
        if ((flags & 2) != 0 && (flags & 4) == 0) cells.add(s.toString());
        if ((flags & 8) != 0) controls.add(s.toString());
    }

    static void insist(boolean value, String message) { if (!value) throw new AssertionError(message); }
    static Field field(Class<?> cls,String name) throws ReflectiveOperationException {
        Field f=cls.getDeclaredField(name);f.setAccessible(true);return f;
    }
    static Object call(Object obj,String name,Class<?>[] types,Object...args) throws ReflectiveOperationException {
        Method m=obj.getClass().getDeclaredMethod(name,types);m.setAccessible(true);return m.invoke(obj,args);
    }
    static void seedProfile(ConfigsScreen sc,String name) throws ReflectiveOperationException {
        // onSave is the callback used by the real Save control. The display name is a local file name.
        field(ConfigsScreen.class,"nameText").set(sc,name);
        call(sc,"onSave",new Class<?>[0]);
        insist(Files.isRegularFile(ConfigsScreen.profilesDir().resolve(name+".json")), "profile not saved");
    }

    void seed() {
        ctx.runOnClient(mc -> {
            try {
                ConfigsScreen sc=new ConfigsScreen(menu);mc.setScreen(sc);
                insist(ConfigsScreen.profileNames().isEmpty(),"not a fresh synthetic profile directory");
                seedProfile(sc,"00-test"); // first row selected by default; second is a real unselected row
                seedProfile(sc,"Save");
                WaypointManager.add("Remove",10,70,20,"minecraft:overworld",125,200,255);
                Notepad.addNote("Save");Notepad.addTodo("Remove");Notepad.addPlace("Save");
                // A fresh disk read rather than assertions against just-created objects.
                WaypointManager.load();
                field(Notepad.class,"data").set(null,null);
                insist(WaypointManager.all().stream().anyMatch(w -> "Remove".equals(w.name)), "waypoint disk reload");
                insist(Notepad.notes().stream().anyMatch(n -> "Save".equals(n.text)), "note disk reload");
                insist(Notepad.todos().stream().anyMatch(n -> "Remove".equals(n.text)), "todo disk reload");
                insist(Notepad.places().stream().anyMatch(n -> "Save".equals(n.name)), "place disk reload");
            } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
        });
    }

    void shot(String tag) {
        AtomicBoolean done=new AtomicBoolean();
        ctx.runOnClient(mc -> Screenshot.takeScreenshot(mc.getMainRenderTarget(),img -> {
            try(img) {img.writeToFile(Path.of(System.getenv("CV_PROOF"),tag+".png"));done.set(true);}
            catch(Exception e) {throw new AssertionError(e);}
        }));
        ctx.waitFor(mc->done.get(),180);
    }
    void check(boolean ru,int item) {
        String[] names={"ConfigsScreen$ProfileRow","WaypointListScreen$WaypointRow",
                        "NotepadScreen$NoteRow","NotepadScreen$TodoRow","NotepadScreen$PlaceRow"};
        String raw=(item==1||item==3)?"Remove":"Save";
        String translation=raw.equals("Remove")?"Удалить":"Сохранить";
        String wanted=ru&&!FIXED?translation:raw;
        String wrong=wanted.equals(raw)?translation:raw;
        String lang=ru?"ru":"en";
        String button=ru?"Сохранить":"Save";
        ctx.runOnClient(mc -> {
            try {
                ModConfig.descriptionsRussian=ru;
                row=null;
                if (item==0) {
                    ConfigsScreen sc=new ConfigsScreen(menu);mc.setScreen(sc);
                    ((ScrollView)field(MenuScreenBase.class,"scroll").get(sc)).restoreOffset(Integer.MAX_VALUE);
                } else if (item==1) mc.setScreen(new WaypointListScreen(menu));
                else {
                    NotepadScreen sc=new NotepadScreen(menu);mc.setScreen(sc);
                    call(sc,"open",new Class<?>[]{int.class},item-2);
                }
                cells.clear();controls.clear();row=GUI+names[item];
            } catch(ReflectiveOperationException e) {throw new AssertionError(e);}
        });
        ctx.waitTicks(12);
        ctx.runOnClient(mc -> {
            row=null;
            insist(cells.contains(wanted)&&!cells.contains(wrong),
                 lang+" "+names[item]+" expected="+wanted+" forbidden="+wrong+" actual="+cells);
            if (item==0||item==4) insist(controls.contains(button),"missing genuine "+button+" control: "+controls);
            System.out.println("CHROMA20_NATIVE_DATA "+lang+" "+names[item]+" stored="+raw+" rendered="+wanted+
                ((item==0||item==4)?" action="+button:""));
        });
        if (ru||item==4) shot(lang+"-"+item);
    }
    @Override public void runTest(ClientGameTestContext c) {
        ctx=c;ctx.waitForScreen(TitleScreen.class);
        try(TestSingleplayerContext world=ctx.worldBuilder().create()){
            world.getClientLevel().waitForChunksRender();
            ctx.waitFor(mc->mc.player!=null&&mc.screen==null,300);
            boolean saved=ctx.computeOnClient(mc->ModConfig.descriptionsRussian);
            int scale=ctx.computeOnClient(mc->mc.options.guiScale().get());
            ctx.runOnClient(mc->mc.options.guiScale().set(1));
            ctx.getInput().resizeWindow(1100,680);ctx.waitTicks(10);
            ctx.getInput().pressKey(GLFW.GLFW_KEY_J);ctx.waitFor(mc->mc.screen instanceof MyModMenuScreen,180);
            menu=ctx.computeOnClient(mc->mc.screen);
            seed();
            for(boolean ru : new boolean[]{true,false}) for(int i=0;i<5;i++) check(ru,i);
            ctx.runOnClient(mc->{row=null;ModConfig.descriptionsRussian=saved;mc.options.guiScale().set(scale);mc.setScreen(null);});
            ctx.waitFor(mc->mc.screen==null,160);
        }
        ctx.waitForScreen(TitleScreen.class);
        System.out.println("CHROMA20_NATIVE_PASS "+System.getenv("SCENARIO"));
    }
}
