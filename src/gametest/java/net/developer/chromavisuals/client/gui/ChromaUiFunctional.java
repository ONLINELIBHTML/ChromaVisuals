package net.developer.chromavisuals.client.gui;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.function.Function;
import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.Translations;
import net.developer.chromavisuals.client.ModFont;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.ModuleManager;
import net.developer.chromavisuals.client.gui.components.UiElement;
import net.developer.chromavisuals.client.gui.components.Widgets;
import net.developer.chromavisuals.client.gui.components.TextField;
import net.developer.chromavisuals.module.visuals.CustomCrosshairModule;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screens.TitleScreen;
import org.lwjgl.glfw.GLFW;

/** UI interactions travel through Fabric's simulated keyboard/mouse, not widget callbacks.
 * Reflection reads layout and observed state; fixture changes are explicitly marked.
 * This mod is compiled only in the disposable QA source set. */
public final class ChromaUiFunctional implements FabricClientGameTest {
    private static final String PROFILE = "QA-UI-profile";
    private ClientGameTestContext ctx;

    @Override public void runTest(ClientGameTestContext context) {
        ctx = context;
        ctx.waitForScreen(TitleScreen.class);
        ctx.getInput().resizeWindow(1280,720);
        ctx.waitTicks(4);
        try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
            world.getClientLevel().waitForChunksRender();
            ctx.waitFor(client -> client.level != null && client.player != null && client.screen == null, 300);
            ctx.waitTicks(10);
            // Fixture only; no actual user profile directory, public server or account.
            ctx.runOnClient(client -> {
                Path game = FabricLoader.getInstance().getGameDir().toAbsolutePath().normalize();
                Path config = FabricLoader.getInstance().getConfigDir().toAbsolutePath().normalize();
                require(config.startsWith(game) && Files.isDirectory(game), "not isolated game config directory");
                require(!Files.exists(ConfigsScreen.profilesDir().resolve(PROFILE+".json")), "profile fixture already exists");
                ModConfig.currentTab = Category.STUDIO.ordinal();
                ModConfig.descriptionsRussian = false;
                ModConfig.menuSize = 0;
                ModConfig.menuUiScale = 1;
                ModConfig.dock = 0;
                module("Fullbright").setEnabled(false);
                ModConfig.favorites.remove("Fullbright");
            });
            ctx.getInput().pressKey(GLFW.GLFW_KEY_J);
            ctx.waitForScreen(MyModMenuScreen.class);
            ctx.waitTicks(12);
            shot("ui-studio-open");
            pass("J_OPEN");
            studio();
            search();
            languageAndNarrow();
            profiles();
            gallery();
            ctx.getInput().pressKey(GLFW.GLFW_KEY_J);
            ctx.waitFor(client -> client.screen == null, 100);
            pass("J_CLOSE");
        }
        ctx.waitFor(client -> client.player == null && client.level == null, 200);
        pass("DISCONNECT");
    }

    private void studio() {
        Map<String,Object> before = snapshot();
        board(2);
        checkDraft(2, true);
        require(snapshot().equals(before), "B selection mutated live config");
        shot("ui-studio-b-nova");
        board(17);
        checkDraft(2, false);
        require(snapshot().equals(before), "A side mutated live config");
        shot("ui-studio-a-current");
        board(18);
        checkDraft(2, true);
        board(20);
        checkDraft(-1, false);
        require(snapshot().equals(before), "discard changed live config");
        pass("STUDIO_COMPARE_DISCARD");
        board(1);
        require(snapshot().equals(before), "Aurora selection mutated live config");
        board(19);
        checkDraft(-1, false);
        require(!snapshot().equals(before), "Apply did not change preset configuration");
        ctx.runOnClient(client -> {
            Module neon=module("Neon Studio");
            require(neon.isEnabled(), "Neon Studio not enabled by Apply");
            require(setting(neon,"Neon Palette").equals("0"), "wrong Aurora palette");
            require(setting(neon,"Halo Style").equals("1"), "wrong Aurora halo");
            require(module("Aura").isEnabled() && module("Trails").isEnabled() &&
                    module("Ground Aura").isEnabled() && !module("Ambient Mist").isEnabled(), "Aurora mask not applied");
        });
        shot("ui-studio-applied");
        board(16);
        require(snapshot().equals(before), "Undo failed to restore all captured settings");
        pass("STUDIO_APPLY_UNDO");
        boolean still = ctx.computeOnClient(client -> ModConfig.studioStillPreview);
        board(21);
        require(ctx.computeOnClient(client -> ModConfig.studioStillPreview != still), "still sketch toggle did not switch");
        board(21);
        require(snapshot().equals(before), "restoring sketch mode changed captured config");
        pass("STUDIO_STILL");
        scrollToTop();
    }

    private void search() {
        typeIn("search", "Fullbright");
        ctx.runOnClient(client -> require("Fullbright".equals(read(menu(),"searchText")), "search text not delivered"));
        require(hasCard("Fullbright"), "All search lacks Fullbright");
        filter(1);
        require(!hasCard("Fullbright"), "On search includes disabled module");
        filter(0);
        clickScrolled(e -> card(e,"Fullbright"), e -> new XY(e.x+10,e.y+e.h/2));
        require(ctx.computeOnClient(client -> module("Fullbright").isEnabled()), "card did not enable Fullbright");
        filter(1);
        require(hasCard("Fullbright"), "On search excludes enabled module");
        filter(0);
        clickScrolled(e -> card(e,"Fullbright"), e -> new XY(e.x+e.w-38,e.y+e.h/2));
        require(ctx.computeOnClient(client -> ModConfig.favorites.contains("Fullbright")), "star not toggled");
        filter(2);
        require(hasCard("Fullbright"), "Pinned search excludes favorite");
        clickScrolled(e -> card(e,"Fullbright"), e -> new XY(e.x+e.w-38,e.y+e.h/2));
        require(!hasCard("Fullbright"), "Pinned search not refreshed after removal");
        filter(0);
        clickScrolled(e -> card(e,"Fullbright"), e -> new XY(e.x+10,e.y+e.h/2));
        require(!ctx.computeOnClient(client -> module("Fullbright").isEnabled()), "card did not disable Fullbright");
        pass("SEARCH_ALL_ON_PINNED");
        clickFixed(e -> named(e,"SearchAction"));
        typeIn("search","Fullbright Strength");
        filter(3);
        require(!hasCard("Fullbright"), "Settings-only still renders module cards");
        Predicate<UiElement> strength = e -> named(e,"SettingResult") &&
                read(e,"match") instanceof ModuleManager.SettingMatch m && m.module().name().equals("Fullbright") && m.setting().name().equals("Strength");
        require(ctx.computeOnClient(client -> items(menu()).stream().anyMatch(strength)), "exact setting not found");
        shot("ui-search-settings");
        clickScrolled(strength, ChromaUiFunctional::center);
        ctx.runOnClient(client -> {
            require(read(menu(),"openModule") == module("Fullbright"), "wrong module detail");
            require(read(menu(),"focusedSetting") instanceof ModuleManager.SettingMatch m && m.setting().name().equals("Strength"), "wrong focused setting");
        });
        ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
        ctx.waitTicks(4);
        require(ctx.computeOnClient(client -> read(menu(),"openModule")==null 
                && "Fullbright Strength".equals(read(menu(),"searchText")) && read(menu(),"searchScope")==FeatureSearch.Scope.SETTINGS),
                "Back failed to retain search/filter");
        clickFixed(e -> named(e,"SearchAction"));
        require(ctx.computeOnClient(client -> "".equals(read(menu(),"searchText")) && read(menu(),"searchScope")==FeatureSearch.Scope.ALL),
                "clear search did not reset scope");
        pass("SEARCH_SETTING_BACK_CLEAR");
    }

    private void languageAndNarrow() {
        clickFixed(e -> e==read(menu(),"languageButton"));
        ctx.waitTicks(6);
        require(ctx.computeOnClient(client -> ModConfig.descriptionsRussian && "RU".equals(read(read(menu(),"languageButton"),"label"))),
                "RU language button did not rebuild");
        shot("ui-studio-ru");
        pass("LANG_RU");
        ctx.getInput().resizeWindow(640,480);
        ctx.waitTicks(12);
        ctx.runOnClient(client -> {
            MenuScreenBase s=menu();
            require((boolean)read(s,"compactNavigation"), "compact category picker missing");
            require(s.winW <= 330 && s.winW >= 240 && s.scroll.w <318, "expected narrow Studio window: "+s.winW+"/"+s.scroll.w);
            require(s.winX >= 0 && s.winY>=0 && s.winX+s.winW<=s.width && s.winY+s.winH<=s.height, "window outside virtual viewport");
            require(s.fixed.stream().allMatch(e -> e.w>0 && e.h>0 && e.x>=s.winX && e.y>=s.winY &&
                    e.x+e.w<=s.winX+s.winW && e.y+e.h<=s.winY+s.winH), "fixed widget outside window");
        });
        ctx.runOnClient(client -> {
            var s = menu();
            StudioPanel panel = (StudioPanel) items(s).stream()
                    .filter(e -> e instanceof StudioPanel).findFirst().orElseThrow();
            StudioBoard board = (StudioBoard) read(panel,"board");
            int[][] rects = (int[][]) read(board,"rect");
            String[] labels = {"Drift","Aurora","Nova"};
            for (int i=0;i<labels.length;i++) {
                int width = rects[i][2]-10; // x+5, with 5 design pixels reserved at right
                String full = Translations.uiDraw(labels[i]);
                String fitted = StudioPanel.fitBold(client.font,labels[i],width);
                int actual = ModFont.widthBold(client.font,fitted);
                require(!fitted.isEmpty() && actual<=width, "bold text exceeds card padding: "+fitted);
                if (ModFont.widthBold(client.font,full)>width) {
                    require(fitted.endsWith("…") && full.startsWith(fitted.substring(0,fitted.length()-1)),
                            "clipped label lost localized prefix/ellipsis: "+fitted);
                } else require(fitted.equals(full), "unnecessary clipping or lost translation");
                if (i==1) require(!full.equals(labels[i]),"missing Russian Aurora localization");
                System.out.println("CV_UI_BOLD_FIT "+labels[i]+" localized="+full+" fitted="+fitted
                        +" measured="+actual+" limit="+width);
            }
            require(StudioPanel.fitBold(client.font,"Aurora",0).isEmpty(),"zero-width bold label not empty");
        });
        shot("ui-compact-ru");
        pass("NARROW_BOLD_FIT");
        // Actual category switch in the small UI; then return with quick Studio tab.
        clickFixed(e -> named(e,"QuickTab") && read(e,"category")==Category.FAVORITES);
        require(ctx.computeOnClient(client -> ModConfig.currentTab==Category.FAVORITES.ordinal()), "narrow Pins tab not reachable");
        clickFixed(e -> named(e,"QuickTab") && read(e,"category")==Category.STUDIO);
        require(ctx.computeOnClient(client -> ModConfig.currentTab==Category.STUDIO.ordinal()), "narrow Studio tab not reachable");
        Map<String,Object> before=snapshot();
        board(0);
        checkDraft(0,true);
        board(20);
        require(snapshot().equals(before), "narrow compare/discard changed config");
        shot("ui-compact-scroll");
        pass("NARROW_NAV_STUDIO");
        clickFixed(e -> e==read(menu(),"languageButton"));
        ctx.waitTicks(5);
        require(ctx.computeOnClient(client -> !ModConfig.descriptionsRussian && "EN".equals(read(read(menu(),"languageButton"),"label"))),
                "EN language button did not rebuild");
        ctx.getInput().resizeWindow(1280,720);
        ctx.waitTicks(10);
        pass("LANG_EN");
    }

    private void gallery() {
        clickFixed(e -> e==read(menu(),"languageButton"));
        for (Category category : List.of(Category.EFFECTS,Category.HUD,Category.PERFORMANCE,Category.STUDIO)) {
            // The short-screen layout uses a picker, not a sidebar. Reopen the real
            // menu on the requested saved category rather than clicking an absent tab.
            if (ctx.computeOnClient(client -> (boolean)read(menu(),"compactNavigation"))) {
                ctx.runOnClient(client -> {
                    ModConfig.currentTab = category.ordinal();
                    client.setScreen(new MyModMenuScreen());
                });
                ctx.waitForScreen(MyModMenuScreen.class);
            } else {
                clickFixed(e -> named(e,"TabItem") && ((List<?>)read(menu(),"categories")).get((int)read(e,"index"))==category);
            }
            require(ctx.computeOnClient(client -> ModConfig.currentTab==category.ordinal()),"gallery category mismatch "+category);
            ctx.getInput().setCursorPos(8,8);
            ctx.waitTicks(12);
            shot("gallery-ru-"+category.name().toLowerCase(java.util.Locale.ROOT));
        }
    }

    private void profiles() {
        // Set harmless crosshair fixture values before exercising Save in the real UI.
        ctx.runOnClient(client -> { var cross=CustomCrosshairModule.INSTANCE; cross.setEnabled(false); cross.size.set(6); cross.keybind().setKey(GLFW.GLFW_KEY_F8); });
        clickScrolled(e -> button(e,"Local profiles"), ChromaUiFunctional::center);
        ctx.waitForScreen(ConfigsScreen.class);
        ctx.waitTicks(8);
        typeIn("nameField",PROFILE);
        clickFixed(e -> e==read(menu(),"saveButton"));
        Path saved = ConfigsScreen.profilesDir().resolve(PROFILE+".json");
        require(Files.isRegularFile(saved), "Save button did not create profile");
        require(ctx.computeOnClient(client -> read(menu(),"preview") != null), "saved profile preview missing");
        Map<String,Object> initialProfile;
        try { initialProfile=LocalProfiles.read(saved); } catch(IOException ex) { throw new AssertionError(ex); }
        require(((Map<?,?>)((Map<?,?>)initialProfile.get("modules")).get("Custom Crosshair")).get("Size").toString().startsWith("6"), "profile missing saved crosshair size");
        // Fixture: simulate user's different current key/size before selecting existing profile.
        ctx.runOnClient(client -> { var cross=CustomCrosshairModule.INSTANCE; cross.size.set(12); cross.keybind().setKey(GLFW.GLFW_KEY_F7); });
        Map<String,Object> before=snapshot();
        selectProfile(PROFILE+".json");
        require(snapshot().equals(before), "selecting saved profile mutated current settings");
        require(ctx.computeOnClient(client -> read(menu(),"summary") instanceof LocalProfiles.Summary s && s.settings()>0 && s.keys()>0),
                "profile preview did not report changed setting/key");
        shot("ui-profile-preview");
        pass("PROFILE_SAVE_PREVIEW");
        clickFixed(e -> e==read(menu(),"applyButton"));
        assertCross(6, GLFW.GLFW_KEY_F7);
        clickFixed(e -> e==read(menu(),"undoButton"));
        require(snapshot().equals(before), "profile Undo didn't restore captured state");
        pass("PROFILE_APPLY_KEEP_KEYS_UNDO");
        clickScrolled(e -> e==read(menu(),"keysButton"), ChromaUiFunctional::center);
        require(ctx.computeOnClient(client -> !(boolean)read(menu(),"keepKeys")), "key import option not selected");
        clickFixed(e -> e==read(menu(),"applyButton"));
        assertCross(6, GLFW.GLFW_KEY_F8);
        clickFixed(e -> e==read(menu(),"undoButton"));
        require(snapshot().equals(before), "profile Undo didn't restore imported key");
        pass("PROFILE_APPLY_IMPORT_KEYS_UNDO");

        // On-disk change must require a refreshed preview, not silently apply.
        write(saved,"{\"modules\":{\"Custom Crosshair\":{\"Size\":\"18\"}}}");
        clickFixed(e -> e==read(menu(),"applyButton"));
        require(snapshot().equals(before), "stale profile preview allowed apply");
        require(ctx.computeOnClient(client -> String.valueOf(read(menu(),"status")).contains("Data changed")), "missing stale preview warning");
        clickFixed(e -> e==read(menu(),"applyButton"));
        assertCross(18, GLFW.GLFW_KEY_F7);
        clickFixed(e -> e==read(menu(),"undoButton"));
        require(snapshot().equals(before), "undo after stale-profile refresh failed");
        pass("PROFILE_STALE_FILE");
        write(saved,"{\"modules\":{\"Custom Crosshair\":{\"Size\":\"NaN\"}}}");
        clickScrolled(e -> button(e,"Refresh"), ChromaUiFunctional::center);
        require(ctx.computeOnClient(client -> (boolean)read(menu(),"invalidProfile") && !((UiElement)read(menu(),"applyButton")).enabled),
                "malformed profile didn't disable Apply");
        shot("ui-profile-invalid");
        require(snapshot().equals(before), "malformed profile changed live config");
        pass("PROFILE_INVALID");
        clickFixed(e -> e==read(menu(),"deleteButton"));
        require(Files.exists(saved), "first Delete removed file without confirmation");
        clickFixed(e -> e==read(menu(),"deleteButton"));
        require(!Files.exists(saved), "confirmed Delete didn't remove fixture");
        pass("PROFILE_DELETE_CONFIRM");
        ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
        ctx.waitForScreen(MyModMenuScreen.class);
        ctx.waitTicks(8);
    }

    private void assertCross(int size,int key) {
        ctx.runOnClient(client -> {
            var cross=CustomCrosshairModule.INSTANCE;
            require(cross.size.get()==size && cross.keybind().key()==key,
                    "expected cross size/key "+size+"/"+key+" got "+cross.size.get()+"/"+cross.keybind().key());
        });
    }
    private void selectProfile(String name) {
        clickScrolled(e -> named(e,"ProfileRow") && name.equals(read(e,"fileName")), ChromaUiFunctional::center);
    }
    private void board(int id) {
        clickScrolled(e -> e instanceof StudioPanel, e -> {
            StudioBoard b=(StudioBoard)read(e,"board");
            int[] r=((int[][])read(b,"rect"))[id];
            require(b.hit(r[0]+r[2]/2,r[1]+r[3]/2)==id,"wrong Studio target rectangle "+id);
            return new XY(e.x+r[0]+r[2]/2,e.y+r[1]+r[3]/2);
        });
    }
    private void checkDraft(int draft,boolean after) {
        ctx.runOnClient(client -> {
            UiElement p=items(menu()).stream().filter(e -> e instanceof StudioPanel).findFirst().orElseThrow();
            StudioComparison c=(StudioComparison)read(p,"comparison");
            require(c.draft()==draft && c.showingDraft()==after,"expected draft "+draft+"/"+after+" got "+c.draft()+"/"+c.showingDraft());
        });
    }
    private void filter(int id) {
        clickScrolled(e -> named(e,"SearchFilterBar"),e -> new XY(e.x+e.w*(2*id+1)/8,e.y+27));
        require(ctx.computeOnClient(client -> ((FeatureSearch.Scope)read(menu(),"searchScope")).ordinal()==id),"wrong search scope "+id);
    }
    private void typeIn(String field,String text) {
        clickFixed(e -> e==read(menu(),field));
        require(ctx.computeOnClient(client -> ((TextField)read(menu(),field)).value().isEmpty()), "expected empty input field "+field);
        ctx.getInput().typeChars(text);
        ctx.waitTicks(3);
        require(ctx.computeOnClient(client -> ((TextField)read(menu(),field)).value().equals(text)), "field input mismatch "+field);
    }
    private boolean hasCard(String name) { return ctx.computeOnClient(client -> items(menu()).stream().anyMatch(e -> card(e,name))); }
    private static boolean card(UiElement e,String name) { return e instanceof Widgets.ModuleCard && ((Module)read(e,"module")).name().equals(name); }
    private static boolean button(UiElement e,String label) { return e instanceof Widgets.Button && label.equals(read(e,"label")); }
    private static boolean named(Object o,String cls) { return o.getClass().getSimpleName().equals(cls); }
    private static Module module(String name) { return ModuleManager.all().stream().filter(m -> m.name().equals(name)).findFirst().orElseThrow(); }
    private static String setting(Module m,String name) { return m.settings().stream().filter(s -> s.name().equals(name)).findFirst().orElseThrow().serialize(); }
    private Map<String,Object> snapshot() { return ctx.computeOnClient(client -> LocalProfiles.capture()); }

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
    private void clickFixed(Predicate<UiElement> target) {
        Position p=ctx.computeOnClient(client -> {
            var s=menu(); var e=find(s.fixed,target);
            require(e.visible && e.enabled,"fixed target disabled/hidden");
            return pixel(s,center(e));
        });
        click(p);
    }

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
    private void scrollToTop() {
        Position p=ctx.computeOnClient(client -> { var s=menu(); return pixel(s,new XY(s.scroll.x+s.scroll.w/2,s.scroll.y+s.scroll.h/2)); });
        move(p); ctx.getInput().scroll(100); ctx.waitTicks(10);
    }
    private static Object read(Object obj,String field) {
        for (Class<?> c=obj.getClass();c!=null;c=c.getSuperclass()) {
            try { var f=c.getDeclaredField(field); f.setAccessible(true); return f.get(obj); }
            catch(NoSuchFieldException ignored) {}
            catch(ReflectiveOperationException e) { throw new AssertionError("read "+field,e); }
        }
        throw new AssertionError("missing field "+field+" on "+obj.getClass());
    }
    private static void write(Path p,String text) {
        try { Files.writeString(p,text); } catch(IOException e) { throw new AssertionError(e); }
    }
    private void shot(String name) {
        Path path=ctx.takeScreenshot(name);
        try {
            require(Files.isRegularFile(path) && Files.size(path)>0,"missing screenshot "+path);
            System.out.println("CV_UI_SCREENSHOT "+name+"="+path.toAbsolutePath());
        } catch(IOException e) { throw new AssertionError(e); }
    }
    private static void pass(String stage) { System.out.println("CV_UI_"+stage+"_PASS"); }
    private static void require(boolean condition,String message) { if(!condition) throw new AssertionError(message); }
}
