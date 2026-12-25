package net.developer.chromavisuals.client.gui;

import net.developer.chromavisuals.BuildInfo;

import net.developer.chromavisuals.client.ChromaEngine;
import net.developer.chromavisuals.client.ModFont;
import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ColorSetting;
import net.developer.chromavisuals.api.module.KeybindSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.ModuleGroup;
import net.developer.chromavisuals.api.module.ModuleManager;
import net.developer.chromavisuals.api.module.ModeSetting;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.api.module.Setting;
import net.developer.chromavisuals.client.gui.components.CrosshairPreview;
import net.developer.chromavisuals.client.gui.components.VisualPreview;
import net.developer.chromavisuals.client.gui.components.TextField;
import net.developer.chromavisuals.module.visuals.CustomCrosshairModule;
import net.developer.chromavisuals.client.gui.components.UiElement;
import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.developer.chromavisuals.client.gui.components.Widgets;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.List;

/**
 * Главное меню мода: боковая панель категорий, поиск, сетка карточек
 * функций и страница настроек выбранной функции - всё в одном окне.
 */
public class MyModMenuScreen extends MenuScreenBase {

    private static final Category[] ALL_CATEGORIES = Category.values();
    private List<Category> categories = new ArrayList<>();
    private static final int ROW_GAP = 4;

    private Module openModule;
    private String searchText = "";
    private TextField search;
    private Widgets.Button languageButton;

    private int sideW;
    private int tabTop;
    private int tabH;
    private float indicatorY = Float.NaN;
    private long visibilitySignature;
    private int activeSignature = -1;

    private static final net.minecraft.resources.Identifier LOGO =
            net.minecraft.resources.Identifier.fromNamespaceAndPath("chromavisuals", "textures/gui/logo.png");

    public MyModMenuScreen() {
        super("ChromaVisuals - Control Center");
    }

    private static final int STATUS_H = 18;
    private static final int FOOTER_H = 74;
    private static final String VERSION = BuildInfo.VERSION;
    /** Цвет точки у каждой вкладки (как цветные маркеры в боковом меню). */
    private static final int[] DOTS = {0xFFFF4F7A, 0xFFFF8A3C, 0xFFFFC93C, 0xFFB6F23C, 0xFF3DD68C, 0xFF2FD9C4,
            0xFF35B6FF, 0xFF5B6CFF, 0xFF8B5CFF, 0xFFC04BFF, 0xFFFF4FD2, 0xFFFF7A9C, 0xFFFFB84F, 0xFF7CF2FF, 0xFFB9BED4};

    @Override
    protected int preferredWidth() {
        return 660;
    }

    @Override
    protected int preferredHeight() {
        return 390;
    }

    private Category currentTab() {
        int t = ModConfig.currentTab;
        return t >= 0 && t < ALL_CATEGORIES.length ? ALL_CATEGORIES[t] : Category.VISUALS;
    }

    @Override
    protected void build() {
        this.categories = visibleCategories();

        if (!this.categories.contains(this.currentTab())) {
            ModConfig.currentTab = (this.categories.size() > 1 ? this.categories.get(1) : this.categories.get(0)).ordinal();
        }

        // Ширина боковой панели - по самой длинной вкладке (название + место под счётчик), но не больше 30% окна
        int longest = 0;
        for (Category c : this.categories) {
            longest = Math.max(longest, ModFont.width(this.font, c.displayName()));
        }
        this.sideW = Math.max(120, Math.min(Math.max(120, this.winW * 3 / 10), longest + 78));

        int closeSize = 20;
        int top = this.winY + (HEADER_H - closeSize) / 2;
        this.addFixed(new Widgets.IconButton(Widgets.Icon.CLOSE, true, this::onClose),
                this.winX + this.winW - 10 - closeSize, top, closeSize, closeSize);

        int langW = 34;
        int langX = this.winX + this.winW - 10 - closeSize - 6 - langW;
        this.languageButton = new Widgets.Button(languageLabel(), Widgets.Button.NEUTRAL, () -> {
            ModConfig.descriptionsRussian = !ModConfig.descriptionsRussian;
            this.languageButton.setLabel(languageLabel());
            this.rebuildContent();
        });
        this.languageButton.tooltip("Interface language: EN / RU (feature names stay in English)");
        this.addFixed(this.languageButton, langX, top, langW, closeSize);

        int searchW = Math.max(80, Math.min(190, (langX - 8 - this.winX) / 3));
        int searchX = langX - 8 - searchW;

        this.search = new TextField("Search features and settings…")
                .maxLength(40)
                .onChange(text -> {
                    this.searchText = text;

                    if (!text.trim().isEmpty()) {
                        this.openModule = null;
                    }

                    this.scroll.resetScroll();
                    this.rebuildContent();
                });
        this.addField(this.search.rightPadding(22), searchX, top, searchW, closeSize);
        this.search.setValue(this.searchText);

        this.tabTop = this.winY + HEADER_H + 8;
        int available = this.winH - HEADER_H - 16 - STATUS_H - FOOTER_H;
        this.tabH = Math.max(11, Math.min(22, available / this.categories.size()));

        for (int i = 0; i < this.categories.size(); i++) {
            this.addFixed(new TabItem(i), this.winX + 8, this.tabTop + i * this.tabH, this.sideW - 16, this.tabH - 2);
        }

        // красная кнопка закрытия внизу боковой панели
        Widgets.Button exit = new Widgets.Button("CLOSE MENU", Widgets.Button.DANGER, this::onClose);
        this.addFixed(exit, this.winX + 10, this.winY + this.winH - STATUS_H - 30, this.sideW - 20, 20);

        this.rebuildContent();
    }

    private static String languageLabel() {
        return ModConfig.descriptionsRussian ? "RU" : "EN";
    }

    private boolean searching() {
        return !this.searchText.trim().isEmpty();
    }

    private static List<Category> visibleCategories() {
        List<Category> list = new ArrayList<>();

        for (Category category : Category.TABS) {
            if (category == Category.STUDIO || category == Category.SETTINGS || category == Category.ACTIVE || category == Category.FAVORITES
                    || !ModuleManager.byTab(category).isEmpty()) {
                list.add(category);
            }
        }

        return list;
    }

    private void selectTab(int position) {
        revealContent();
        ModConfig.currentTab = this.categories.get(position).ordinal();
        this.openModule = null;
        this.searchText = "";
        this.search.setValue("");
        this.scroll.resetScroll();
        this.rebuildContent();
    }

    private void openModuleView(Module module) {
        revealContent();
        ModConfig.recent.remove(module.name());
        ModConfig.recent.add(0,module.name());
        while (ModConfig.recent.size()>3) ModConfig.recent.removeLast();
        // часть группы открывается на странице своей группы
        this.openModule = module.menuGroup() != null ? module.menuGroup() : module;
        this.scroll.resetScroll();
        this.rebuildContent();
    }

    private void closeModuleView() {
        revealContent();
        this.openModule = null;
        this.scroll.resetScroll();
        this.rebuildContent();
    }

    private void rebuildContent() {
        this.scroll.clear();

        int x0 = this.winX + this.sideW + 10;
        int y0 = this.winY + HEADER_H + 8;
        int w0 = this.winW - this.sideW - 10 - 18;
        int h0 = this.winH - HEADER_H - 14 - STATUS_H;
        this.scroll.setBounds(x0, y0, w0, h0);

        if (this.openModule != null) {
            // открытая функция важнее поиска: из результатов поиска тоже можно зайти в настройки
            this.buildModuleDetail(w0);
        } else if (this.searching()) {
            this.buildSearch(w0);
        } else {
            this.buildCategory(w0);
        }

        this.scroll.addPadding(8);
        this.visibilitySignature = this.computeSignature();
        this.activeSignature = this.enabledSignature();
    }

    private long computeSignature() {
        if (this.openModule == null) {
            return 0L;
        }

        long h = 17;
        if (this.openModule instanceof net.developer.chromavisuals.module.effects.OptimizationModule opt) {
            h = h * 31 + opt.layoutKey();
        }
        for (Setting s : this.openModule.settings()) {
            h = h * 31 + (s.isVisible() ? 1 : 2);
        }
        if (this.openModule instanceof ModuleGroup group) {
            for (Module part : group.parts()) {
                h = h * 31 + (part.isEnabled() ? 3 : 4);
                for (Setting s : part.settings()) {
                    h = h * 31 + (s.isVisible() ? 1 : 2);
                }
            }
        }
        return h;
    }

    private int enabledSignature() {
        if (this.openModule != null || this.searching()) {
            return -1;
        }
        if (this.currentTab() == Category.ACTIVE) {
            return ModuleManager.enabled().size();
        }
        if (this.currentTab() == Category.FAVORITES) {
            return ModConfig.favorites.hashCode();
        }
        return -1;
    }

    @Override
    protected void frameUpdate() {
        ModuleManager.syncGroups();
        if (this.openModule != null && this.computeSignature() != this.visibilitySignature) {
            this.rebuildContent();
        } else if (this.enabledSignature() != this.activeSignature) {
            this.rebuildContent();
        }
    }

    private int put(UiElement element, int y) {
        this.scroll.add(element, 0, y);
        return y + element.h + ROW_GAP;
    }

    private int section(String title, int w, int y) {
        Widgets.Section s = new Widgets.Section(title, w);
        this.scroll.add(s, 0, y);
        return y + s.h + 2;
    }

    /** Открытая панель: строки складываются внутрь, высота выставляется при закрытии. */
    private final class Box {
        final Widgets.Panel panel;
        final int x;
        final int y;
        final int w;
        int cy;

        Box(String title, int x, int y, int w) {
            this.panel = new Widgets.Panel(title, w);
            this.x = x;
            this.y = y;
            this.w = w;
            MyModMenuScreen.this.scroll.add(this.panel, x, y);
            this.cy = y + (title == null || title.isEmpty() ? 8 : Widgets.Panel.HEADER);
        }

        int inner() {
            return this.w - 16;
        }

        Box add(UiElement e) {
            MyModMenuScreen.this.scroll.add(e, this.x + 8, this.cy);
            this.cy += e.h + 2;
            return this;
        }

        /** Нижний край панели. */
        int close() {
            this.panel.size(this.w, this.cy - this.y + 6);
            MyModMenuScreen.this.scroll.extendTo(this.y + this.panel.h);
            return this.y + this.panel.h;
        }
    }

    /** Группа функций для одной панели. */
    private record Group(String title, List<Module> modules) {
    }

    /** Высота панели с группой функций. */
    private static int groupHeight(Group g) {
        return Widgets.Panel.HEADER + g.modules().size() * (Widgets.ModuleCard.HEIGHT + 2) + 6;
    }

    /** Панели в две колонки: каждая следующая встаёт в более короткую колонку. */
    private int panels(List<Group> groups, int w, int y) {
        int cols = w >= 380 ? 2 : 1;
        int gap = 10;
        int colW = (w - gap * (cols - 1)) / cols;
        int[] heights = new int[cols];
        java.util.Arrays.fill(heights, y);
        for (Group group : groups) {
            int c = 0;
            for (int i = 1; i < cols; i++) {
                if (heights[i] < heights[c]) {
                    c = i;
                }
            }
            Box box = new Box(group.title(), c * (colW + gap), heights[c], colW);
            for (Module module : group.modules()) {
                box.add(new Widgets.ModuleCard(module, box.inner(), () -> this.openModuleView(module), null));
            }
            heights[c] = box.close() + gap;
        }
        int bottom = y;
        for (int h : heights) {
            bottom = Math.max(bottom, h);
        }
        return bottom;
    }

    /** Делит длинный список на панели по 9-12 функций, подписывая диапазон букв. */
    private static List<Group> chunk(String title, List<Module> modules) {
        List<Group> out = new ArrayList<>();
        int parts = Math.max(1, (int) Math.ceil(modules.size() / 11.0));
        if (parts > 1 && parts % 2 == 1) {
            parts++; // чётное число: колонки ровнее
        }
        int per = (int) Math.ceil(modules.size() / (double) parts);
        List<Module> sorted = new ArrayList<>(modules);
        sorted.sort((a, b) -> a.name().compareToIgnoreCase(b.name()));
        for (int i = 0; i < sorted.size(); i += per) {
            List<Module> part = sorted.subList(i, Math.min(sorted.size(), i + per));
            String t = net.developer.chromavisuals.Translations.ui(title);
            if (parts > 1) {
                char from = Character.toUpperCase(part.get(0).name().charAt(0));
                char to = Character.toUpperCase(part.get(part.size() - 1).name().charAt(0));
                t = t + "  " + from + (from == to ? "" : " - " + to);
            }
            out.add(new Group(t, new ArrayList<>(part)));
        }
        return out;
    }

    private int grid(List<Module> modules, int w, int y) {
        return this.panels(chunk("Features", modules), w, y);
    }

    private String sceneMessage="";

    private void studioTools(int w,int top) {
        boolean ru=ModConfig.descriptionsRussian;
        var tools=new Box("Chroma Engine",0,top,w);
        int width=tools.inner();
        String result=ChromaEngine.meter.result();
        tools.add(new Widgets.Button(ru?"Локальные профили":"Local profiles",Widgets.Button.PRIMARY,
                () -> Minecraft.getInstance().setScreen(new ConfigsScreen(this))).size(width,24));
        tools.add(new Widgets.TextBlock(this.font,ChromaEngine.stats()+"   "+result,width,UiTheme.TEXT_DIM));
        tools.add(new Widgets.Button(ChromaEngine.meter.running() ?
                (ru?"Закрой меню для замера":"Close menu to measure") :
                (ru?"Замер FPS и P99  ·  20 секунд":"Benchmark FPS and P99  ·  20 s"),Widgets.Button.PRIMARY,()->{
            if (!ChromaEngine.meter.running()) ChromaEngine.benchmark();
            requestRebuild();
        }).size(width,24));
        tools.add(new Widgets.ToggleRow(ru?"Экономия заряда":"Battery saver",
                ChromaEngine.lowMemory()?(ru?"Мало памяти JVM. Рекомендую профиль HP":"Low heap. Try the HP profile"):"30 FPS / 8 FPS",
                ()->ModConfig.battery,v->ModConfig.battery=v,width));
        tools.add(new Widgets.ToggleRow(ru?"Пульс музыки":"Music pulse","",()->ModConfig.musicPulse,v->ModConfig.musicPulse=v,width));
        tools.add(new Widgets.ModeRow(ru?"Тема":"Theme", UiTheme.THEMES,()->ModConfig.menuTheme,v->ModConfig.menuTheme=v,width));
        tools.add(new Widgets.ModeRow(ru?"Положение окна":"Window position",ru?new String[]{"Центр","Слева","Справа"}:
                new String[]{"Center","Left","Right"},()->ModConfig.dock,v->{ModConfig.dock=v; rebuildWidgets();},width));
        var scenes=new Box((ru?"Сцены   ·   ":"Scenes   ·   ")+StudioPanel.PLACES[StudioPanel.slot()],0,tools.close()+8,w);
        var clipboard=Minecraft.getInstance().keyboardHandler;
        scenes.add(new Widgets.ToggleRow(ru?"Автовыбор при входе":"Apply on join","",()->ModConfig.autoProfile,v->ModConfig.autoProfile=v,width));
        int slot=StudioPanel.slot();
        scenes.add(new Widgets.Button(ru?"Запомнить для этого сервера":"Save for this slot",Widgets.Button.PRIMARY,()->{
            ModConfig.sceneCodes[slot]=StudioPanel.code();
            sceneMessage=ru?"Сцена сохранена":"Scene saved";
            requestRebuild();
        }).size(width,23));
        if (ModConfig.sceneCodes[slot]!=null) scenes.add(new Widgets.Button(ru?"Очистить слот":"Clear slot",Widgets.Button.NEUTRAL,()->{
            ModConfig.sceneCodes[slot]=null;
            sceneMessage="";
            requestRebuild();
        }).size(width,22));
        scenes.add(new Widgets.Button(ru?"Скопировать код сцены":"Copy scene code",Widgets.Button.NEUTRAL,()->{
            clipboard.setClipboard(StudioPanel.code());
            sceneMessage=ru?"Код скопирован":"Copied";
            requestRebuild();
        }).size(width,22));
        scenes.add(new Widgets.Button(ru?"Применить код из буфера":"Apply from clipboard",Widgets.Button.NEUTRAL,()->{
            sceneMessage=StudioPanel.apply(clipboard.getClipboard().trim())?(ru?"Готово":"Applied"):(ru?"Неверный код":"Invalid code");
            requestRebuild();
        }).size(width,22));
        if (!sceneMessage.isEmpty()) scenes.add(new Widgets.TextBlock(this.font,sceneMessage,width,UiTheme.TEXT_DIM));
        var quick=new Box(ru?"Эффекты и недавние":"Effects and recent",0,scenes.close()+8,w);
        var names=new java.util.LinkedHashSet<>(java.util.List.of("Motion Art","Dynamic Island","Chroma Director","Neon Studio"));
        names.addAll(ModConfig.recent);
        for (String name:names) for (Module module:ModuleManager.all()) {
            if (module.name().equals(name)) quick.add(new Widgets.ModuleCard(module,width,()->openModuleView(module),null));
        }
        quick.close();
    }

    private void buildCategory(int w) {
        Category tab = this.currentTab();
        int y = 0;

        if (tab == Category.STUDIO) {
            var board=new StudioPanel(w, () -> this.selectTab(this.categories.indexOf(Category.EFFECTS)));
            this.put(board,0);
            studioTools(w,board.h+8);
            return;
        }
        if (tab == Category.SETTINGS) {
            this.buildSettings(w);
            return;
        }

        if (tab == Category.ACTIVE) {
            this.buildActive(w);
            return;
        }

        if (tab == Category.FAVORITES) {
            List<Module> favs = new ArrayList<>();
            for (String name : ModConfig.favorites) {
                for (Module module : ModuleManager.all()) {
                    if (!module.isHidden() && module.name().equals(name)) {
                        Module shown = module.menuGroup() != null ? module.menuGroup() : module;
                        if (!favs.contains(shown)) {
                            favs.add(shown);
                        }
                    }
                }
            }
            if (favs.isEmpty()) {
                this.put(new Widgets.TextBlock(this.font,
                        "No favorites yet. Hover a feature card and click the star to pin it here.",
                        w, UiTheme.TEXT_FAINT), y);
                return;
            }
            this.panels(chunk("Favorites", favs), w, y);
            return;
        }

        if (tab == Category.MEDIA) {
            Box box = new Box("Music player", 0, y, w);
            Widgets.Button open = new Widgets.Button("Open music player", Widgets.Button.PRIMARY,
                    () -> Minecraft.getInstance().setScreen(new MusicPlayerScreen(this)));
            open.size(box.inner(), 24);
            box.add(open);
            y = box.close() + 10;
        }

        if (tab == Category.WORLD) {
            Box box = new Box("Waypoints", 0, y, w);
            Widgets.Button manage = new Widgets.Button("Manage waypoints", Widgets.Button.PRIMARY,
                    () -> Minecraft.getInstance().setScreen(new WaypointListScreen(this)));
            manage.size(box.inner(), 24);
            box.add(manage);
            box.add(new Widgets.ToggleRow("Auto death waypoint", "",
                    () -> ModConfig.autoDeathWaypoint, v -> ModConfig.autoDeathWaypoint = v, box.inner())
                    .tooltip("Creates a waypoint where you died"));
            y = box.close() + 10;
        }

        // Вкладка с разделами (Info): сначала свои функции, затем каждый раздел под своим заголовком
        boolean hasSections = false;
        for (Category c : ALL_CATEGORIES) {
            if (c != tab && c.tab() == tab && !ModuleManager.byCategory(c).isEmpty()) {
                hasSections = true;
                break;
            }
        }

        if (hasSections) {
            List<Group> groups = new ArrayList<>();
            List<Module> own = ModuleManager.byCategory(tab);
            if (!own.isEmpty()) {
                groups.addAll(chunk("General", own));
            }
            for (Category c : ALL_CATEGORIES) {
                List<Module> group = c != tab && c.tab() == tab ? ModuleManager.byCategory(c) : List.of();
                if (!group.isEmpty()) {
                    groups.addAll(chunk(c.displayName(), group));
                }
            }
            this.panels(groups, w, y);
            return;
        }

        List<Module> modules = ModuleManager.byTab(tab);

        if (modules.isEmpty()) {
            this.put(new Widgets.TextBlock(this.font, "There are no features in this tab yet.", w, UiTheme.TEXT_FAINT), y);
            return;
        }

        this.panels(chunk(tab.displayName(), modules), w, y);
    }

    private void buildActive(int w) {
        List<Module> enabled = ModuleManager.enabled();
        int y = 0;

        if (enabled.isEmpty()) {
            this.put(new Widgets.TextBlock(this.font,
                    "No features are enabled yet. Pick a tab on the left and click a card to turn a feature on.",
                    w, UiTheme.TEXT_FAINT), y);
            return;
        }

        y = this.panels(chunk("Enabled (" + enabled.size() + ")", enabled), w, y);

        Widgets.Button off = new Widgets.Button("Turn everything off", Widgets.Button.DANGER, () -> {
            for (Module module : ModuleManager.enabled()) {
                module.setEnabled(false);
            }
            this.rebuildContent();
        });
        off.size(Math.min(w, 180), 24);
        this.put(off, y + 2);
    }

    private void buildSearch(int w) {
        List<Module> results = ModuleManager.search(this.searchText);
        int y = 0;

        List<ModuleManager.SettingMatch> settingResults = ModuleManager.searchSettings(this.searchText);

        if (results.isEmpty() && settingResults.isEmpty()) {
            this.put(new Widgets.TextBlock(this.font, "Nothing found for “" + this.searchText.trim() + "”.",
                    w, UiTheme.TEXT_FAINT), y);
            return;
        }

        for (Category category : Category.TABS) {
            List<Module> group = new ArrayList<>();

            for (Module module : results) {
                if (module.category().tab() == category) {
                    group.add(module);
                }
            }

            if (group.isEmpty()) {
                continue;
            }

            y = this.panels(chunk(category.displayName(), group), w, y);
        }

        // Совпадения по настройкам: клик открывает окно нужной функции
        if (!settingResults.isEmpty()) {
            y = this.section("Settings", w, y);
            int shown = 0;
            for (ModuleManager.SettingMatch match : settingResults) {
                if (shown++ >= 40) {
                    break;
                }
                SettingResult row = new SettingResult(match, w);
                this.scroll.add(row, 0, y);
                y += row.h + 4;
            }
        }
    }

    /** Строка результата поиска по настройке: "Функция › Настройка" и описание. */
    private final class SettingResult extends net.developer.chromavisuals.client.gui.components.UiElement {
        private final ModuleManager.SettingMatch match;

        private SettingResult(ModuleManager.SettingMatch match, int width) {
            this.match = match;
            this.size(width, 30);
        }

        @Override
        public void render(GuiGraphicsExtractor g, net.minecraft.client.gui.Font font, float dt) {
            int fill = UiTheme.lerpColor(UiTheme.CARD, UiTheme.CARD_HOVER, this.hoverAnim);
            UiTheme.rrect(g, this.x, this.y, this.w, this.h, 6, fill);
            UiTheme.rrectBorder(g, this.x, this.y, this.w, this.h, 6,
                    UiTheme.lerpColor(UiTheme.BORDER, UiTheme.BORDER_STRONG, this.hoverAnim));
            String moduleName = this.match.module().name() + "  ›  ";
            int mw = net.developer.chromavisuals.client.ModFont.width(font, moduleName);
            UiTheme.text(g, font, moduleName, this.x + 10, this.y + 5, UiTheme.TEXT_FAINT);
            UiTheme.textFit(g, font, this.match.setting().name(), this.x + 10 + mw, this.y + 5, this.w - 20 - mw, UiTheme.TEXT);
            String desc = this.match.setting().description();
            UiTheme.textFit(g, font, desc == null ? "" : desc, this.x + 10, this.y + 17, this.w - 20, UiTheme.TEXT_DIM);
        }

        @Override
        public boolean mouseClicked(double mx, double my, int button) {
            if (button != 0) {
                return false;
            }
            playClick();
            Module module = this.match.module();
            ModConfig.currentTab = module.category().tab().ordinal();
            MyModMenuScreen.this.searchText = "";
            MyModMenuScreen.this.search.setValue("");
            MyModMenuScreen.this.openModuleView(module);
            return true;
        }
    }

    private void buildSettings(int w) {
        int cols = w >= 380 ? 2 : 1;
        int gap = 10;
        int colW = (w - gap * (cols - 1)) / cols;
        int rightX = cols == 2 ? colW + gap : 0;

        Box cfg = new Box("Configurations", 0, 0, colW);
        Widgets.Button configs = new Widgets.Button("Save / load a settings profile", Widgets.Button.PRIMARY,
                () -> Minecraft.getInstance().setScreen(new ConfigsScreen(this)));
        configs.size(cfg.inner(), 24);
        cfg.add(configs);
        int leftY = cfg.close() + gap;

        Box hud = new Box("HUD", 0, leftY, colW);
        int iw = hud.inner();
        hud.add(new Widgets.ModeRow("HUD style", ModConfig.HUD_STYLES,
                () -> ModConfig.hudStyle, v -> ModConfig.hudStyle = v, iw)
                .tooltip("Glass: rounded translucent panels with soft shadow. Minimal: text only with a light shadow. "
                        + "Classic: the old flat panels"));
        hud.add(new Widgets.ToggleRow("Show HUD", "", () -> ModConfig.hudEnabled, v -> ModConfig.hudEnabled = v, iw)
                .tooltip("Show the mod's HUD elements. To move them, open the chat and drag them"));
        hud.add(new Widgets.ToggleRow("HUD inside the menu", "", () -> ModConfig.hudInMenu, v -> ModConfig.hudInMenu = v, iw)
                .tooltip("Show enabled HUD elements while this menu is open. Hold Alt to make the menu see-through"));
        hud.add(new Widgets.ToggleRow("Match HUD to menu color", "", () -> ModConfig.hudSyncAccent, v -> ModConfig.hudSyncAccent = v, iw)
                .tooltip("HUD colors follow the menu accent color (white and gray stay as they are)"));
        leftY = hud.close() + gap;

        // вид всех панелей HUD сразу
        Box look = new Box("HUD panels look", 0, leftY, colW);
        int lw = look.inner();
        look.add(new Widgets.ModeRow("Preset", UiTheme.HUD_PRESETS, () -> ModConfig.hudPreset, v -> {
            UiTheme.applyHudPreset(v);
            this.rebuildWidgets();
        }, lw).tooltip("Ready looks for all HUD panels: Pure Black, Frost White (light glass), Rainbow (colors flow), "
                + "Clear (almost no background). You can fine tune everything below after picking one"));
        look.add(new Widgets.SliderRow("Panel opacity", 0.1f, 1.0f, 0.05f, "",
                () -> ModConfig.hudOpacity, v -> ModConfig.hudOpacity = v, lw)
                .tooltip("How see-through the background of all HUD panels is"));
        look.add(new Widgets.SliderRow("Corner radius", 0, 10, 1, " px",
                () -> (float) ModConfig.hudRadius, v -> ModConfig.hudRadius = Math.round(v), lw));
        look.add(new Widgets.ToggleRow("Border", "", () -> ModConfig.hudBorder, v -> ModConfig.hudBorder = v, lw)
                .tooltip("Thin light outline around panels"));
        look.add(new Widgets.ToggleRow("Shadow", "", () -> ModConfig.hudShadow, v -> ModConfig.hudShadow = v, lw)
                .tooltip("Soft shadow under panels"));
        look.add(new Widgets.ToggleRow("Color strip", "", () -> ModConfig.hudAccentStrip, v -> ModConfig.hudAccentStrip = v, lw)
                .tooltip("Small colored strip on the side of panels"));
        look.add(new Widgets.ToggleRow("Glass shine", "", () -> ModConfig.hudShine, v -> ModConfig.hudShine = v, lw)
                .tooltip("Light line on the top edge, like glass"));
        net.developer.chromavisuals.api.module.ColorSetting panelColor = new net.developer.chromavisuals.api.module.ColorSetting(
                "Panel color", "", ModConfig.hudPanelR, ModConfig.hudPanelG, ModConfig.hudPanelB, 255, c -> {
            ModConfig.hudPanelR = c.rawR();
            ModConfig.hudPanelG = c.rawG();
            ModConfig.hudPanelB = c.rawB();
        });
        look.add(new Widgets.ColorRow("Panel color", panelColor, false, lw));
        leftY = look.close() + gap;

        int rightY = cols == 2 ? 0 : leftY;
        Box accent = new Box("Accent color", rightX, rightY, colW);
        net.developer.chromavisuals.api.module.ColorSetting color = new net.developer.chromavisuals.api.module.ColorSetting(
                "Menu color", "", ModConfig.menuAccentR, ModConfig.menuAccentG, ModConfig.menuAccentB, 255, c -> {
            ModConfig.menuAccentR = c.rawR();
            ModConfig.menuAccentG = c.rawG();
            ModConfig.menuAccentB = c.rawB();
        });
        accent.add(new Widgets.ColorRow("Menu color", color, false, accent.inner()));
        rightY = accent.close() + gap;

        // Готовые темы окна меню и свои цвета
        Box theme = new Box("Menu theme", rightX, rightY, colW);
        int tw = theme.inner();
        theme.add(new Widgets.ModeRow("Theme", UiTheme.THEMES, () -> ModConfig.menuTheme, v -> {
            ModConfig.menuTheme = v;
            this.rebuildWidgets();
        }, tw).tooltip("Default: dark glass. Pure Black, Pure White, Midnight: ready themes. Rainbow: the accent color "
                + "flows through all colors (HUD too, if it matches the menu). Custom: pick the background and text colors yourself"));
        if (ModConfig.menuTheme == 5) {
            net.developer.chromavisuals.api.module.ColorSetting bg = new net.developer.chromavisuals.api.module.ColorSetting(
                    "Background", "", ModConfig.menuBgR, ModConfig.menuBgG, ModConfig.menuBgB, 255, c -> {
                ModConfig.menuBgR = c.rawR();
                ModConfig.menuBgG = c.rawG();
                ModConfig.menuBgB = c.rawB();
            });
            theme.add(new Widgets.ColorRow("Background", bg, false, tw));
            net.developer.chromavisuals.api.module.ColorSetting fg = new net.developer.chromavisuals.api.module.ColorSetting(
                    "Text", "", ModConfig.menuTextR, ModConfig.menuTextG, ModConfig.menuTextB, 255, c -> {
                ModConfig.menuTextR = c.rawR();
                ModConfig.menuTextG = c.rawG();
                ModConfig.menuTextB = c.rawB();
            });
            theme.add(new Widgets.ColorRow("Text", fg, false, tw));
        }
        rightY = theme.close() + gap;

        Box menu = new Box("Menu interface", rightX, cols == 2 ? rightY : rightY, colW);
        int mw = menu.inner();
        menu.add(new Widgets.SliderRow("Animation speed", 0.5f, 2.0f, 0.1f, "x",
                () -> ModConfig.menuAnimationSpeed, v -> ModConfig.menuAnimationSpeed = v, mw));
        menu.add(new Widgets.SliderRow("Background dimming", 0, 255, 5, "",
                () -> (float) ModConfig.menuBackgroundDim, v -> ModConfig.menuBackgroundDim = Math.round(v), mw));
        menu.add(new Widgets.ModeRow("Menu size", ModConfig.MENU_SIZES, () -> ModConfig.menuSize, v -> {
            ModConfig.menuSize = v;
            this.rebuildWidgets();
        }, mw).tooltip("Compact keeps the menu small even with a large game GUI scale. "
                + "\"Game GUI scale\" follows the game's own setting"));
        menu.add(new Widgets.SliderRow("Window scale", 0.85f, 1.25f, 0.05f, "x",
                () -> ModConfig.menuUiScale, v -> ModConfig.menuUiScale = v, mw)
                .onRelease(this::rebuildWidgets));
        menu.close();
    }

    /** Страница группы: каждая часть в своей панели, настройки видны у включённых частей. */
    private void buildGroupDetail(ModuleGroup group, int w, int y) {
        int cols = w >= 400 ? 2 : 1;
        int gap = 10;
        int colW = (w - gap * (cols - 1)) / cols;
        int[] heights = new int[cols];
        java.util.Arrays.fill(heights, y);
        for (Module part : group.parts()) {
            int c = 0;
            for (int i = 1; i < cols; i++) {
                if (heights[i] < heights[c]) {
                    c = i;
                }
            }
            Box box = new Box(part.name(), c * (colW + gap), heights[c], colW);
            box.add(new Widgets.ToggleRow("Enabled", part.description(), part::isEnabled, v -> {
                part.setEnabled(v);
                ModuleManager.syncGroups();
            }, box.inner()));
            if (part.isEnabled()) {
                for (Setting setting : controls(part)) {
                    if (!setting.isVisible()) {
                        continue;
                    }
                    UiElement row = SettingRows.create(setting, box.inner());
                    if (row == null) {
                        continue;
                    }
                    if (row instanceof TextField field) {
                        this.registerScrollField(field);
                    }
                    box.add(row);
                }
                box.add(new Widgets.KeybindRow("Key", part.keybind(), box.inner())
                        .tooltip("Click, then press a key. Esc, Backspace or right click clears the binding"));
            }
            heights[c] = box.close() + gap;
        }
        int c = 0;
        for (int i = 1; i < cols; i++) {
            if (heights[i] < heights[c]) {
                c = i;
            }
        }
        Box controls = new Box("Controls", c * (colW + gap), heights[c], colW);
        controls.add(new Widgets.KeybindRow("Group key", group.keybind(), controls.inner())
                .tooltip("Turns all parts of this feature on or off"));
        controls.close();
    }

    private List<Setting> controls(Module module) {
        List<Setting> rows = new ArrayList<>();
        for (Setting s : module.settings()) if (s.isVisible()) rows.add(s);
        if (!ModConfig.simpleSettings || searching() || rows.size() <= 3) return rows;
        List<String> first = switch (module.name()) {
            case "Aura" -> List.of("Aura Finish", "Shape", "Radius");
            case "Trails" -> List.of("Style", "Colors", "Length");
            case "Ground Aura" -> List.of("Style", "Color Mode", "Radius");
            case "Ambient Mist" -> List.of("Mist Type", "Colors", "Density");
            case "Optimization" -> List.of("Mode", "Target FPS", "Min Render Distance", "Limit Visual FX", "Skip Heavy Passes");
            case "Motion Art" -> List.of("Companion","Season","Sword Trails");
            case "Neon Studio" -> List.of("Neon Palette", "Halo Style", "Neon Detail");
            default -> List.of("Style", "Mode", "Shape", "Color", "Size", "Speed", "Amount", "Scale");
        };
        rows.sort(java.util.Comparator.comparingInt(s -> {
            int i = first.indexOf(s.name());
            return i < 0 ? Integer.MAX_VALUE : i;
        }));
        return rows.subList(0, 3);
    }

    private void buildModuleDetail(int w) {
        Module module = this.openModule;
        int y = 0;

        ModuleHeader header = new ModuleHeader(this.font, module, w, this::closeModuleView);
        this.scroll.add(header, 0, y);
        y += header.h + 8;
        boolean many = module instanceof ModuleGroup g
                ? g.parts().stream().anyMatch(part -> part.settings().size() > 3) : module.settings().size() > 3;
        if (!searching() && many) {
            String label = ModConfig.simpleSettings ? "Show all settings" : "Show essentials";
            Widgets.Button switcher = new Widgets.Button(label, Widgets.Button.NEUTRAL, () -> {
                ModConfig.simpleSettings = !ModConfig.simpleSettings;
                this.rebuildContent();
            });
            this.scroll.add(switcher.size(w,22),0,y);
            y += 30;
        }

        if (module instanceof ModuleGroup group) {
            List<Module> previewed = VisualPreview.supported(group.parts());
            if (!previewed.isEmpty()) {
                this.scroll.add(new VisualPreview(previewed, w, () -> this.minecraft.setScreen(this)), 0, y);
                y += VisualPreview.H + 10;
            }
            this.buildGroupDetail(group, w, y);
            return;
        }

        if (VisualPreview.supports(module)) {
            // живое превью: модель в меню или просмотр в мире (переключатель на самой панели)
            this.scroll.add(new VisualPreview(List.of(module), w, () -> this.minecraft.setScreen(this)), 0, y);
            y += VisualPreview.H + 10;
        }

        int cols = w >= 400 ? 2 : 1;
        int gap = 10;
        int colW = (w - gap * (cols - 1)) / cols;

        // строки создаём заранее, чтобы разложить их по двум панелям поровну по высоте
        List<UiElement> rows = new ArrayList<>();
        int total = 0;
        for (Setting setting : controls(module)) {
            if (!setting.isVisible()) {
                continue;
            }
            UiElement row = SettingRows.create(setting, colW - 16);
            if (row == null) {
                continue;
            }
            if (row instanceof TextField field) {
                this.registerScrollField(field);
            }
            rows.add(row);
            total += row.h + 2;
        }

        if (module instanceof net.developer.chromavisuals.module.effects.OptimizationModule opt) {
            UiElement info = new Widgets.TextBlock(this.font, opt.summary(), colW - 16, UiTheme.TEXT_DIM);
            rows.add(0, info);
            total += info.h + 2;
            var studio = net.developer.chromavisuals.module.visuals.NeonStudioModule.get();
            UiElement open = new Widgets.Button("Neon Studio", Widgets.Button.PRIMARY,
                    () -> this.openModuleView(studio)).size(colW - 16, 24);
            rows.add(0, open);
            total += open.h + 2;
        }

        if (module instanceof net.developer.chromavisuals.module.visuals.CustomSwordsModule swords) {
            // выбор меча картинками на отдельном экране
            UiElement open = new Widgets.Button("Open sword picker", Widgets.Button.PRIMARY,
                    () -> this.minecraft.setScreen(new SwordPickerScreen(this, swords)))
                    .size(colW - 16, 24)
                    .tooltip("Pick the shape and colors by looking at them, also separately for diamond and netherite");
            rows.add(0, open);
            total += open.h + 2;
        }

        if (module instanceof net.developer.chromavisuals.module.qol.ModBrowserModule) {
            UiElement open = new Widgets.Button("Open mod browser", Widgets.Button.PRIMARY,
                    () -> this.minecraft.setScreen(new ModBrowserScreen(this)))
                    .size(colW - 16, 24)
                    .tooltip("Search Modrinth for mods, resource packs and shaders. Packs turn on at once, mods need a quick restart");
            rows.add(0, open);
            total += open.h + 2;
        }

        if (module instanceof CustomCrosshairModule crosshair) {
            // слева живое превью прицела, справа все настройки, чтобы видеть изменения сразу
            CrosshairPreview preview = new CrosshairPreview(crosshair, this.scroll, colW);
            this.scroll.add(preview, 0, y);
            if (cols == 1) {
                y += CrosshairPreview.BOX_H + gap;
            }
            int sx = cols == 2 ? colW + gap : 0;
            Box box = new Box("Settings", sx, y, colW);
            for (UiElement row : rows) {
                box.add(row);
            }
            int bottom = box.close();
            Box controls = new Box("Controls", sx, bottom + gap, colW);
            controls.add(new Widgets.KeybindRow("Feature key", module.keybind(), controls.inner())
                    .tooltip("Click, then press a key. Esc, Backspace or right click clears the binding"));
            bottom = controls.close();
            if (cols == 2) {
                preview.column(bottom - y);
            }
            this.scroll.extendTo(Math.max(bottom, y + CrosshairPreview.BOX_H));
            return;
        }

        Box left = new Box("Settings", 0, y, colW);
        Box right = cols == 2 && rows.size() > 1 ? new Box("More", colW + gap, y, colW) : null;
        int used = 0;
        for (UiElement row : rows) {
            boolean toRight = right != null && used + row.h / 2 > total / 2;
            (toRight ? right : left).add(row);
            used += row.h + 2;
        }
        if (rows.isEmpty()) {
            left.add(new Widgets.TextBlock(this.font, "This feature has no extra settings.", left.inner(), UiTheme.TEXT_FAINT));
        }
        int leftBottom = left.close();
        int rightBottom = right != null ? right.close() : leftBottom;

        boolean underRight = right != null && rightBottom < leftBottom;
        Box controls = new Box("Controls", underRight ? colW + gap : 0, (underRight ? rightBottom : leftBottom) + gap,
                right != null ? colW : w);
        controls.add(new Widgets.KeybindRow("Feature key", module.keybind(), controls.inner())
                .tooltip("Click, then press a key. Esc, Backspace or right click clears the binding"));
        controls.close();
    }

    @Override
    protected void drawChrome(GuiGraphicsExtractor g, int mouseX, int mouseY, float dt) {
        Font font = this.font;
        Minecraft mc = Minecraft.getInstance();

        // заголовок: логотип, название и строка версии
        int lx = this.winX + 12;
        int ly = this.winY + (HEADER_H - 18) / 2;
        g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, LOGO, lx, ly, 0f, 0f, 18, 18, 64, 64, 64, 64, UiTheme.withAlpha(0xFFFFFFFF, UiTheme.fade));
        int tx = lx + 24;
        int ty = this.winY + (HEADER_H - font.lineHeight) / 2 + 1;
        UiTheme.textBold(g, font, "ChromaVisuals", tx, ty, UiTheme.TEXT);
        String sub = "  \u2022  v" + VERSION + " [beta] - Minecraft 26.1.2";
        int subX = tx + UiTheme.widthBold(font, "ChromaVisuals");
        int subMax = (this.search != null ? this.search.x : this.winX + this.winW) - 10 - subX;
        UiTheme.textFit(g, font, sub, subX, ty, subMax, UiTheme.TEXT_FAINT);

        UiTheme.fill(g, this.winX + 1, this.winY + HEADER_H, this.winX + this.winW - 1, this.winY + HEADER_H + 1, 0x1AFFFFFF);

        // боковая панель
        int sideBottom = this.winY + this.winH - STATUS_H;
        UiTheme.fill(g, this.winX + 1, this.winY + HEADER_H + 1, this.winX + this.sideW, sideBottom, 0x40080910);
        UiTheme.fill(g, this.winX + this.sideW, this.winY + HEADER_H + 1, this.winX + this.sideW + 1, sideBottom, 0x14FFFFFF);

        // плавная подсветка выбранной вкладки
        int position = Math.max(0, this.categories.indexOf(this.currentTab()));
        float target = this.tabTop + position * this.tabH;
        if (Float.isNaN(this.indicatorY)) {
            this.indicatorY = target;
        }
        this.indicatorY = UiTheme.approach(this.indicatorY, target, dt, 18f);
        if (!this.searching()) {
            int iy = Math.round(this.indicatorY);
            int ih = this.tabH - 2;
            UiTheme.rrect(g, this.winX + 8, iy, this.sideW - 16, ih, 6, 0xFF1D1F30);
            UiTheme.rrectBorder(g, this.winX + 8, iy, this.sideW - 16, ih, 6, UiTheme.BORDER);
            UiTheme.rrect(g, this.winX + 8, iy + 3, 3, ih - 6, 1, UiTheme.accent());
        }

        // сведения внизу боковой панели
        String user = mc.getUser() != null ? mc.getUser().getName() : "Player";
        if (net.developer.chromavisuals.module.overview.StreamerModeModule.hideName()) {
            user = net.developer.chromavisuals.module.overview.StreamerModeModule.fakeName();
        }
        int infoY = this.winY + this.winH - STATUS_H - 30 - 3 * 11 - 6;
        UiTheme.textFit(g, font, "User: " + user, this.winX + 12, infoY, this.sideW - 20, UiTheme.TEXT_FAINT);
        UiTheme.textFit(g, font, "Version: " + VERSION, this.winX + 12, infoY + 11, this.sideW - 20, UiTheme.TEXT_FAINT);
        UiTheme.textFit(g, font, net.developer.chromavisuals.Translations.ui("Enabled") + ": " + ModuleManager.enabled().size() + " " + net.developer.chromavisuals.Translations.ui("features"), this.winX + 12, infoY + 22,
                this.sideW - 20, UiTheme.TEXT_FAINT);

        // строка состояния
        int sy = this.winY + this.winH - STATUS_H;
        UiTheme.fill(g, this.winX + 1, sy, this.winX + this.winW - 1, sy + 1, 0x1AFFFFFF);
        String ping = "-";
        if (mc.getConnection() != null && mc.player != null) {
            var info = mc.getConnection().getPlayerInfo(mc.player.getUUID());
            if (info != null) {
                ping = info.getLatency() + "ms";
            }
        }
        String where = this.searching() ? net.developer.chromavisuals.Translations.ui("Search") : this.openModule != null ? this.openModule.name() : net.developer.chromavisuals.Translations.ui(this.currentTab().displayName());
        String status = net.developer.chromavisuals.Translations.ui("Status") + ": " + net.developer.chromavisuals.Translations.ui("Ready") + "  \u2022  FPS: " + mc.getFps() + "  \u2022  " + net.developer.chromavisuals.Translations.ui("Ping") + ": " + ping
                + "  \u2022  " + net.developer.chromavisuals.Translations.ui("Enabled") + ": " + ModuleManager.enabled().size() + "  \u2022  " + net.developer.chromavisuals.Translations.ui("Page") + ": " + where;
        UiTheme.textFit(g, font, status, this.winX + 12, sy + (STATUS_H - font.lineHeight) / 2 + 1, this.winW - 24, UiTheme.TEXT_FAINT);
    }

    @Override
    protected void drawOverlay(GuiGraphicsExtractor g, int mouseX, int mouseY, float dt) {
        // Иконка поиска рисуется поверх поля ввода
        if (this.search != null) {
            Widgets.drawIcon(g, Widgets.Icon.SEARCH, this.search.x + this.search.w - 14, this.search.y + 10,
                    this.search.isFocused() ? UiTheme.accentLight() : UiTheme.TEXT_FAINT);
        }
    }

    @Override
    protected void onEscape() {
        if (this.openModule != null && !this.searching()) {
            this.closeModuleView();
        } else if (this.searching()) {
            this.search.setValue("");
            this.searchText = "";
            this.scroll.resetScroll();
            this.rebuildContent();
        } else {
            this.onClose();
        }
    }

    private final class TabItem extends UiElement {
        private final int index;

        private TabItem(int index) {
            this.index = index;
        }

        @Override
        public void render(GuiGraphicsExtractor g, Font font, float dt) {
            Category category = MyModMenuScreen.this.categories.get(this.index);
            boolean selected = !MyModMenuScreen.this.searching() && MyModMenuScreen.this.currentTab() == category;

            if (this.hoverAnim > 0.01f && !selected) {
                UiTheme.rrect(g, this.x, this.y, this.w, this.h, 6, UiTheme.withAlpha(0xFFFFFFFF, 0.05f * this.hoverAnim));
            }

            int color = selected ? UiTheme.TEXT : UiTheme.lerpColor(UiTheme.TEXT_DIM, UiTheme.TEXT, this.hoverAnim);
            int ty = this.y + (this.h - font.lineHeight) / 2 + 1;

            int enabled = category == Category.ACTIVE ? ModuleManager.enabled().size()
                    : category == Category.FAVORITES ? ModConfig.favorites.size() : 0;
            if (category != Category.ACTIVE && category != Category.SETTINGS && category != Category.STUDIO && category != Category.FAVORITES) {
                for (Module module : ModuleManager.byTab(category)) {
                    if (module.isEnabled()) {
                        enabled++;
                    }
                }
            }

            int badgeW = 0;
            if (enabled > 0) {
                String n = Integer.toString(enabled);
                badgeW = ModFont.width(font, n) + 8;
                int bx = this.x + this.w - badgeW - 4;
                int bh = Math.min(13, this.h - 2);
                boolean strong = category == Category.ACTIVE;
                UiTheme.rrect(g, bx, this.y + (this.h - bh) / 2, badgeW, bh, bh / 2,
                        UiTheme.withAlpha(UiTheme.accent(), strong ? 0.85f : 0.28f));
                UiTheme.textCentered(g, font, n, bx + badgeW / 2, ty, strong ? 0xFFFFFFFF : UiTheme.accentLight());
            }

            int dot = category == Category.STUDIO ? 0xFF53F3D0 : DOTS[Math.floorMod(this.index - 1, DOTS.length)];
            UiTheme.rrect(g, this.x + 8, this.y + this.h / 2 - 2, 4, 4, 2, dot);
            int iconColor = selected ? UiTheme.accentLight() : color;
            int lift=Math.round(this.hoverAnim*(float)Math.sin(System.nanoTime()/1.6e8));
            Widgets.drawCategoryIcon(g, category, this.x + 24, this.y + this.h / 2-lift, iconColor);
            UiTheme.textFit(g, font, net.developer.chromavisuals.Translations.ui(category.displayName()), this.x + 36, ty, this.w - 40 - badgeW, color);
        }

        @Override
        public boolean mouseClicked(double mx, double my, int button) {
            if (button != 0) {
                return false;
            }

            playClick();
            MyModMenuScreen.this.selectTab(this.index);
            return true;
        }
    }

    /** Шапка страницы функции: "назад", название, раздел, клавиша, описание и главный переключатель. */
    private static final class ModuleHeader extends UiElement {
        private final Module module;
        private final Runnable onBack;
        private float anim = -1f;
        private float backHover;
        private final List<String> lines;
        private int helpFrom = Integer.MAX_VALUE;

        private ModuleHeader(Font font, Module module, int width, Runnable onBack) {
            this.module = module;
            this.onBack = onBack;
            this.lines = new java.util.ArrayList<>(UiTheme.wrap(font, module.description(), width - 24, 3));
            // подробное объяснение для новичков, если оно есть
            String help = net.developer.chromavisuals.Translations.help(module.name());
            if (help != null) {
                this.helpFrom = this.lines.size();
                this.lines.addAll(UiTheme.wrap(font, help, width - 24, 6));
            }
            this.size(width, 30 + Math.max(1, this.lines.size()) * (font.lineHeight + 1) + 6 + (this.helpFrom < this.lines.size() ? 3 : 0));
        }

        private boolean overBack(double mx, double my) {
            return mx >= this.x + 4 && mx < this.x + 28 && my >= this.y + 4 && my < this.y + 28;
        }

        private boolean overSwitch(double mx, double my) {
            return mx >= this.x + this.w - 100 && my >= this.y && my < this.y + 32;
        }

        @Override
        public void render(GuiGraphicsExtractor g, Font font, float dt) {
            boolean on = this.module.isEnabled();

            if (this.anim < 0f) {
                this.anim = on ? 1f : 0f;
            }

            this.anim = UiTheme.approach(this.anim, on ? 1f : 0f, dt, 14f);
            this.backHover = UiTheme.approach(this.backHover, this.hovered && this.overBack(this.mouseX, this.mouseY) ? 1f : 0f, dt, 18f);

            UiTheme.rrect(g, this.x, this.y, this.w, this.h, 8, UiTheme.PANEL);
            UiTheme.rrectBorder(g, this.x, this.y, this.w, this.h, 8,
                    UiTheme.lerpColor(UiTheme.BORDER, UiTheme.withAlpha(UiTheme.accent(), 0.8f), this.anim));

            // Кнопка "назад"
            UiTheme.rrect(g, this.x + 6, this.y + 6, 20, 20, 5,
                    UiTheme.lerpColor(UiTheme.withAlpha(0xFFFFFFFF, 0.05f), UiTheme.accent(), this.backHover * 0.8f));
            Widgets.drawIcon(g, Widgets.Icon.BACK, this.x + 16, this.y + 16,
                    UiTheme.lerpColor(UiTheme.TEXT_DIM, 0xFFFFFFFF, this.backHover));

            int textX = this.x + 34;
            int maxTitle = this.w - 34 - 64;
            UiTheme.textBold(g, font, UiTheme.fit(font, this.module.name(), maxTitle), textX, this.y + 7, UiTheme.TEXT);

            String sub = net.developer.chromavisuals.Translations.ui(this.module.category().displayName());
            sub+=ChromaEngine.cost(this.module);
            if (this.module.keybind().isBound()) {
                sub += "  ·  " + net.developer.chromavisuals.Translations.ui("key") + " "
                        + Widgets.KeybindRow.keyName(this.module.keybind().key());
            }
            UiTheme.textFit(g, font, sub, textX, this.y + 18, maxTitle, UiTheme.accentLight());

            int ly = this.y + 31;
            for (int i = 0; i < this.lines.size(); i++) {
                if (i == this.helpFrom) {
                    ly += 3;
                }
                UiTheme.text(g, font, this.lines.get(i), this.x + 10, ly, i >= this.helpFrom ? UiTheme.TEXT_FAINT : UiTheme.TEXT_DIM);
                ly += font.lineHeight + 1;
            }

            Widgets.drawSwitch(g, this.x + this.w - 10 - 28, this.y + 10, 28, 14, this.anim);
        }

        @Override
        public boolean mouseClicked(double mx, double my, int button) {
            if (button == 0 && this.overBack(mx, my)) {
                playClick();
                this.onBack.run();
                return true;
            }

            if (button == 0 && this.overSwitch(mx, my)) {
                playClick();
                this.module.toggle();
                return true;
            }

            return false;
        }
    }
}
