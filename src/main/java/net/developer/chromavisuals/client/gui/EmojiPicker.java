package net.developer.chromavisuals.client.gui;

import net.developer.chromavisuals.Translations;
import net.developer.chromavisuals.client.ModFont;
import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;

/**
 * Панель эмодзи в чате: кнопка справа над строкой ввода открывает сетку символов,
 * клик вставляет символ в сообщение. Видна только пока открыт чат.
 */
public final class EmojiPicker {

    public static final String[] SYMBOLS = {
            "❤", "♥", "★", "☆", "✔", "✖", "☺", "☹", "☻", "♡",
            "☀", "☁", "☂", "☃", "❄", "⚡", "☄", "✿", "❀", "✾",
            "♪", "♫", "♬", "☠", "⚔", "🗡", "🏹", "⛏", "🛡", "⚒",
            "➜", "➤", "⇒", "↑", "↓", "←", "→", "↔", "⟳", "✚",
            "☮", "☯", "✌", "☝", "✍", "✉", "☎", "⌚", "⌛", "⚠",
            "♠", "♣", "♦", "♛", "♚", "⚑", "⚐", "∞", "♻", "✪",
            "★彡", "ツ", "シ", "Ü", "ᵔᴥᵔ", "ʕ•ᴥ•ʔ", "(•◡•)/", "¯\\_(ツ)_/¯", "( ͡° ͜ʖ ͡°)", "(╯°□°)╯︵ ┻━┻"
    };

    private static final int COLS = 12;
    private static final int FACES_PER_ROW = 3;
    private static final int CELL = 15;

    private static boolean open;
    private static int hovered = -1;

    private EmojiPicker() {
    }

    private static boolean enabled() {
        return net.developer.chromavisuals.module.qol.QolPack2Modules.ChatEmojisModule.pickerEnabled();
    }

    private static int buttonX(int w) {
        return w - 18;
    }

    private static int buttonY(int h) {
        return h - 32;
    }

    /** Ширина ячейки: короткие символы - одна ячейка, смайлики-рожицы занимают всю строку по половинам. */
    private static int rows() {
        return (SYMBOLS.length + COLS - 1) / COLS;
    }

    private static int panelW() {
        return COLS * CELL + 8;
    }

    private static int panelH() {
        return rows() * CELL + 20;
    }

    private static int panelX(int w) {
        return w - panelW() - 4;
    }

    private static int panelY(int h) {
        return buttonY(h) - panelH() - 4;
    }

    /** Индекс символа под курсором или -1. Последняя строка (рожицы) идёт по 2 в ряд. */
    private static int cellAt(int w, int h, double mx, double my) {
        int px = panelX(w) + 4;
        int py = panelY(h) + 16;
        int full = SYMBOLS.length - 10;
        for (int i = 0; i < SYMBOLS.length; i++) {
            int[] r = cellRect(i, px, py, full);
            if (mx >= r[0] && mx < r[0] + r[2] && my >= r[1] && my < r[1] + r[3]) {
                return i;
            }
        }
        return -1;
    }

    private static int[] cellRect(int i, int px, int py, int full) {
        if (i < full) {
            return new int[]{px + (i % COLS) * CELL, py + (i / COLS) * CELL, CELL, CELL};
        }
        // рожицы: по три в строке
        int j = i - full;
        int baseRow = (full + COLS - 1) / COLS;
        int part = COLS * CELL / FACES_PER_ROW;
        return new int[]{px + (j % FACES_PER_ROW) * part, py + (baseRow + j / FACES_PER_ROW) * CELL, part, CELL};
    }

    private static int totalRows() {
        int full = SYMBOLS.length - 10;
        return (full + COLS - 1) / COLS + (10 + FACES_PER_ROW - 1) / FACES_PER_ROW;
    }

    public static void render(ChatScreen screen, GuiGraphicsExtractor g, int mouseX, int mouseY) {
        if (!enabled()) {
            open = false;
            return;
        }
        Font font = Minecraft.getInstance().font;
        int w = screen.width;
        int h = screen.height;
        int bx = buttonX(w);
        int by = buttonY(h);
        boolean overBtn = mouseX >= bx && mouseX < bx + 14 && mouseY >= by && mouseY < by + 14;
        UiTheme.rrect(g, bx, by, 14, 14, 4, open ? UiTheme.accent() : overBtn ? 0xD0303448 : 0xB0181B2B);
        ModFont.draw(g, font, "☺", bx + 7 - ModFont.width(font, "☺") / 2, by + 3, 0xFFFFFFFF, false);

        hovered = -1;
        if (!open) {
            return;
        }
        int pw = panelW();
        int ph = totalRows() * CELL + 20;
        int px = panelX(w);
        int py = by - ph - 4;
        UiTheme.rrect(g, px, py, pw, ph, 6, 0xEE10121C);
        UiTheme.rrectBorder(g, px, py, pw, ph, 6, UiTheme.withAlpha(UiTheme.accent(), 0.6f));
        ModFont.draw(g, font, Translations.ui("Emoji: click to insert"), px + 6, py + 5, 0xFFA4A9C0, false);
        int full = SYMBOLS.length - 10;
        int gx = px + 4;
        int gy = py + 16;
        for (int i = 0; i < SYMBOLS.length; i++) {
            int[] r = cellRect(i, gx, gy, full);
            boolean over = mouseX >= r[0] && mouseX < r[0] + r[2] && mouseY >= r[1] && mouseY < r[1] + r[3];
            if (over) {
                hovered = i;
                UiTheme.rrect(g, r[0], r[1], r[2], r[3], 3, UiTheme.withAlpha(UiTheme.accent(), 0.45f));
            }
            String s = SYMBOLS[i];
            int tw = ModFont.width(font, s);
            ModFont.draw(g, font, s, r[0] + r[2] / 2 - tw / 2, r[1] + 3, 0xFFFFFFFF, false);
        }
    }

    /** Клик в чате: true, если клик по кнопке или панели (дальше его не передаём). */
    public static boolean click(ChatScreen screen, double mx, double my) {
        if (!enabled()) {
            return false;
        }
        int w = screen.width;
        int h = screen.height;
        int bx = buttonX(w);
        int by = buttonY(h);
        if (mx >= bx && mx < bx + 14 && my >= by && my < by + 14) {
            open = !open;
            return true;
        }
        if (!open) {
            return false;
        }
        int ph = totalRows() * CELL + 20;
        int px = panelX(w);
        int py = by - ph - 4;
        if (mx >= px && mx < px + panelW() && my >= py && my < py + ph) {
            int full = SYMBOLS.length - 10;
            for (int i = 0; i < SYMBOLS.length; i++) {
                int[] r = cellRect(i, px + 4, py + 16, full);
                if (mx >= r[0] && mx < r[0] + r[2] && my >= r[1] && my < r[1] + r[3]) {
                    screen.insertText(SYMBOLS[i], false);
                    return true;
                }
            }
            return true;
        }
        return false;
    }
}
