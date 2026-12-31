package net.developer.chromavisuals.client.gui;

import net.developer.chromavisuals.client.ModFont;
import net.developer.chromavisuals.client.gui.components.TextField;
import net.developer.chromavisuals.client.gui.components.UiElement;
import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.developer.chromavisuals.client.gui.components.Widgets;
import net.developer.chromavisuals.notepad.Notepad;
import net.developer.chromavisuals.waypoint.WaypointManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Блокнот: заметки, список дел (его можно вывести на экран функцией Notes), места
 * с координатами и история смертей, которая пишется сама.
 */
public class NotepadScreen extends MenuScreenBase {

    private static final int SIDE_W = 118;
    private static final String[] PAGES = {"Notes", "To-do", "Places", "Deaths"};
    private static final String[] HINTS = {
            "Write a note and press Enter",
            "Add a task and press Enter",
            "Name of this place, then Enter (saves your coordinates)",
            "Search deaths by cause, world or dimension"};
    private static final int NOTES = 0;
    private static final int TODO = 1;
    private static final int PLACES = 2;
    private static final int DEATHS = 3;

    private static int page;

    private final Screen parent;
    private TextField input;
    private int builtPage = -1;
    private int builtSize = -1;
    private String filter = "";

    public NotepadScreen(Screen parent) {
        super("Notepad");
        this.parent = parent;
    }

    @Override
    protected int preferredWidth() {
        return 560;
    }

    @Override
    protected int preferredHeight() {
        return 360;
    }

    @Override
    protected void build() {
        if (this.parent != null) {
            this.addFixed(new Widgets.IconButton(Widgets.Icon.BACK, false, () -> Minecraft.getInstance().setScreen(this.parent)),
                    this.winX + 8, this.winY + 6, 20, 20);
        }
        this.addFixed(new Widgets.IconButton(Widgets.Icon.CLOSE, true, this::onClose), this.winX + this.winW - 30, this.winY + 6, 20, 20);

        int top = this.winY + HEADER_H + 8;
        for (int i = 0; i < PAGES.length; i++) {
            this.addFixed(new NavItem(i), this.winX + 8, top + i * 24, SIDE_W - 16, 22);
        }

        int cx = this.winX + SIDE_W + 10;
        int cw = this.winW - SIDE_W - 20;
        int addW = Math.max(54, Math.max(UiTheme.width(this.font, "Add"), UiTheme.width(this.font, "Save")) + 24);
        this.input = new TextField(HINTS[page]).maxLength(200)
                .onChange(text -> {
                    if (page == DEATHS) {
                        this.filter = text.trim().toLowerCase(Locale.ROOT);
                        this.builtPage = -1;
                    }
                })
                .onEnter(this::submit);
        if (page == DEATHS) {
            // на вкладке смертей поле только для поиска
            this.addField(this.input, cx, top, cw, 22);
        } else {
            this.addField(this.input, cx, top, cw - addW - 6, 22);
            this.addFixed(new Widgets.Button(page == PLACES ? "Save" : "Add", Widgets.Button.PRIMARY, this::submit),
                    cx + cw - addW, top, addW, 22)
                    .tooltip("Notes and tasks: adds the text. Places: saves where you stand now");
        }

        int listTop = top + 30;
        this.scroll.setBounds(cx, listTop, cw, this.winY + this.winH - 10 - listTop);
        this.builtPage = -1;
    }

    private void open(int p) {
        page = p;
        this.filter = "";
        this.rebuildWidgets();
    }

    private void submit() {
        String text = this.input.value().trim();
        switch (page) {
            case NOTES -> {
                if (text.isEmpty()) {
                    return;
                }
                Notepad.addNote(text);
            }
            case TODO -> {
                if (text.isEmpty()) {
                    return;
                }
                Notepad.addTodo(text);
            }
            case PLACES -> Notepad.addPlace(text);
            default -> {
                return;
            }
        }
        this.input.setValue("");
        this.builtPage = -1;
    }

    private int size() {
        return switch (page) {
            case NOTES -> Notepad.notes().size() * 31 + pinnedCount();
            case TODO -> Notepad.todos().size() * 31 + doneCount();
            case PLACES -> Notepad.places().size();
            default -> Notepad.deaths().size();
        };
    }

    private static int pinnedCount() {
        int n = 0;
        for (Notepad.Note note : Notepad.notes()) {
            n += note.pinned ? 1 : 0;
        }
        return n;
    }

    private static int doneCount() {
        int n = 0;
        for (Notepad.Todo t : Notepad.todos()) {
            n += t.done ? 1 : 0;
        }
        return n;
    }

    @Override
    protected void frameUpdate() {
        if (this.builtPage != page || this.builtSize != this.size()) {
            this.fill();
        }
    }

    private void fill() {
        this.builtPage = page;
        this.builtSize = this.size();
        this.scroll.clear();
        int w = this.scroll.w - 6;
        int y = 0;
        switch (page) {
            case NOTES -> {
                // закреплённые сверху
                for (int pass = 0; pass < 2; pass++) {
                    for (Notepad.Note note : Notepad.notes()) {
                        if (note.pinned == (pass == 0)) {
                            y = this.add(new NoteRow(note, w), y);
                        }
                    }
                }
                if (Notepad.notes().isEmpty()) {
                    this.empty("No notes yet. Ideas, base coordinates, trades, anything goes", w);
                }
            }
            case TODO -> {
                for (Notepad.Todo t : Notepad.todos()) {
                    y = this.add(new TodoRow(t, w), y);
                }
                if (Notepad.todos().isEmpty()) {
                    this.empty("No tasks. Turn on the Notes function and pick \"To-do\" to see them on screen", w);
                } else if (doneCount() > 0) {
                    this.add(new Widgets.Button("Remove done tasks", Widgets.Button.NEUTRAL, () -> {
                        Notepad.todos().removeIf(t -> t.done);
                        Notepad.save();
                    }).size(140, 20), y + 4);
                }
            }
            case PLACES -> {
                for (Notepad.Place p : Notepad.places()) {
                    y = this.add(new PlaceRow(p, w), y);
                }
                if (Notepad.places().isEmpty()) {
                    this.empty("Stand somewhere, type a name and press Add: the coordinates are saved here", w);
                }
            }
            default -> {
                List<Notepad.Death> deaths = Notepad.deaths();
                if (deaths.isEmpty()) {
                    this.empty("No deaths yet. Every death is written here by itself (Notepad setting \"Death History\")", w);
                    return;
                }
                y = this.add(new DeathStats(w), y);
                for (Notepad.Death d : deaths) {
                    if (!this.filter.isEmpty() && !(d.cause + " " + d.world + " " + Notepad.shortDimension(d.dimension))
                            .toLowerCase(Locale.ROOT).contains(this.filter)) {
                        continue;
                    }
                    y = this.add(new DeathRow(d, w), y);
                }
                this.add(new Widgets.Button("Clear history", Widgets.Button.DANGER, () -> {
                    Notepad.deaths().clear();
                    Notepad.save();
                }).size(UiTheme.width(this.font, "Clear history") + 28, 20), y + 4);
            }
        }
    }

    private int add(UiElement e, int y) {
        this.scroll.add(e, 0, y);
        return y + e.h + 4;
    }

    private void empty(String text, int w) {
        this.scroll.add(new Widgets.TextBlock(this.font, text, w, UiTheme.TEXT_FAINT), 4, 6);
    }

    @Override
    protected void drawChrome(GuiGraphicsExtractor g, int mouseX, int mouseY, float dt) {
        int tx = this.winX + (this.parent != null ? 36 : 14);
        int ty = this.winY + (HEADER_H - this.font.lineHeight) / 2 + 1;
        UiTheme.textBold(g, this.font, "Notepad", tx, ty, UiTheme.TEXT);
        String sub = net.developer.chromavisuals.Translations.ui(PAGES[page]);
        UiTheme.text(g, this.font, "·  " + sub, tx + UiTheme.widthBold(this.font, "Notepad") + 6, ty, UiTheme.TEXT_FAINT);
        UiTheme.fill(g, this.winX + 1, this.winY + HEADER_H, this.winX + this.winW - 1, this.winY + HEADER_H + 1, 0x1AFFFFFF);
        UiTheme.fill(g, this.winX + 1, this.winY + HEADER_H + 1, this.winX + SIDE_W, this.winY + this.winH - 1, 0x40080910);
        UiTheme.fill(g, this.winX + SIDE_W, this.winY + HEADER_H + 1, this.winX + SIDE_W + 1, this.winY + this.winH - 8, 0x14FFFFFF);
    }

    @Override
    protected void onEscape() {
        this.onClose();
    }

    @Override
    public void removed() {
        super.removed();
        Notepad.save();
    }

    private static void copy(String text) {
        Minecraft.getInstance().keyboardHandler.setClipboard(text);
    }

    // ------------------------------------------------------------------ строки

    /** Общая основа строки: фон карточки и маленькие кнопки-надписи справа. */
    private abstract static class Row extends UiElement {
        private final Map<String, int[]> buttons = new HashMap<>();

        Row(int w, int h) {
            this.size(w, h);
        }

        void card(GuiGraphicsExtractor g) {
            UiTheme.rrect(g, this.x, this.y, this.w, this.h, 6, UiTheme.lerpColor(UiTheme.CARD, UiTheme.CARD_HOVER, this.hoverAnim));
        }

        /** Рисует кнопку-надпись, правый край в rx. Возвращает левый край. */
        int button(GuiGraphicsExtractor g, Font font, String label, int rx, int color) {
            int bw = UiTheme.width(font, label) + 12;
            int bx = rx - bw;
            int by = this.y + (this.h - 14) / 2;
            boolean over = this.hovered && this.mouseX >= bx && this.mouseX < rx && this.mouseY >= by && this.mouseY < by + 14;
            UiTheme.rrect(g, bx, by, bw, 14, 7, UiTheme.withAlpha(color, over ? 0.35f : 0.16f));
            UiTheme.textCentered(g, font, label, bx + bw / 2, by + 3, over ? 0xFFFFFFFF : color);
            this.buttons.put(label, new int[]{bx, by, bw, 14});
            return bx - 6;
        }

        String buttonAt(double mx, double my) {
            for (Map.Entry<String, int[]> e : this.buttons.entrySet()) {
                int[] r = e.getValue();
                if (mx >= r[0] && mx < r[0] + r[2] && my >= r[1] && my < r[1] + r[3]) {
                    return e.getKey();
                }
            }
            return null;
        }

        abstract void press(String button, double mx);

        @Override
        public boolean mouseClicked(double mx, double my, int button) {
            if (button != 0) {
                return false;
            }
            playClick();
            this.press(this.buttonAt(mx, my), mx);
            return true;
        }
    }

    private final class NoteRow extends Row {
        private final Notepad.Note note;
        private final List<String> lines;

        NoteRow(Notepad.Note note, int w) {
            super(w, 0);
            this.note = note;
            Font f = NotepadScreen.this.font;
            int buttons = UiTheme.width(f, "Delete") + UiTheme.width(f, "Copy")
                    + Math.max(UiTheme.width(f, "Pin"), UiTheme.width(f, "Unpin")) + 3 * 18;
            // Right inset (6), left text inset (9) and the same 4px gap as the other rows.
            this.lines = UiTheme.wrapLiteral(f, note.text, w - buttons - 6 - 9 - 4, 6);
            this.size(w, Math.max(26, 8 + this.lines.size() * 10 + 10));
        }

        @Override
        public void render(GuiGraphicsExtractor g, Font font, float dt) {
            this.card(g);
            if (this.note.pinned) {
                UiTheme.rrect(g, this.x, this.y + 3, 3, this.h - 6, 1, UiTheme.accent());
            }
            int ty = this.y + 5;
            for (String line : this.lines) {
                UiTheme.textLiteral(g, font, line, this.x + 9, ty, UiTheme.TEXT);
                ty += 10;
            }
            UiTheme.text(g, font, this.note.time, this.x + 9, ty, UiTheme.TEXT_FAINT);
            int rx = this.x + this.w - 6;
            rx = this.button(g, font, "Delete", rx, UiTheme.DANGER);
            rx = this.button(g, font, "Copy", rx, UiTheme.TEXT_DIM);
            this.button(g, font, this.note.pinned ? "Unpin" : "Pin", rx, UiTheme.accentLight());
        }

        @Override
        void press(String b, double mx) {
            if ("Delete".equals(b)) {
                Notepad.notes().remove(this.note);
            } else if ("Copy".equals(b)) {
                copy(this.note.text);
            } else if ("Pin".equals(b) || "Unpin".equals(b)) {
                this.note.pinned = !this.note.pinned;
            } else {
                // клик по самой заметке: текст в поле ввода, чтобы поправить и добавить заново
                NotepadScreen.this.input.setValue(this.note.text);
                return;
            }
            Notepad.save();
        }
    }

    private static final class TodoRow extends Row {
        private final Notepad.Todo todo;

        TodoRow(Notepad.Todo todo, int w) {
            super(w, 24);
            this.todo = todo;
        }

        @Override
        public void render(GuiGraphicsExtractor g, Font font, float dt) {
            this.card(g);
            Widgets.drawCheck(g, this.x + 7, this.y + 5, 14, this.todo.done ? 1f : 0f);
            int rx = this.button(g, font, "Delete", this.x + this.w - 6, UiTheme.DANGER);
            int color = this.todo.done ? UiTheme.TEXT_FAINT : UiTheme.TEXT;
            int tx = this.x + 28;
            String shown = UiTheme.fitLiteral(font, this.todo.text, rx - tx - 4);
            UiTheme.textLiteral(g, font, shown, tx, this.y + 8, color);
            if (this.todo.done) {
                int tw = ModFont.widthLiteral(font, shown);
                UiTheme.fill(g, tx, this.y + 12, tx + tw, this.y + 13, UiTheme.TEXT_FAINT);
            }
        }

        @Override
        void press(String b, double mx) {
            if ("Delete".equals(b)) {
                Notepad.todos().remove(this.todo);
            } else {
                this.todo.done = !this.todo.done;
            }
            Notepad.save();
        }
    }

    private static String coords(int x, int y, int z) {
        return x + " " + y + " " + z;
    }

    private static String distance(int x, int y, int z, String dimension) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || !mc.level.dimension().identifier().toString().equals(dimension)) {
            return "";
        }
        double d = Math.sqrt(mc.player.distanceToSqr(x + 0.5, y, z + 0.5));
        return d < 1000 ? Math.round(d) + " m" : String.format(Locale.ROOT, "%.1f km", d / 1000);
    }

    private static final class PlaceRow extends Row {
        private final Notepad.Place place;

        PlaceRow(Notepad.Place place, int w) {
            super(w, 30);
            this.place = place;
        }

        @Override
        public void render(GuiGraphicsExtractor g, Font font, float dt) {
            this.card(g);
            int rx = this.x + this.w - 6;
            rx = this.button(g, font, "Delete", rx, UiTheme.DANGER);
            rx = this.button(g, font, "Waypoint", rx, UiTheme.accentLight());
            rx = this.button(g, font, "Copy", rx, UiTheme.TEXT_DIM);
            int tx = this.x + 9;
            String dist = distance(this.place.x, this.place.y, this.place.z, this.place.dimension);
            UiTheme.textFitLiteral(g, font, this.place.name, tx, this.y + 5, rx - tx - 4, UiTheme.TEXT);
            String sub = coords(this.place.x, this.place.y, this.place.z) + "  ·  " + Notepad.shortDimension(this.place.dimension)
                    + (dist.isEmpty() ? "" : "  ·  " + dist) + (this.place.world.isEmpty() ? "" : "  ·  " + this.place.world);
            UiTheme.textFit(g, font, sub, tx, this.y + 17, rx - tx - 4, UiTheme.TEXT_FAINT);
        }

        @Override
        void press(String b, double mx) {
            if ("Delete".equals(b)) {
                Notepad.places().remove(this.place);
                Notepad.save();
            } else if ("Copy".equals(b)) {
                copy(coords(this.place.x, this.place.y, this.place.z));
            } else if ("Waypoint".equals(b)) {
                WaypointManager.add(this.place.name, this.place.x + 0.5, this.place.y, this.place.z + 0.5, this.place.dimension, 120, 200, 255);
            }
        }
    }

    private static final class DeathRow extends Row {
        private final Notepad.Death death;

        DeathRow(Notepad.Death death, int w) {
            super(w, 30);
            this.death = death;
        }

        @Override
        public void render(GuiGraphicsExtractor g, Font font, float dt) {
            this.card(g);
            UiTheme.rrect(g, this.x, this.y + 3, 3, this.h - 6, 1, UiTheme.DANGER);
            int rx = this.x + this.w - 6;
            rx = this.button(g, font, "Delete", rx, UiTheme.DANGER);
            rx = this.button(g, font, "Waypoint", rx, UiTheme.accentLight());
            rx = this.button(g, font, "Copy", rx, UiTheme.TEXT_DIM);
            int tx = this.x + 9;
            String cause = this.death.cause.isEmpty() ? "Died" : this.death.cause;
            UiTheme.textFit(g, font, cause, tx, this.y + 5, rx - tx - 4, UiTheme.TEXT);
            String dist = distance(this.death.x, this.death.y, this.death.z, this.death.dimension);
            String sub = this.death.time + "  ·  " + coords(this.death.x, this.death.y, this.death.z) + "  ·  "
                    + Notepad.shortDimension(this.death.dimension) + (dist.isEmpty() ? "" : "  ·  " + dist)
                    + "  ·  " + net.developer.chromavisuals.Translations.ui("lvl") + " " + this.death.level + (this.death.world.isEmpty() ? "" : "  ·  " + this.death.world);
            UiTheme.textFit(g, font, sub, tx, this.y + 17, rx - tx - 4, UiTheme.TEXT_FAINT);
        }

        @Override
        void press(String b, double mx) {
            if ("Delete".equals(b)) {
                Notepad.deaths().remove(this.death);
                Notepad.save();
            } else if ("Copy".equals(b)) {
                copy(coords(this.death.x, this.death.y, this.death.z));
            } else if ("Waypoint".equals(b)) {
                WaypointManager.add("Death " + this.death.time, this.death.x + 0.5, this.death.y, this.death.z + 0.5,
                        this.death.dimension, 230, 70, 80);
            }
        }
    }

    /** Сводка: сколько раз умирали и от чего чаще всего. */
    private static final class DeathStats extends UiElement {
        private final String line1;
        private final String line2;

        DeathStats(int w) {
            this.size(w, 30);
            List<Notepad.Death> deaths = Notepad.deaths();
            Map<String, Integer> causes = new HashMap<>();
            String today = Notepad.now().substring(0, 5);
            int todayCount = 0;
            for (Notepad.Death d : deaths) {
                String c = d.cause.isEmpty() ? "unknown" : d.cause.replaceAll("^\\S+\\s", "");
                causes.merge(c, 1, Integer::sum);
                if (d.time.startsWith(today)) {
                    todayCount++;
                }
            }
            String top = causes.entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse("-");
            this.line1 = net.developer.chromavisuals.Translations.ui("Deaths") + ": " + deaths.size() + "   ·   " + net.developer.chromavisuals.Translations.ui("today") + ": " + todayCount;
            this.line2 = net.developer.chromavisuals.Translations.ui("Most often:") + " " + top;
        }

        @Override
        public void render(GuiGraphicsExtractor g, Font font, float dt) {
            UiTheme.rrect(g, this.x, this.y, this.w, this.h, 6, UiTheme.withAlpha(UiTheme.DANGER, 0.12f));
            UiTheme.textBold(g, font, this.line1, this.x + 9, this.y + 5, UiTheme.TEXT);
            UiTheme.textFit(g, font, this.line2, this.x + 9, this.y + 17, this.w - 18, UiTheme.TEXT_DIM);
        }
    }

    private final class NavItem extends UiElement {
        private final int index;

        NavItem(int index) {
            this.index = index;
        }

        @Override
        public void render(GuiGraphicsExtractor g, Font font, float dt) {
            boolean sel = page == this.index;
            if (sel) {
                UiTheme.rrect(g, this.x, this.y, this.w, this.h, 6, 0xFF1D1F30);
                UiTheme.rrectBorder(g, this.x, this.y, this.w, this.h, 6, UiTheme.BORDER);
                UiTheme.rrect(g, this.x, this.y + 3, 3, this.h - 6, 1, UiTheme.accent());
            } else if (this.hoverAnim > 0.01f) {
                UiTheme.rrect(g, this.x, this.y, this.w, this.h, 6, UiTheme.withAlpha(0xFFFFFFFF, 0.05f * this.hoverAnim));
            }
            int color = sel ? UiTheme.TEXT : UiTheme.lerpColor(UiTheme.TEXT_DIM, UiTheme.TEXT, this.hoverAnim);
            int count = switch (this.index) {
                case NOTES -> Notepad.notes().size();
                case TODO -> Notepad.todos().size() - doneCount();
                case PLACES -> Notepad.places().size();
                default -> Notepad.deaths().size();
            };
            UiTheme.text(g, font, net.developer.chromavisuals.Translations.ui(PAGES[this.index]), this.x + 12, this.y + (this.h - font.lineHeight) / 2 + 1, color);
            if (count > 0) {
                String c = String.valueOf(count);
                int cw = ModFont.width(font, c) + 8;
                UiTheme.rrect(g, this.x + this.w - cw - 6, this.y + 4, cw, 14, 7, UiTheme.withAlpha(UiTheme.accent(), 0.28f));
                UiTheme.textCentered(g, font, c, this.x + this.w - 6 - cw / 2, this.y + 7, UiTheme.accentLight());
            }
        }

        @Override
        public boolean mouseClicked(double mx, double my, int button) {
            if (button != 0) {
                return false;
            }
            playClick();
            NotepadScreen.this.open(this.index);
            return true;
        }
    }
}
