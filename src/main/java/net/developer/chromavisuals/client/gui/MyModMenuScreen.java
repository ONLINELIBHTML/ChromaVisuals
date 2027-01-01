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
import net.developer.chromavisuals.client.gui.components.Dropdown;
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
    private static final int SETTINGS_PAGE_SIZE = 40;
    private int settingsPage;
    private int listingOffset;
    private FeatureSearch.Scope searchScope = FeatureSearch.Scope.ALL;
    private ModuleManager.SettingMatch focusedSetting;
    private TextField search;
    private Widgets.Button languageButton;

    private int sideW;
    private boolean compactNavigation;
    private static final int NAV_H = 30;
    private final int[] tabBadges = new int[ALL_CATEGORIES.length];
    private int enabledCount;
    private long badgeSampleAt;
    private int tabTop;
    private int tabH;
    private long visibilitySignature;
    private int activeSignature = -1;

    private static final net.minecraft.resources.Identifier LOGO =
            net.minecraft.resources.Identifier.fromNamespaceAndPath("chromavisuals", "textures/gui/logo.png");

    public MyModMenuScreen() {
        super("ChromaVisuals - Control Center");
    }

    private static final int STATUS_H = 18;
    private static final int JOURNAL_W = 74;
    private static final int FRIENDS_W = 64;
    private static final int FOOTER_ACTION_GAP = 4;
    private static final int FOOTER_H = 43;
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

        // All categories remain reachable even on 240x180 menu windows.
        int available = this.winH - HEADER_H - 16 - STATUS_H - FOOTER_H;
        this.compactNavigation = this.winW < 470 || available < this.categories.size() * 17;
        int longest = 0;
        for (Category c : this.categories) {
            longest = Math.max(longest, ModFont.width(this.font,
                    net.developer.chromavisuals.Translations.ui(c.displayName())));
        }
        this.sideW = this.compactNavigation ? 0
                : Math.max(120, Math.min(this.winW * 3 / 10, longest + 60));

        int closeSize = 20;
        int top = this.winY + (HEADER_H - closeSize) / 2;
        this.addFixed(new Widgets.IconButton(Widgets.Icon.CLOSE, true, this::onClose),
                this.winX + this.winW - 10 - closeSize, top, closeSize, closeSize);

        int langW = 30;
        int langX = this.winX + this.winW - 10 - closeSize - 6 - langW;
        this.languageButton = new Widgets.Button(languageLabel(), Widgets.Button.NEUTRAL, () -> {
            ModConfig.descriptionsRussian = !ModConfig.descriptionsRussian;
            this.languageButton.setLabel(languageLabel());
            requestRebuild();
        });
        this.languageButton.tooltip(tr("Язык интерфейса: EN / RU", "Interface language: EN / RU"));
        this.addFixed(this.languageButton, langX, top, langW, closeSize);

        int searchW = Math.max(86, Math.min(218, (langX - 8 - this.winX) / 3));
        int searchX = langX - 8 - searchW;
        this.search = new TextField(tr("Поиск…", "Search…"))
                .maxLength(40)
                .onChange(text -> {
                    this.searchText = text;
                    this.settingsPage = 0;
                    this.listingOffset = 0;
                    this.openModule = null;
                    this.focusedSetting = null;
                    if (text.trim().isEmpty()) this.searchScope = FeatureSearch.Scope.ALL;
                    this.scroll.resetScroll();
                    this.rebuildContent();
                });
        this.addField(this.search, searchX, top, searchW - 21, closeSize);
        this.search.setValue(this.searchText);
        this.addFixed(new SearchAction(), searchX + searchW - 20, top, 20, closeSize);

        this.tabTop = this.winY + HEADER_H + 8;
        if (this.compactNavigation) {
            int navW = this.winW - 24;
            int quick = Math.min(72, navW / 4);
            int pickerW = navW - quick * 2 - 8;
            this.addFixed(new CategoryPicker(), this.winX + 12, this.tabTop, pickerW, 22);
            this.addFixed(new QuickTab(Category.STUDIO), this.winX + 16 + pickerW, this.tabTop, quick, 22);
            this.addFixed(new QuickTab(Category.FAVORITES), this.winX + 20 + pickerW + quick, this.tabTop, quick, 22);
        } else {
            this.tabH = Math.min(23, available / this.categories.size());
            for (int i = 0; i < this.categories.size(); i++) {
                this.addFixed(new TabItem(i), this.winX + 8, this.tabTop + i * this.tabH, this.sideW - 16, this.tabH - 2);
            }
            this.addFixed(new Widgets.Button(tr("ЗАКРЫТЬ", "CLOSE MENU"), Widgets.Button.DANGER, this::onClose),
                    this.winX + 10, this.winY + this.winH - STATUS_H - 30, this.sideW - 20, 20);
        }
        // Always visible. An unconnected player starts locally; existing Social users keep the cloud landing page.
        int journalX = this.winX + this.winW - JOURNAL_W - 5;
        int footerY = this.winY + this.winH - STATUS_H + 1;
        this.addFixed(new Widgets.Button(tr("Друзья", "Friends"), Widgets.Button.PRIMARY,
                () -> Minecraft.getInstance().setScreen(FriendsWindowScreen.defaultView(this)))
                        .tooltip(tr("Ники из TAB или облачный чат с друзьями", "Local TAB nicknames or cloud chat with friends")),
                journalX - FOOTER_ACTION_GAP - FRIENDS_W, footerY, FRIENDS_W, STATUS_H - 2);
        this.addFixed(new Widgets.Button(tr("Изменения", "Changelog"), Widgets.Button.NEUTRAL,
                () -> Minecraft.getInstance().setScreen(new net.developer.chromavisuals.client.gui.changelog.ChangelogScreen(this))),
                journalX, footerY, JOURNAL_W, STATUS_H - 2);
        this.refreshBadges();
        this.rebuildContent();
    }

    private static String tr(String ru, String en) {
        return ModConfig.descriptionsRussian ? ru : en;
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
        if (position < 0 || position >= this.categories.size()) return;
        revealContent();
        ModConfig.currentTab = this.categories.get(position).ordinal();
        this.openModule = null;
        this.focusedSetting = null;
        this.searchScope = FeatureSearch.Scope.ALL;
        this.settingsPage = this.listingOffset = 0;
        this.searchText = "";
        this.search.setValue("");
        this.scroll.resetScroll();
        this.rebuildContent();
    }

    private void openModuleView(Module module) {
        this.openModuleView(module, null);
    }

    private void openModuleView(Module module, ModuleManager.SettingMatch match) {
        revealContent();
        if (this.openModule == null) this.listingOffset = this.scroll.visibleOffset();
        this.focusedSetting = match;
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
        this.focusedSetting = null;
        this.rebuildContent();
        this.scroll.restoreOffset(this.listingOffset);
    }

    private void rebuildContent() {
        this.clearScrolledElements();

        int x0 = this.winX + this.sideW + 12;
        int y0 = this.winY + HEADER_H + 8 + (this.compactNavigation ? NAV_H : 0);
        int w0 = this.winW - this.sideW - 12 - 18;
        int h0 = this.winH - HEADER_H - 14 - STATUS_H - (this.compactNavigation ? NAV_H : 0);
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
        if (this.openModule != null) return -1;
        boolean activeScope = this.searching() && this.searchScope == FeatureSearch.Scope.ENABLED;
        boolean pinnedScope = this.searching() && this.searchScope == FeatureSearch.Scope.PINNED;
        // Opening this menu can interrupt a measured run *after* widgets are built.
        // Invalidate Studio once on that state change so the retry and result appear.
        if (!this.searching() && this.currentTab() == Category.STUDIO) {
            var meter = ChromaEngine.meter;
            return meter.running() ? 1 : meter.complete() ? 2 : meter.result().isEmpty() ? 0 : 3;
        }
        if (activeScope || !this.searching() && this.currentTab() == Category.ACTIVE) {
            int hash = 1;
            for (Module module : ModuleManager.all()) {
                if (!module.isHidden() && module.menuGroup() == null && module.isEnabled())
                    hash = hash * 31 + module.name().hashCode();
            }
            return hash;
        }
        if (pinnedScope || !this.searching() && this.currentTab() == Category.FAVORITES) return ModConfig.favorites.hashCode();
        return -1;
    }

    private void refreshBadges() {
        java.util.Arrays.fill(this.tabBadges, 0);
        this.enabledCount = 0;
        for (Module module : ModuleManager.all()) {
            if (!module.isHidden() && module.menuGroup() == null && module.isEnabled()) {
                this.enabledCount++;
                this.tabBadges[module.category().tab().ordinal()]++;
            }
        }
        this.tabBadges[Category.ACTIVE.ordinal()] = this.enabledCount;
        this.tabBadges[Category.FAVORITES.ordinal()] = ModConfig.favorites.size();
        this.badgeSampleAt = System.nanoTime();
    }

    @Override
    protected void frameUpdate() {
        ModuleManager.syncGroups();
        if (System.nanoTime() - this.badgeSampleAt >= 250_000_000L) this.refreshBadges();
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
        tools.add(new Widgets.TextBlock(this.font,(ru?"При открытии панели: ":"Panel snapshot: ")+ChromaEngine.stats(),width,UiTheme.TEXT_DIM));
        if (!result.isEmpty()) {
            String text = ru && !ChromaEngine.meter.complete() ? "Замер прерван; попробуй ещё раз" : result;
            tools.add(new Widgets.TextBlock(this.font,(ru?"Последний замер: ":"Last run: ")+text,width,UiTheme.TEXT_DIM));
            if (!ChromaEngine.benchmarkReport().isEmpty()) {
                tools.add(new Widgets.Button(ru?"Скопировать результат и настройки":"Copy result and settings",Widgets.Button.NEUTRAL,
                        () -> Minecraft.getInstance().keyboardHandler.setClipboard(ChromaEngine.benchmarkReport())).size(width,23));
            }
        }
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
                        tr("Пока нет избранного. Нажмите звезду на любой карточке.", "No favorites yet. Press the star on any feature card."),
                        w, UiTheme.TEXT_FAINT), y);
                return;
            }
            Box pins = new Box(tr("Избранное", "Favorites") + "  ·  " + favs.size(), 0, y, w);
            for (Module module : favs) pins.add(new Widgets.ModuleCard(module, pins.inner(), () -> this.openModuleView(module), null));
            pins.close();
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
        FeatureSearch.Results found = FeatureSearch.find(this.searchText, this.searchScope);
        List<Module> results = found.modules();
        List<ModuleManager.SettingMatch> settingResults = found.settings();

        int y = this.put(new SearchFilterBar(w, results.size(), settingResults.size()), 0) + 3;
        if (results.isEmpty() && settingResults.isEmpty()) {
            this.put(new Widgets.TextBlock(this.font,
                    tr("Нет совпадений. Попробуйте другой запрос или фильтр.",
                            "No matches. Try another query or filter."),
                    w, UiTheme.TEXT_FAINT), y);
            return;
        }

        // More specific queries can edit a setting immediately from the top of results.
        boolean settingsFirst = this.searchScope == FeatureSearch.Scope.SETTINGS
                || !results.isEmpty() && this.searchText.trim().contains(" ");
        if (settingsFirst) y = this.searchSettings(settingResults, w, y);

        if (!results.isEmpty()) {
            y = this.section(tr("ФУНКЦИИ", "FEATURES"), w, y);
            for (Category category : Category.TABS) {
                List<Module> group = new ArrayList<>();
                for (Module module : results) if (module.category().tab() == category) group.add(module);
                if (!group.isEmpty()) y = this.panels(chunk(category.displayName(), group), w, y);
            }
        }
        if (!settingsFirst) this.searchSettings(settingResults, w, y);
    }

    private int searchSettings(List<ModuleManager.SettingMatch> matches, int w, int y) {
        if (matches.isEmpty()) return y;
        int lastPage = (matches.size() - 1) / SETTINGS_PAGE_SIZE;
        this.settingsPage = Math.clamp(this.settingsPage, 0, lastPage);
        int first = this.settingsPage * SETTINGS_PAGE_SIZE;
        int end = Math.min(first + SETTINGS_PAGE_SIZE, matches.size());
        int anchor = y;
        String range = lastPage == 0 ? String.valueOf(end)
                : (first + 1) + "–" + end + " / " + matches.size();
        y = this.section(tr("НАСТРОЙКИ", "SETTINGS") + "  " + range, w, y);
        // Fixed-size pages keep widget counts bounded even for very broad searches.
        if (lastPage > 0) y = this.pageControls(w, y, anchor, lastPage);
        for (int i = first; i < end; i++) {
            SettingResult row = new SettingResult(matches.get(i), w);
            this.scroll.add(row, 0, y);
            y += row.h + 4;
        }
        if (lastPage > 0) y = this.pageControls(w, y, anchor, lastPage);
        return y + 4;
    }

    private int pageControls(int w, int y, int anchor, int lastPage) {
        int gap = 6, left = (w - gap) / 2;
        if (this.settingsPage > 0) {
            var prev = new Widgets.Button(tr("Назад", "Previous"), Widgets.Button.NEUTRAL,
                    () -> this.changeSettingsPage(-1, anchor));
            this.scroll.add(prev.size(left, 21), 0, y);
        }
        if (this.settingsPage < lastPage) {
            var next = new Widgets.Button(tr("Далее", "Next"), Widgets.Button.NEUTRAL,
                    () -> this.changeSettingsPage(1, anchor));
            this.scroll.add(next.size(w - gap - left, 21), left + gap, y);
        }
        return y + 25;
    }

    private void changeSettingsPage(int delta, int anchor) {
        this.settingsPage += delta;
        this.rebuildContent();
        this.scroll.restoreOffset(anchor);
    }

    private final class SearchFilterBar extends UiElement {
        private final int moduleCount, settingCount;

        SearchFilterBar(int width, int moduleCount, int settingCount) {
            this.moduleCount = moduleCount;
            this.settingCount = settingCount;
            this.size(width, 41);
        }

        private int indexAt(double mx) {
            return Math.max(0, Math.min(3, (int) ((mx - this.x) * 4 / this.w)));
        }

        @Override
        public void render(GuiGraphicsExtractor g, Font font, float dt) {
            UiTheme.textFit(g, font, tr("Результаты: ", "Results: ") + moduleCount + tr(" функций · ", " features · ")
                    + settingCount + tr(" настроек", " settings"), this.x + 2, this.y + 2, this.w - 4, UiTheme.TEXT_DIM);
            String[] labels = {tr("Все", "All"), tr("Вкл.", "On"), tr("Избр.", "Pinned"), tr("Настр.", "Settings")};
            for (int i = 0; i < 4; i++) {
                int sx = this.x + this.w * i / 4;
                int sw = this.x + this.w * (i + 1) / 4 - sx - 3;
                boolean active = searchScope.ordinal() == i;
                boolean hover = this.hovered && this.mouseY >= this.y + 16 && indexAt(this.mouseX) == i;
                UiTheme.rrect(g, sx, this.y + 16, sw, 23, 5, active
                        ? UiTheme.lerpColor(UiTheme.CARD, UiTheme.accent(), 0.28f)
                        : hover ? UiTheme.CARD_HOVER : UiTheme.CARD);
                UiTheme.rrectBorder(g, sx, this.y + 16, sw, 23, 5, active ? UiTheme.accentLight() : UiTheme.BORDER);
                UiTheme.textFit(g, font, (active ? "> " : "") + labels[i], sx + 5, this.y + 23, sw - 10,
                        active ? UiTheme.TEXT : UiTheme.TEXT_DIM);
            }
        }

        @Override
        public boolean mouseClicked(double mx, double my, int button) {
            if (button != 0 || my < this.y + 16 || my >= this.y + 39) return false;
            FeatureSearch.Scope selected = FeatureSearch.Scope.values()[indexAt(mx)];
            if (selected != searchScope) {
                playClick();
                searchScope = selected;
                settingsPage = listingOffset = 0;
                scroll.resetScroll();
                rebuildContent();
            }
            return true;
        }
    }

    /** Open the exact matched setting, with the original search intact for Back. */
    private final class SettingResult extends UiElement {
        private final ModuleManager.SettingMatch match;

        private SettingResult(ModuleManager.SettingMatch match, int width) {
            this.match = match;
            this.size(width, 33);
            this.tooltip(match.setting().description());
        }

        @Override
        public void render(GuiGraphicsExtractor g, Font font, float dt) {
            int fill = UiTheme.lerpColor(UiTheme.CARD, UiTheme.CARD_HOVER, this.hoverAnim);
            UiTheme.rrect(g, this.x, this.y, this.w, this.h, 6, fill);
            UiTheme.rrectBorder(g, this.x, this.y, this.w, this.h, 6,
                    UiTheme.lerpColor(UiTheme.BORDER, UiTheme.accentLight(), this.hoverAnim * 0.6f));
            Widgets.drawIcon(g, Widgets.Icon.SLIDERS, this.x + this.w - 12, this.y + this.h / 2, UiTheme.TEXT_DIM);
            String title = net.developer.chromavisuals.Translations.ui(this.match.setting().name());
            UiTheme.textFit(g, font, title, this.x + 10, this.y + 5, this.w - 34, UiTheme.TEXT);
            UiTheme.textFit(g, font, this.match.module().name() + "  ·  " + net.developer.chromavisuals.Translations.ui(
                    this.match.module().category().tab().displayName()),
                    this.x + 10, this.y + 19, this.w - 34, UiTheme.TEXT_FAINT);
        }

        @Override
        public boolean mouseClicked(double mx, double my, int button) {
            if (button != 0) return false;
            playClick();
            MyModMenuScreen.this.openModuleView(this.match.module(), this.match);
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
                    if (!setting.isVisible() || this.focusedSetting != null && this.focusedSetting.setting() == setting) {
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
        if (this.focusedSetting != null) {
            Box found = new Box(tr("Найденная настройка", "Matched setting") + " · " + this.focusedSetting.module().name(), 0, y, w);
            Setting setting = this.focusedSetting.setting();
            UiElement row = setting.isVisible() ? SettingRows.create(setting, found.inner()) : null;
            if (row != null) {
                if (row instanceof TextField field) this.registerScrollField(field);
                found.add(row);
            } else {
                found.add(new Widgets.TextBlock(this.font, tr("Недоступна в текущем режиме.",
                        "Unavailable in the current mode."), found.inner(), UiTheme.TEXT_DIM));
            }
            y = found.close() + 8;
        }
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
            if (!setting.isVisible() || this.focusedSetting != null && this.focusedSetting.setting() == setting) {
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

        if (module instanceof net.developer.chromavisuals.module.hud.FriendsHudModule) {
            UiElement social = new Widgets.Button("Cloud chat", Widgets.Button.PRIMARY,
                    () -> this.minecraft.setScreen(new SocialScreen(this))).size(colW - 16, 24);
            UiElement open = new Widgets.Button("Nicknames · TAB", Widgets.Button.NEUTRAL,
                    () -> this.minecraft.setScreen(new FriendsScreen(this))).size(colW - 16, 24);
            rows.add(0, open);
            rows.add(0, social);
            total += open.h + social.h + 4;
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

        // Stable header: no logo/title/search overlap in compact mode.
        int lx = this.winX + 10;
        int ly = this.winY + (HEADER_H - 18) / 2;
        g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, LOGO, lx, ly, 0f, 0f, 18, 18, 64, 64, 64, 64, UiTheme.withAlpha(0xFFFFFFFF, UiTheme.fade));
        int tx = lx + 23;
        int ty = this.winY + (HEADER_H - font.lineHeight) / 2 + 1;
        int room = Math.max(0, this.search.x - tx - 7);
        String title = room >= UiTheme.widthBold(font, "ChromaVisuals") ? "ChromaVisuals" : "Chroma";
        UiTheme.textBold(g, font, UiTheme.fit(font, title, room), tx, ty, UiTheme.TEXT);
        int subX = tx + UiTheme.widthBold(font, title) + 8;
        int subRoom = this.search.x - subX - 8;
        if (subRoom >= 55) UiTheme.textFit(g, font, "v" + VERSION, subX, ty, subRoom, UiTheme.TEXT_FAINT);

        UiTheme.fill(g, this.winX + 1, this.winY + HEADER_H, this.winX + this.winW - 1, this.winY + HEADER_H + 1, 0x1AFFFFFF);
        if (!this.compactNavigation) {
            int sideBottom = this.winY + this.winH - STATUS_H;
            UiTheme.fill(g, this.winX + 1, this.winY + HEADER_H + 1, this.winX + this.sideW, sideBottom, 0x30080910);
            UiTheme.fill(g, this.winX + this.sideW, this.winY + HEADER_H + 1, this.winX + this.sideW + 1, sideBottom, 0x14FFFFFF);
            String user = mc.getUser() != null ? mc.getUser().getName() : "Player";
            if (net.developer.chromavisuals.module.overview.StreamerModeModule.hideName())
                user = net.developer.chromavisuals.module.overview.StreamerModeModule.fakeName();
            UiTheme.textFit(g, font, user, this.winX + 12, sideBottom - 42, this.sideW - 20, UiTheme.TEXT_FAINT);
        } else {
            int navBottom = this.winY + HEADER_H + 8 + NAV_H - 3;
            UiTheme.fill(g, this.winX + 12, navBottom, this.winX + this.winW - 12, navBottom + 1, UiTheme.BORDER);
        }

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
        String where = this.openModule != null ? this.openModule.name() : this.searching() ? tr("Поиск", "Search") : net.developer.chromavisuals.Translations.ui(this.currentTab().displayName());
        String status = where + "  ·  FPS: " + mc.getFps() + "  ·  "
                + tr("Вкл.: ", "On: ") + this.enabledCount + "  ·  " + tr("Пинг: ", "Ping: ") + ping;
        UiTheme.textFit(g, font, status, this.winX + 12, sy + (STATUS_H - font.lineHeight) / 2 + 1, Math.max(0, this.winW - 24 - JOURNAL_W - FOOTER_ACTION_GAP - FRIENDS_W), UiTheme.TEXT_FAINT);
    }

    private void clearSearch() {
        this.settingsPage = this.listingOffset = 0;
        this.searchText = "";
        this.searchScope = FeatureSearch.Scope.ALL;
        this.openModule = null;
        this.focusedSetting = null;
        this.search.setValue("");
        this.scroll.resetScroll();
        this.rebuildContent();
    }

    @Override
    protected void onEscape() {
        if (this.openModule != null) this.closeModuleView();
        else if (this.searching()) this.clearSearch();
        else this.onClose();
    }

    private final class SearchAction extends UiElement {
        @Override
        public void render(GuiGraphicsExtractor g, Font font, float dt) {
            UiTheme.rrect(g, this.x, this.y, this.w, this.h, 5,
                    this.hovered ? UiTheme.CARD_HOVER : UiTheme.CARD);
            UiTheme.rrectBorder(g, this.x, this.y, this.w, this.h, 5, UiTheme.BORDER);
            Widgets.drawIcon(g, searching() ? Widgets.Icon.CLOSE : Widgets.Icon.SEARCH,
                    this.x + this.w / 2, this.y + this.h / 2,
                    this.hovered ? UiTheme.TEXT : UiTheme.TEXT_DIM);
        }

        @Override
        public String tooltipText() {
            return this.hovered && this.hoverTime > 0.4f
                    ? searching() ? tr("Очистить поиск", "Clear search") : tr("Поиск функций и настроек", "Search features and settings")
                    : null;
        }

        @Override
        public boolean mouseClicked(double mx, double my, int button) {
            if (button != 0) return false;
            playClick();
            if (searching()) clearSearch();
            search.setFocused(true);
            return true;
        }
    }

    /** Category dropdown shown instead of an overflowing sidebar on small menus. */
    private final class CategoryPicker extends UiElement {
        @Override
        public void render(GuiGraphicsExtractor g, Font font, float dt) {
            Category category = currentTab();
            UiTheme.rrect(g, this.x, this.y, this.w, this.h, 5,
                    this.hovered ? UiTheme.CARD_HOVER : UiTheme.CARD);
            UiTheme.rrectBorder(g, this.x, this.y, this.w, this.h, 5, UiTheme.accent());
            Widgets.drawCategoryIcon(g, category, this.x + 11, this.y + this.h / 2, UiTheme.accentLight());
            UiTheme.textFit(g, font, net.developer.chromavisuals.Translations.ui(category.displayName()),
                    this.x + 22, this.y + (this.h - font.lineHeight) / 2 + 1, this.w - 39, UiTheme.TEXT);
            int ax = this.x + this.w - 9, ay = this.y + this.h / 2;
            UiTheme.line(g, ax - 3, ay - 2, ax, ay + 2, 1.2f, UiTheme.TEXT_DIM);
            UiTheme.line(g, ax, ay + 2, ax + 3, ay - 2, 1.2f, UiTheme.TEXT_DIM);
        }

        @Override
        public boolean mouseClicked(double mx, double my, int button) {
            if (button != 0) return false;
            playClick();
            String[] labels = categories.stream()
                    .map(c -> net.developer.chromavisuals.Translations.ui(c.displayName()))
                    .toArray(String[]::new);
            Dropdown.show(labels, categories.indexOf(currentTab()), this.x, this.y, this.w, this.h,
                    MyModMenuScreen.this::selectTab);
            return true;
        }
    }

    private final class QuickTab extends UiElement {
        private final Category category;
        QuickTab(Category category) { this.category = category; }

        @Override
        public void render(GuiGraphicsExtractor g, Font font, float dt) {
            boolean selected = !searching() && currentTab() == category;
            UiTheme.rrect(g, this.x, this.y, this.w, this.h, 5, selected
                    ? UiTheme.lerpColor(UiTheme.CARD, UiTheme.accent(), 0.26f)
                    : this.hovered ? UiTheme.CARD_HOVER : UiTheme.CARD);
            UiTheme.rrectBorder(g, this.x, this.y, this.w, this.h, 5, selected ? UiTheme.accentLight() : UiTheme.BORDER);
            Widgets.drawCategoryIcon(g, this.category, this.x + 9, this.y + this.h / 2,
                    selected ? UiTheme.accentLight() : UiTheme.TEXT_DIM);
            String label = category == Category.STUDIO ? tr("Студия", "Studio") : tr("Избр.", "Pins");
            UiTheme.textFit(g, font, label, this.x + 18, this.y + (this.h - font.lineHeight) / 2 + 1,
                    this.w - 21, UiTheme.TEXT);
        }

        @Override
        public boolean mouseClicked(double mx, double my, int button) {
            if (button != 0) return false;
            playClick();
            selectTab(categories.indexOf(category));
            return true;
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

            if (selected) {
                UiTheme.rrect(g, this.x, this.y, this.w, this.h, 5,
                        UiTheme.lerpColor(UiTheme.CARD, UiTheme.accent(), 0.14f));
                UiTheme.rrectBorder(g, this.x, this.y, this.w, this.h, 5, UiTheme.BORDER);
                UiTheme.rrect(g, this.x + 1, this.y + 3, 2, this.h - 6, 1, UiTheme.accentLight());
            } else if (this.hovered) {
                UiTheme.rrect(g, this.x, this.y, this.w, this.h, 5, UiTheme.CARD_HOVER);
            }

            int color = selected ? UiTheme.TEXT : UiTheme.lerpColor(UiTheme.TEXT_DIM, UiTheme.TEXT, this.hoverAnim);
            int ty = this.y + (this.h - font.lineHeight) / 2 + 1;

            int enabled = MyModMenuScreen.this.tabBadges[category.ordinal()];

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
            Widgets.drawCategoryIcon(g, category, this.x + 24, this.y + this.h / 2, iconColor);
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
            return mx >= this.x + this.w - 46 && mx < this.x + this.w - 4
                    && my >= this.y + 4 && my < this.y + 29;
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

            String sub = net.developer.chromavisuals.Translations.ui(this.module.category().displayName())
                    + (on ? tr(" · Вкл.", " · On") : tr(" · Выкл.", " · Off"));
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
