package net.developer.chromavisuals.client.gui;

import net.developer.chromavisuals.client.ModFont;
import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ColorSetting;
import net.developer.chromavisuals.api.module.KeybindSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.ModuleManager;
import net.developer.chromavisuals.api.module.ModeSetting;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.api.module.Setting;
import net.developer.chromavisuals.client.gui.components.TextField;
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
        super("ChromaVisuals — Control Center");
    }

    @Override
    protected int preferredWidth() {
        return 600;
    }

    @Override
    protected int preferredHeight() {
        return 360;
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
        this.sideW = Math.max(96, Math.min(Math.max(96, this.winW * 3 / 10), longest + 62));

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
        this.languageButton.tooltip("Language of feature descriptions: EN / RU (the menu itself stays in English)");
        this.addFixed(this.languageButton, langX, top, langW, closeSize);

        int searchX = this.winX + this.sideW + 8;
        int searchW = Math.max(80, Math.min(260, langX - 8 - searchX));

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

        this.tabTop = this.winY + HEADER_H + 6;
        int available = this.winH - HEADER_H - 16;
        this.tabH = Math.max(14, Math.min(20, available / this.categories.size()));

        for (int i = 0; i < this.categories.size(); i++) {
            this.addFixed(new TabItem(i), this.winX + 6, this.tabTop + i * this.tabH, this.sideW - 12, this.tabH - 1);
        }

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
            if (category == Category.SETTINGS || category == Category.ACTIVE || category == Category.FAVORITES
                    || !ModuleManager.byTab(category).isEmpty()) {
                list.add(category);
            }
        }

        return list;
    }

    private void selectTab(int position) {
        ModConfig.currentTab = this.categories.get(position).ordinal();
        this.openModule = null;
        this.searchText = "";
        this.search.setValue("");
        this.scroll.resetScroll();
        this.rebuildContent();
    }

    private void openModuleView(Module module) {
        this.openModule = module;
        this.scroll.resetScroll();
        this.rebuildContent();
    }

    private void closeModuleView() {
        this.openModule = null;
        this.scroll.resetScroll();
        this.rebuildContent();
    }

    private void rebuildContent() {
        this.scroll.clear();

        int x0 = this.winX + this.sideW + 8;
        int y0 = this.winY + HEADER_H + 8;
        int w0 = this.winW - this.sideW - 8 - 18;
        int h0 = this.winH - HEADER_H - 16;
        this.scroll.setBounds(x0, y0, w0, h0);

        if (this.searching()) {
            this.buildSearch(w0);
        } else if (this.openModule != null) {
            this.buildModuleDetail(w0);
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
        for (Setting s : this.openModule.settings()) {
            h = h * 31 + (s.isVisible() ? 1 : 2);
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
        if (this.openModule != null && !this.searching() && this.computeSignature() != this.visibilitySignature) {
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

    private int grid(List<Module> modules, int w, int y) {
        int cols = w >= 560 ? 3 : w >= 300 ? 2 : 1;
        int gap = 5;
        int cardW = (w - gap * (cols - 1)) / cols;
        int cardH = 0;

        for (int i = 0; i < modules.size(); i++) {
            Module module = modules.get(i);
            Widgets.ModuleCard card = new Widgets.ModuleCard(module, cardW, () -> this.openModuleView(module), null);
            cardH = card.h;
            this.scroll.add(card, (i % cols) * (cardW + gap), y + (i / cols) * (cardH + gap));
        }

        int rows = (modules.size() + cols - 1) / cols;
        return y + rows * (cardH + gap);
    }

    private void buildCategory(int w) {
        Category tab = this.currentTab();
        int y = 0;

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
                        favs.add(module);
                    }
                }
            }
            if (favs.isEmpty()) {
                this.put(new Widgets.TextBlock(this.font,
                        "No favorites yet. Hover a feature card and click the star to pin it here.",
                        w, UiTheme.TEXT_FAINT), y);
                return;
            }
            this.grid(favs, w, y);
            return;
        }

        if (tab == Category.MEDIA) {
            y = this.section("Music Player", w, y);
            Widgets.Button open = new Widgets.Button("Open music player", Widgets.Button.PRIMARY,
                    () -> Minecraft.getInstance().setScreen(new MusicPlayerScreen(this)));
            open.size(w, 26);
            y = this.put(open, y);
            y = this.section("Features", w, y + 2);
        }

        if (tab == Category.WORLD) {
            y = this.section("Waypoints", w, y);
            Widgets.Button manage = new Widgets.Button("Manage waypoints", Widgets.Button.PRIMARY,
                    () -> Minecraft.getInstance().setScreen(new WaypointListScreen(this)));
            manage.size(w, 26);
            y = this.put(manage, y);
            y = this.put(new Widgets.ToggleRow("Auto death waypoint", "Creates a waypoint where you died",
                    () -> ModConfig.autoDeathWaypoint, v -> ModConfig.autoDeathWaypoint = v, w), y);
            y = this.section("Features", w, y + 2);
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
            List<Module> own = ModuleManager.byCategory(tab);
            if (!own.isEmpty()) {
                y = this.section("General", w, y);
                y = this.grid(own, w, y);
            }

            for (Category c : ALL_CATEGORIES) {
                List<Module> group = c != tab && c.tab() == tab ? ModuleManager.byCategory(c) : List.of();
                if (!group.isEmpty()) {
                    y = this.section(c.displayName(), w, y + 2);
                    y = this.grid(group, w, y);
                }
            }
            return;
        }

        List<Module> modules = ModuleManager.byTab(tab);

        if (modules.isEmpty()) {
            this.put(new Widgets.TextBlock(this.font, "There are no features in this tab yet.", w, UiTheme.TEXT_FAINT), y);
            return;
        }

        this.grid(modules, w, y);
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

        y = this.section("Enabled features (" + enabled.size() + ")", w, y);
        y = this.grid(enabled, w, y);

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

            y = this.section(category.displayName(), w, y);
            y = this.grid(group, w, y);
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
        int y = 0;

        y = this.section("Configurations", w, y);
        Widgets.Button configs = new Widgets.Button("Save / load a settings profile", Widgets.Button.PRIMARY,
                () -> Minecraft.getInstance().setScreen(new ConfigsScreen(this)));
        configs.size(w, 24);
        y = this.put(configs, y);

        y = this.section("HUD", w, y + 4);
        y = this.put(new Widgets.ModeRow("HUD style", ModConfig.HUD_STYLES,
                () -> ModConfig.hudStyle, v -> ModConfig.hudStyle = v, w)
                .tooltip("Glass: rounded translucent panels with soft shadow. Minimal: text only with a light shadow. "
                        + "Classic: the old flat panels"), y);
        y = this.put(new Widgets.ToggleRow("Show HUD",
                "Show the mod's HUD elements. To move them, open the chat and drag them",
                () -> ModConfig.hudEnabled, v -> ModConfig.hudEnabled = v, w), y);
        y = this.put(new Widgets.ToggleRow("Match HUD to menu color",
                "HUD colors follow the menu accent color (white and gray stay as they are)",
                () -> ModConfig.hudSyncAccent, v -> ModConfig.hudSyncAccent = v, w), y);
        y = this.put(new Widgets.SliderRow("Info panel opacity", 0.2f, 1.0f, 0.05f, "",
                () -> ModConfig.hudOpacity, v -> ModConfig.hudOpacity = v, w), y);

        y = this.section("Accent color", w, y + 4);

        int[] presets = {
                UiTheme.argb(119, 0, 238),
                UiTheme.argb(0, 180, 220),
                UiTheme.argb(59, 130, 246),
                UiTheme.argb(60, 200, 110),
                UiTheme.argb(245, 158, 11),
                UiTheme.argb(236, 72, 153),
                UiTheme.argb(220, 60, 60)
        };

        y = this.put(new Widgets.SwatchRow(presets, color -> {
            ModConfig.menuAccentR = (color >> 16) & 0xFF;
            ModConfig.menuAccentG = (color >> 8) & 0xFF;
            ModConfig.menuAccentB = color & 0xFF;
        }, w), y);
        y = this.put(new Widgets.SliderRow("Red", 0, 255, 1, "",
                () -> (float) ModConfig.menuAccentR, v -> ModConfig.menuAccentR = Math.round(v), w).tint(0xFFE5484D), y);
        y = this.put(new Widgets.SliderRow("Green", 0, 255, 1, "",
                () -> (float) ModConfig.menuAccentG, v -> ModConfig.menuAccentG = Math.round(v), w).tint(0xFF3DD68C), y);
        y = this.put(new Widgets.SliderRow("Blue", 0, 255, 1, "",
                () -> (float) ModConfig.menuAccentB, v -> ModConfig.menuAccentB = Math.round(v), w).tint(0xFF5B8DEF), y);

        y = this.section("Menu interface", w, y + 4);
        y = this.put(new Widgets.SliderRow("Animation speed", 0.5f, 2.0f, 0.1f, "x",
                () -> ModConfig.menuAnimationSpeed, v -> ModConfig.menuAnimationSpeed = v, w), y);
        y = this.put(new Widgets.SliderRow("Background dimming", 0, 255, 5, "",
                () -> (float) ModConfig.menuBackgroundDim, v -> ModConfig.menuBackgroundDim = Math.round(v), w), y);
        y = this.put(new Widgets.ModeRow("Menu size", ModConfig.MENU_SIZES, () -> ModConfig.menuSize, v -> {
            ModConfig.menuSize = v;
            this.rebuildWidgets();
        }, w).tooltip("Compact keeps the menu small even with a large game GUI scale. "
                + "\"Game GUI scale\" follows the game's own setting"), y);
        this.put(new Widgets.SliderRow("Window scale", 0.85f, 1.25f, 0.05f, "x",
                () -> ModConfig.menuUiScale, v -> ModConfig.menuUiScale = v, w)
                .onRelease(this::rebuildWidgets), y);
    }

    private void buildModuleDetail(int w) {
        Module module = this.openModule;
        int y = 0;

        ModuleHeader header = new ModuleHeader(this.font, module, w, this::closeModuleView);
        this.scroll.add(header, 0, y);
        y += header.h + 6;

        boolean any = false;

        for (Setting setting : module.settings()) {
            if (!setting.isVisible()) {
                continue;
            }

            UiElement row = SettingRows.create(setting, w);

            if (row instanceof TextField field) {
                this.registerScrollField(field);
            }

            if (row != null) {
                y = this.put(row, y);
                any = true;
            }
        }

        if (!any) {
            y = this.put(new Widgets.TextBlock(this.font, "This feature has no extra settings.", w,
                    UiTheme.TEXT_FAINT), y);
        }

        y = this.section("Controls", w, y + 4);
        UiElement key = new Widgets.KeybindRow("Feature key", module.keybind(), w)
                .tooltip("Click, then press a key. Backspace or right click clears the binding, Esc cancels");
        this.put(key, y);
    }

    @Override
    protected void drawChrome(GuiGraphicsExtractor g, int mouseX, int mouseY, float dt) {
        Font font = this.font;

        // Логотип и заголовок (над боковой панелью)
        int lx = this.winX + 10;
        int ly = this.winY + (HEADER_H - 20) / 2;
        g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, LOGO, lx, ly, 0f, 0f, 20, 20, 64, 64, 64, 64, 0xFFFFFFFF);

        int titleMax = this.sideW - 40;
        if (UiTheme.widthBold(font, "ChromaVisuals") <= titleMax) {
            UiTheme.textBold(g, font, "ChromaVisuals", lx + 26, ly + 1, UiTheme.TEXT);
            UiTheme.text(g, font, "Control Center", lx + 26, ly + 11, UiTheme.TEXT_FAINT);
        } else {
            UiTheme.textBold(g, font, "Chroma", lx + 26, ly + 6, UiTheme.TEXT);
        }

        // Линии-разделители
        UiTheme.fill(g, this.winX + 1, this.winY + HEADER_H, this.winX + this.winW - 1, this.winY + HEADER_H + 1, 0x1AFFFFFF);
        UiTheme.fill(g, this.winX + this.sideW, this.winY + HEADER_H + 8, this.winX + this.sideW + 1,
                this.winY + this.winH - 8, 0x14FFFFFF);

        // Плавный индикатор выбранной вкладки
        int position = Math.max(0, this.categories.indexOf(this.currentTab()));
        float target = this.tabTop + position * this.tabH;

        if (Float.isNaN(this.indicatorY)) {
            this.indicatorY = target;
        }

        this.indicatorY = UiTheme.approach(this.indicatorY, target, dt, 18f);

        if (!this.searching()) {
            int iy = Math.round(this.indicatorY);
            UiTheme.rrect(g, this.winX + 6, iy, this.sideW - 12, this.tabH - 2, 6, UiTheme.withAlpha(UiTheme.accent(), 0.2f));
            UiTheme.rrect(g, this.winX + 6, iy + 4, 3, this.tabH - 10, 1, UiTheme.accent());
        }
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
                UiTheme.rrect(g, this.x, this.y, this.w, this.h, 6, UiTheme.withAlpha(0xFFFFFFFF, 0.06f * this.hoverAnim));
            }

            int color = selected ? UiTheme.TEXT : UiTheme.lerpColor(UiTheme.TEXT_DIM, UiTheme.TEXT, this.hoverAnim);
            int ty = this.y + (this.h - font.lineHeight) / 2 + 1;

            int enabled = category == Category.ACTIVE ? ModuleManager.enabled().size()
                    : category == Category.FAVORITES ? ModConfig.favorites.size() : 0;
            if (category != Category.ACTIVE && category != Category.SETTINGS) {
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

            int iconColor = selected ? UiTheme.accentLight() : color;
            Widgets.drawCategoryIcon(g, category, this.x + 13, this.y + this.h / 2, iconColor);
            UiTheme.textFit(g, font, category.displayName(), this.x + 24, ty, this.w - 28 - badgeW, color);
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

        private ModuleHeader(Font font, Module module, int width, Runnable onBack) {
            this.module = module;
            this.onBack = onBack;
            this.lines = UiTheme.wrap(font, module.description(), width - 24, 3);
            this.size(width, 30 + Math.max(1, this.lines.size()) * (font.lineHeight + 1) + 6);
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

            String sub = this.module.category().displayName();
            if (this.module.keybind().isBound()) {
                sub += "  ·  key " + Widgets.KeybindRow.keyName(this.module.keybind().key());
            }
            UiTheme.textFit(g, font, sub, textX, this.y + 18, maxTitle, UiTheme.accentLight());

            int ly = this.y + 31;
            for (String line : this.lines) {
                UiTheme.text(g, font, line, this.x + 10, ly, UiTheme.TEXT_DIM);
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
