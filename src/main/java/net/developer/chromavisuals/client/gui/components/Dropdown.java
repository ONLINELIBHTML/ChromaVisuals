package net.developer.chromavisuals.client.gui.components;

import net.developer.chromavisuals.client.ModFont;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.lwjgl.glfw.GLFW;

import java.util.function.IntConsumer;

/**
 * Всплывающий список (поповер) для ComboBox. Одновременно открыт максимум один - он
 * рисуется поверх всего окна и первым получает мышь и клавиатуру (см. MenuScreenBase).
 * Открывается под полем (или над ним, если снизу не хватает места), плавно появляется,
 * прокручивается колесом, управляется стрелками / Enter / Esc.
 */
public final class Dropdown {

    private static final int ITEM_H = 16;
    private static final int MAX_VISIBLE = 8;
    private static final int PAD = 3;

    private static Dropdown open;

    /** Размер экрана в координатах меню (задаёт MenuScreenBase с учётом своего масштаба). */
    public static int screenW = 640;
    public static int screenH = 360;

    private final String[] options;
    private final IntConsumer onPick;
    private final int selected;
    private int x;
    private int y;
    private final int w;
    private final int h;
    private final int visibleRows;
    private final boolean upward;
    private int scroll;
    private int highlight;
    // Rendering a stationary pointer must not steal keyboard selection.
    private boolean pointerKnown;
    private int pointerX;
    private int pointerY;
    private float anim;
    private long lastNanos;

    private Dropdown(String[] options, int selected, int anchorX, int anchorY, int anchorW, int anchorH,
                     IntConsumer onPick) {
        this.options = options;
        this.selected = selected;
        this.onPick = onPick;
        this.highlight = Math.max(0, Math.min(options.length - 1, selected));

        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;
        int screenH = Dropdown.screenH;
        int screenW = Dropdown.screenW;

        int widest = 0;
        for (String o : options) {
            widest = Math.max(widest, UiTheme.width(font, o));
        }

        this.w = Math.min(screenW - 8, Math.max(anchorW, widest + 34));
        int visible = Math.min(Math.min(MAX_VISIBLE, options.length),
                Math.max(1, (screenH - 8 - PAD * 2) / ITEM_H));
        this.visibleRows = visible;
        this.h = visible * ITEM_H + PAD * 2;

        int below = anchorY + anchorH + 3;
        this.upward = below + this.h > screenH - 4 && anchorY - 3 - this.h >= 4;
        this.y = this.upward ? anchorY - 3 - this.h : Math.max(4, Math.min(below, screenH - 4 - this.h));
        this.x = Math.max(4, Math.min(anchorX + anchorW - this.w, screenW - 4 - this.w));

        // Выбранный пункт сразу виден
        this.scroll = Math.max(0, Math.min(this.highlight - visible / 2, options.length - visible));
    }

    public static void show(String[] options, int selected, int anchorX, int anchorY, int anchorW, int anchorH,
                            IntConsumer onPick) {
        open = options.length == 0 ? null : new Dropdown(options, selected, anchorX, anchorY, anchorW, anchorH, onPick);
    }

    public static boolean isOpen() {
        return open != null;
    }

    public static void close() {
        open = null;
    }

    /** Открыт ли список, привязанный к этому обработчику (для стрелки "вверх/вниз" у поля). */
    public static boolean isOpenFor(IntConsumer onPick) {
        return open != null && open.onPick == onPick;
    }

    public static boolean contains(double mx, double my) {
        return open != null && mx >= open.x && mx < open.x + open.w && my >= open.y && my < open.y + open.h;
    }

    public static void render(GuiGraphicsExtractor g, Font font, int mouseX, int mouseY) {
        Dropdown d = open;
        if (d == null) {
            return;
        }

        long now = System.nanoTime();
        float dt = d.lastNanos == 0 ? 0.016f : Math.min(0.05f, (now - d.lastNanos) / 1e9f);
        d.lastNanos = now;
        d.anim = Math.min(1f, d.anim + dt * 9f);
        float e = 1f - (1f - d.anim) * (1f - d.anim);

        int visible = d.visibleRows;
        int shownH = Math.max(ITEM_H, Math.round(d.h * (0.6f + 0.4f * e)));
        int top = d.upward ? d.y + d.h - shownH : d.y;

        boolean pointerMoved = d.pointerKnown && (mouseX != d.pointerX || mouseY != d.pointerY);
        d.pointerKnown = true;
        d.pointerX = mouseX;
        d.pointerY = mouseY;
        if (pointerMoved) {
            int hit = d.hitRow(mouseX, mouseY);
            if (hit >= 0) d.highlight = hit;
        }

        g.nextStratum();
        float oldFade = UiTheme.fade;
        UiTheme.fade = oldFade * e;

        try {
            UiTheme.shadow(g, d.x, top, d.w, shownH, 6, 8, 90);
            UiTheme.rrect(g, d.x, top, d.w, shownH, 6, 0xFF121522);
            UiTheme.rrectBorder(g, d.x, top, d.w, shownH, 6, UiTheme.withAlpha(UiTheme.accent(), 0.55f));

            g.enableScissor(d.x, top + 1, d.x + d.w, top + shownH - 1);

            for (int i = 0; i < visible; i++) {
                int idx = d.scroll + i;
                if (idx >= d.options.length) {
                    break;
                }

                int iy = d.y + PAD + i * ITEM_H;
                boolean hl = idx == d.highlight;
                boolean sel = idx == d.selected;

                if (hl) {
                    UiTheme.rrect(g, d.x + PAD, iy, d.w - PAD * 2, ITEM_H, 4, UiTheme.withAlpha(UiTheme.accent(), 0.30f));
                }
                if (sel) {
                    UiTheme.rrect(g, d.x + PAD + 2, iy + 4, 2, ITEM_H - 8, 1, UiTheme.accent());
                }

                int color = sel ? UiTheme.accentLight() : hl ? UiTheme.TEXT : UiTheme.TEXT_DIM;
                UiTheme.textFit(g, font, d.options[idx], d.x + PAD + 9, iy + (ITEM_H - font.lineHeight) / 2 + 1,
                        d.w - PAD * 2 - 22, color);

                if (sel) {
                    // Галочка у выбранного
                    int cx = d.x + d.w - PAD - 9;
                    int cy = iy + ITEM_H / 2;
                    UiTheme.line(g, cx - 3f, cy, cx - 1f, cy + 2f, 1.3f, UiTheme.accentLight());
                    UiTheme.line(g, cx - 1f, cy + 2f, cx + 3f, cy - 2.5f, 1.3f, UiTheme.accentLight());
                }
            }

            g.disableScissor();

            // Полоса прокрутки, если пунктов больше, чем помещается
            if (d.options.length > visible) {
                int trackH = d.h - PAD * 2;
                int barH = Math.max(10, trackH * visible / d.options.length);
                int barY = d.y + PAD + (trackH - barH) * d.scroll / Math.max(1, d.options.length - visible);
                UiTheme.rrect(g, d.x + d.w - 3, barY, 2, barH, 1, 0x66FFFFFF);
            }
        } finally {
            UiTheme.fade = oldFade;
        }
    }

    /** Клик при открытом списке: внутри - выбор, снаружи - закрытие. Всегда поглощается. */
    public static boolean mouseClicked(double mx, double my, int button) {
        Dropdown d = open;
        if (d == null) {
            return false;
        }

        if (contains(mx, my)) {
            int idx = d.hitRow(mx, my);
            if (button == 0 && idx >= 0) d.pick(idx);
            return true;
        }

        close();
        return true;
    }

    public static boolean mouseScrolled(double mx, double my, double amount) {
        Dropdown d = open;
        if (d == null) {
            return false;
        }

        if (!contains(mx, my)) {
            close(); // содержимое под списком сдвинется - список был бы "оторван" от поля
            return false;
        }

        int visible = d.visibleRows;
        int previousScroll = d.scroll;
        d.scroll = Math.clamp(d.scroll - (int) Math.signum(amount), 0, d.options.length - visible);
        if (d.scroll != previousScroll) {
            // An intentional mouse wheel action resumes mouse navigation, even without cursor motion.
            int hit = d.hitRow(mx, my);
            d.highlight = hit >= 0 ? hit : Math.clamp(d.highlight, d.scroll, d.scroll + visible - 1);
        }
        return true;
    }

    public static boolean keyPressed(int key) {
        Dropdown d = open;
        if (d == null) {
            return false;
        }

        int visible = d.visibleRows;

        switch (key) {
            case GLFW.GLFW_KEY_ESCAPE -> close();
            case GLFW.GLFW_KEY_DOWN -> d.highlight = Math.min(d.options.length - 1, d.highlight + 1);
            case GLFW.GLFW_KEY_UP -> d.highlight = Math.max(0, d.highlight - 1);
            case GLFW.GLFW_KEY_HOME -> d.highlight = 0;
            case GLFW.GLFW_KEY_END -> d.highlight = d.options.length - 1;
            case GLFW.GLFW_KEY_PAGE_UP -> d.highlight = Math.max(0, d.highlight - visible);
            case GLFW.GLFW_KEY_PAGE_DOWN -> d.highlight = Math.min(d.options.length - 1, d.highlight + visible);
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER, GLFW.GLFW_KEY_SPACE -> d.pick(d.highlight);
            default -> {
                return true; // остальные клавиши не уходят в меню, пока список открыт
            }
        }

        if (d.highlight < d.scroll) {
            d.scroll = d.highlight;
        } else if (d.highlight >= d.scroll + visible) {
            d.scroll = d.highlight - visible + 1;
        }
        return true;
    }

    /** Padding, scrollbars and rows still hidden by the opening animation are not options. */
    private int hitRow(double mx, double my) {
        if (mx < this.x + PAD || mx >= this.x + this.w - PAD
                || my < this.y + PAD || my >= this.y + PAD + this.visibleRows * ITEM_H) return -1;
        float e = 1f - (1f - this.anim) * (1f - this.anim);
        int shown = Math.max(ITEM_H, Math.round(this.h * (0.6f + 0.4f * e)));
        int top = this.upward ? this.y + this.h - shown : this.y;
        if (my < top + 1 || my >= top + shown - 1) return -1;
        int row = (int)((my - this.y - PAD) / ITEM_H);
        int index = this.scroll + row;
        return index >= 0 && index < this.options.length ? index : -1;
    }

    private void pick(int index) {
        close();
        UiElement.playClick();
        this.onPick.accept(index);
    }
}
