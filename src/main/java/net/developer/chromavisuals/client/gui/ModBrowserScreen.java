package net.developer.chromavisuals.client.gui;

import net.developer.chromavisuals.Translations;
import net.developer.chromavisuals.client.ModFont;
import net.developer.chromavisuals.client.gui.components.TextField;
import net.developer.chromavisuals.client.gui.components.UiElement;
import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.developer.chromavisuals.client.gui.components.Widgets;
import net.developer.chromavisuals.modrinth.ModrinthClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Загрузка модов, ресурспаков и шейдеров прямо из игры (Modrinth).
 * Ресурспаки и шейдеры включаются сразу после скачивания. Моды Fabric подключает только
 * при запуске, поэтому после установки есть кнопка быстрого перезапуска игры.
 * На свой страх и риск.
 */
public class ModBrowserScreen extends MenuScreenBase {

    private final Screen parent;
    private TextField input;
    private List<ModrinthClient.Project> results = new ArrayList<>();
    private String status = "";
    private boolean loading;
    private boolean dirty = true;
    private static final Map<String, String> STATE = new HashMap<>();
    private static boolean restartNeeded;
    /** Какая вкладка открыта (запоминается между открытиями). */
    private static ModrinthClient.Kind kind = ModrinthClient.Kind.MOD;
    private Widgets.Button restartButton;
    private int warningY;

    public ModBrowserScreen(Screen parent) {
        super("Mod Browser");
        this.parent = parent;
    }

    @Override
    protected int preferredWidth() {
        return 560;
    }

    @Override
    protected int preferredHeight() {
        return 380;
    }

    @Override
    protected void build() {
        ModrinthClient.scanInstalled();
        if (this.parent != null) {
            this.addFixed(new Widgets.IconButton(Widgets.Icon.BACK, false, () -> Minecraft.getInstance().setScreen(this.parent)),
                    this.winX + 8, this.winY + 6, 20, 20);
        }
        this.addFixed(new Widgets.IconButton(Widgets.Icon.CLOSE, true, this::onClose), this.winX + this.winW - 30, this.winY + 6, 20, 20);
        int top = this.winY + HEADER_H + 8;
        int cx = this.winX + 10;
        int cw = this.winW - 20;
        String draft = this.input == null ? "" : this.input.value();
        String[] tabs = {"Mods", "Resource Packs", "Shaders"};
        int natural = 0;
        for (String tab : tabs) natural += ModFont.width(this.font, Translations.ui(tab)) + 22;
        boolean compact = cw - natural < 160;
        int tx = cx;
        for (int i = 0; i < tabs.length; i++) {
            ModrinthClient.Kind k = ModrinthClient.Kind.values()[i];
            String label = Translations.ui(tabs[i]);
            int tw = compact ? (cw - 8) / tabs.length : ModFont.width(this.font, label) + 18;
            this.addFixed(new Widgets.Button(label, k == kind ? Widgets.Button.PRIMARY : Widgets.Button.NEUTRAL, () -> this.switchKind(k)),
                    tx, top, tw, 22);
            tx += tw + 4;
        }
        int searchTop = compact ? top + 26 : top;
        int searchX = compact ? cx : tx + 4;
        int buttonW = Math.min(74, cw / 3);
        this.input = new TextField(Translations.ui("Search on Modrinth, then Enter")).maxLength(80).onEnter(this::search);
        this.addField(this.input, searchX, searchTop, Math.max(32, cx + cw - buttonW - searchX - 6), 22);
        this.input.setValue(draft);
        this.addFixed(new Widgets.Button(Translations.ui("Search"), Widgets.Button.PRIMARY, this::search),
                cx + cw - buttonW, searchTop, buttonW, 22);
        this.restartButton = new Widgets.Button(Translations.ui("Restart now"), Widgets.Button.PRIMARY, this::restartGame);
        int rw = Math.min(cw/2, ModFont.width(this.font, Translations.ui("Restart now")) + 20);
        this.addFixed(this.restartButton, this.winX + this.winW - 10 - rw, searchTop + 26, rw, 18);
        this.restartButton.visible = restartNeeded;
        this.warningY = searchTop + 28;
        int listTop = searchTop + 52;
        this.scroll.setBounds(cx, listTop, cw - 8, Math.max(18, this.winY + this.winH - 10 - listTop));
        this.dirty = true;
        if (this.results.isEmpty() && !this.loading) {
            this.search();
        }
    }

    private void switchKind(ModrinthClient.Kind k) {
        if (k == kind || this.loading) {
            return;
        }
        kind = k;
        this.results = new ArrayList<>();
        this.requestRebuild(); // вкладки перерисуются с новой выбранной
        this.search();
    }

    private void restartGame() {
        if (!net.developer.chromavisuals.client.GameRestart.restart()) {
            this.status = Translations.ui("Could not restart by itself: close the game and start it again");
            this.dirty = true;
        }
    }

    private static String key(ModrinthClient.Project p) {
        return kind.name() + ":" + p.id();
    }

    private void search() {
        if (this.loading) {
            return;
        }
        this.loading = true;
        this.status = Translations.ui("Searching...");
        String query = this.input == null ? "" : this.input.value().trim();
        ModrinthClient.search(query, kind).whenComplete((list, err) -> Minecraft.getInstance().execute(() -> {
            this.loading = false;
            if (err != null) {
                this.status = Translations.ui("Could not reach Modrinth") + ": " + rootMessage(err);
                this.results = new ArrayList<>();
            } else {
                this.results = list;
                this.status = list.isEmpty() ? Translations.ui("Nothing found for this game version") : "";
            }
            this.dirty = true;
        }));
    }

    private static String rootMessage(Throwable t) {
        while (t.getCause() != null) {
            t = t.getCause();
        }
        return t.getMessage() == null ? t.getClass().getSimpleName() : t.getMessage();
    }

    private void install(ModrinthClient.Project p) {
        String id = key(p);
        String state = STATE.get(id);
        if ("ok".equals(state) && kind == ModrinthClient.Kind.MOD) {
            this.restartGame(); // кнопка "Перезапустить" у только что поставленного мода
            return;
        }
        if (state != null && !state.startsWith("!")) {
            return;
        }
        STATE.put(id, "...");
        if (kind != ModrinthClient.Kind.MOD) {
            ModrinthClient.Kind k = kind;
            ModrinthClient.installPack(p.id(), k).whenComplete((name, err) -> Minecraft.getInstance().execute(() -> {
                if (err != null) {
                    STATE.put(id, "!" + rootMessage(err));
                } else if (k == ModrinthClient.Kind.RESOURCE_PACK) {
                    // включается сразу, игра просто перезагружает ресурсы
                    STATE.put(id, net.developer.chromavisuals.modrinth.PackApplier.enableResourcePack(name) ? "on" : "saved");
                } else {
                    STATE.put(id, net.developer.chromavisuals.modrinth.PackApplier.enableShader(name) ? "on"
                            : net.developer.chromavisuals.modrinth.PackApplier.irisLoaded() ? "saved" : "noiris");
                }
            }));
            return;
        }
        ModrinthClient.install(p.id()).whenComplete((files, err) -> Minecraft.getInstance().execute(() -> {
            if (err != null) {
                STATE.put(id, "!" + rootMessage(err));
            } else {
                STATE.put(id, "ok");
                if (!files.isEmpty()) {
                    restartNeeded = true;
                    if (this.restartButton != null) {
                        this.restartButton.visible = true;
                    }
                }
            }
        }));
    }

    @Override
    protected void frameUpdate() {
        if (!this.dirty) {
            return;
        }
        this.dirty = false;
        this.scroll.clear();
        int w = this.scroll.w - 6;
        int y = 0;
        if (!this.status.isEmpty()) {
            this.scroll.add(new Widgets.TextBlock(this.font, this.status, w, UiTheme.TEXT_FAINT), 4, 6);
            y += 24;
        }
        for (ModrinthClient.Project p : this.results) {
            ModRow row = new ModRow(p, w);
            this.scroll.add(row, 0, y);
            y += row.h + 4;
        }
    }

    @Override
    protected void drawChrome(GuiGraphicsExtractor g, int mouseX, int mouseY, float dt) {
        int tx = this.winX + (this.parent != null ? 36 : 14);
        int ty = this.winY + (HEADER_H - this.font.lineHeight) / 2 + 1;
        UiTheme.textBold(g, this.font, "Mod Browser", tx, ty, UiTheme.TEXT);
        int subX = tx + UiTheme.widthBold(this.font, "Mod Browser") + 6;
        UiTheme.textFit(g, this.font, "·  Modrinth  ·  " + ModrinthClient.gameVersion() + " Fabric",
                subX, ty, Math.max(0, this.winX + this.winW - 36 - subX), UiTheme.TEXT_FAINT);
        UiTheme.fill(g, this.winX + 1, this.winY + HEADER_H, this.winX + this.winW - 1, this.winY + HEADER_H + 1, 0x1AFFFFFF);
        int wy = this.warningY;
        String warn;
        if (kind == ModrinthClient.Kind.MOD && restartNeeded) {
            warn = Translations.ui("Installed! Mods load when the game starts: press Restart now");
        } else if (kind == ModrinthClient.Kind.SHADER && !net.developer.chromavisuals.modrinth.PackApplier.irisLoaded()) {
            warn = Translations.ui("Shaders need the Iris mod: install it on the Mods tab first");
        } else if (kind == ModrinthClient.Kind.MOD) {
            warn = Translations.ui("At your own risk: mods from the internet can break the game or conflict with each other");
        } else {
            warn = Translations.ui("Packs turn on right after download, no restart needed");
        }
        boolean good = kind == ModrinthClient.Kind.MOD ? restartNeeded
                : kind != ModrinthClient.Kind.SHADER || net.developer.chromavisuals.modrinth.PackApplier.irisLoaded();
        int room = this.restartButton != null && this.restartButton.visible ? this.restartButton.w + 12 : 0;
        UiTheme.textFit(g, this.font, warn, this.winX + 12, wy, this.winW - 24 - room, good ? UiTheme.SUCCESS : UiTheme.WARNING);
    }

    @Override
    protected void onEscape() {
        this.onClose();
    }

    private final class ModRow extends UiElement {
        private final ModrinthClient.Project p;
        private final List<String> desc;
        private int btnX;

        ModRow(ModrinthClient.Project p, int w) {
            this.p = p;
            this.desc = UiTheme.wrap(ModBrowserScreen.this.font, p.description(), w - 120, 2);
            this.size(w, 18 + this.desc.size() * 10 + 6);
        }

        private String label() {
            if (kind == ModrinthClient.Kind.MOD && ModrinthClient.loaded(this.p)) {
                return Translations.ui("Installed");
            }
            String s = STATE.get(key(this.p));
            if (s == null) {
                return Translations.ui("Install");
            }
            if (s.equals("...")) {
                return Translations.ui("Downloading...");
            }
            if (s.equals("ok")) {
                return Translations.ui("Restart game");
            }
            if (s.equals("on")) {
                return Translations.ui("Turned on");
            }
            if (s.equals("saved")) {
                return Translations.ui("Downloaded");
            }
            if (s.equals("noiris")) {
                return Translations.ui("Needs Iris");
            }
            return Translations.ui("Retry");
        }

        @Override
        public void render(GuiGraphicsExtractor g, Font font, float dt) {
            UiTheme.rrect(g, this.x, this.y, this.w, this.h, 6, UiTheme.lerpColor(UiTheme.CARD, UiTheme.CARD_HOVER, this.hoverAnim));
            UiTheme.textBold(g, font, this.p.title(), this.x + 9, this.y + 5, UiTheme.TEXT);
            String meta = "  " + this.p.author() + "  ·  " + formatCount(this.p.downloads());
            UiTheme.text(g, font, meta, this.x + 9 + UiTheme.widthBold(font, this.p.title()), this.y + 5, UiTheme.TEXT_FAINT);
            int ty = this.y + 17;
            for (String line : this.desc) {
                UiTheme.text(g, font, line, this.x + 9, ty, UiTheme.TEXT_DIM);
                ty += 10;
            }
            String s = STATE.get(key(this.p));
            if (s != null && s.startsWith("!")) {
                UiTheme.textFit(g, font, s.substring(1), this.x + 9, this.y + this.h - 11, this.w - 120, UiTheme.DANGER);
            }
            String label = this.label();
            int bw = ModFont.width(font, label) + 16;
            this.btnX = this.x + this.w - bw - 8;
            int by = this.y + (this.h - 18) / 2;
            boolean installed = kind == ModrinthClient.Kind.MOD ? ModrinthClient.loaded(this.p) : "on".equals(s);
            int color = installed ? UiTheme.SUCCESS : UiTheme.accent();
            boolean over = this.hovered && this.mouseX >= this.btnX;
            UiTheme.rrect(g, this.btnX, by, bw, 18, 6, UiTheme.withAlpha(color, over ? 0.75f : 0.4f));
            UiTheme.textCentered(g, font, label, this.btnX + bw / 2, by + 5, 0xFFFFFFFF);
        }

        @Override
        public boolean mouseClicked(double mx, double my, int button) {
            if (button != 0 || mx < this.btnX || (kind == ModrinthClient.Kind.MOD && ModrinthClient.loaded(this.p))) {
                return false;
            }
            playClick();
            ModBrowserScreen.this.install(this.p);
            return true;
        }
    }

    private static String formatCount(long n) {
        if (n >= 1_000_000) {
            return String.format(java.util.Locale.ROOT, "%.1fM", n / 1_000_000.0);
        }
        if (n >= 1000) {
            return String.format(java.util.Locale.ROOT, "%.1fK", n / 1000.0);
        }
        return String.valueOf(n);
    }
}
