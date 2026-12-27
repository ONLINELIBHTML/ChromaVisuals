package net.developer.chromavisuals.client.gui.components;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.List;

/**
 * Область с плавной вертикальной прокруткой. Элементы создаются один раз и
 * сдвигаются на текущее смещение; всё, что выходит за границы, обрезается
 * scissor'ом, а клики вне области игнорируются.
 */
public final class ScrollView {

    public int x;
    public int y;
    public int w;
    public int h;

    private final List<UiElement> items = new ArrayList<>();
    private float scroll;
    private float target;
    private int contentH;
    private UiElement pressed;
    private boolean draggingBar;
    private double barGrabOffset;

    public void setBounds(int x, int y, int w, int h) {
        this.x = x;
        this.y = y;
        this.w = w;
        this.h = h;
    }

    /** Move the viewport without losing scroll, focus or child hitboxes between frames. */
    public void translate(int dx, int dy) {
        this.x += dx;
        this.y += dy;
        for (UiElement item : this.items) {
            item.x += dx;
            item.y += dy;
        }
    }

    public void clear() {
        this.items.clear();
        this.contentH = 0;
        this.pressed = null;
        this.draggingBar = false;
    }

    public void resetScroll() {
        this.restoreOffset(0);
    }

    /** Capture what is on screen now, not the destination of an unfinished wheel animation. */
    public int visibleOffset() {
        return Math.round(this.scroll);
    }

    /** Restore after rebuilding the viewport; the new content may be shorter than before. */
    public void restoreOffset(int pixels) {
        this.scroll = this.target = Math.clamp(pixels, 0, this.maxScroll());
    }

    public void add(UiElement element, int relX, int relY) {
        element.relX = relX;
        element.relY = relY;
        this.items.add(element);
        this.contentH = Math.max(this.contentH, relY + element.h);
    }

    /** Содержимое не короче этой высоты (для фона, размер которого известен позже). */
    public void extendTo(int bottom) {
        this.contentH = Math.max(this.contentH, bottom);
    }

    public void addPadding(int extra) {
        this.contentH += extra;
    }

    public int contentHeight() {
        return this.contentH;
    }

    private int maxScroll() {
        return Math.max(0, this.contentH - this.h);
    }

    public boolean contains(double mx, double my) {
        return mx >= this.x && mx < this.x + this.w && my >= this.y && my < this.y + this.h;
    }

    public void update(float dt, double mx, double my, boolean allowHover) {
        this.target = Math.max(0f, Math.min(this.target, this.maxScroll()));
        this.scroll = UiTheme.approach(this.scroll, this.target, dt, 20f);

        if (Math.abs(this.scroll - this.target) < 0.3f) {
            this.scroll = this.target;
        }

        int offset = Math.round(this.scroll);
        boolean inside = allowHover && this.contains(mx, my) && !this.draggingBar;
        UiElement top = null;

        for (UiElement e : this.items) {
            e.x = this.x + e.relX;
            e.y = this.y + e.relY - offset;
        }

        if (inside) {
            for (int i = this.items.size() - 1; i >= 0; i--) {
                UiElement e = this.items.get(i);
                if (e.visible && e.contains(mx, my)) {
                    top = e;
                    break;
                }
            }
        }

        for (UiElement e : this.items) {
            boolean hov = this.pressed != null ? e == this.pressed : e == top;
            e.update(dt, hov, mx, my);
        }
    }

    /** Текст подсказки элемента под курсором (если он достаточно долго под ним). */
    public String hoveredTooltip() {
        for (UiElement e : this.items) {
            String t = e.tooltipText();
            if (t != null && !t.isEmpty()) {
                return t;
            }
        }
        return null;
    }

    public void render(GuiGraphicsExtractor g, Font font, float dt) {
        g.enableScissor(this.x, this.y, this.x + this.w, this.y + this.h);

        for (UiElement e : this.items) {
            if (!e.visible || e.y + e.h < this.y || e.y > this.y + this.h) {
                continue;
            }
            // Каждая карточка - свой слой: игра ищет пересечения только внутри слоя,
            // иначе на каждый элемент перебирались все предыдущие и меню сильно просаживало FPS
            g.nextStratum();
            e.render(g, font, dt);
        }

        g.disableScissor();
        this.renderScrollbar(g);
    }

    private int barHeight() {
        return Math.max(18, Math.round((float) this.h * this.h / Math.max(this.h, this.contentH)));
    }

    private int barY() {
        int max = this.maxScroll();
        if (max <= 0) {
            return this.y;
        }
        return this.y + Math.round((this.h - this.barHeight()) * (this.scroll / max));
    }

    public void renderScrollbar(GuiGraphicsExtractor g) {
        if (this.maxScroll() <= 0) {
            return;
        }

        int bx = this.x + this.w + 3;
        int bh = this.barHeight();
        int by = this.barY();

        UiTheme.rrect(g, bx, this.y, 3, this.h, 1, 0x22FFFFFF);
        UiTheme.rrect(g, bx, by, 3, bh, 1, this.draggingBar ? UiTheme.accentLight() : 0x77FFFFFF);
    }

    public boolean mouseClicked(double mx, double my, int button) {
        // Полоса прокрутки (чуть шире визуальной, чтобы легче попасть)
        if (this.maxScroll() > 0 && button == 0 && mx >= this.x + this.w && mx <= this.x + this.w + 9
                && my >= this.y && my < this.y + this.h) {
            int by = this.barY();
            int bh = this.barHeight();
            this.draggingBar = true;
            this.barGrabOffset = my >= by && my <= by + bh ? my - by : bh / 2.0;
            this.dragBarTo(my);
            return true;
        }

        if (!this.contains(mx, my)) {
            return false;
        }

        for (int i = this.items.size() - 1; i >= 0; i--) {
            UiElement e = this.items.get(i);

            if (e.visible && e.enabled && e.contains(mx, my)) {
                if (e.mouseClicked(mx, my, button)) {
                    this.pressed = e;
                    return true;
                }
                return false;
            }
        }

        return false;
    }

    public boolean mouseReleased(double mx, double my, int button) {
        boolean handled = false;

        if (this.draggingBar) {
            this.draggingBar = false;
            handled = true;
        }

        if (this.pressed != null) {
            this.pressed.mouseReleased(mx, my, button);
            this.pressed = null;
            handled = true;
        }

        return handled;
    }

    public boolean mouseDragged(double mx, double my, int button) {
        if (this.draggingBar) {
            this.dragBarTo(my);
            return true;
        }

        if (this.pressed != null) {
            return this.pressed.mouseDragged(mx, my, button);
        }

        return false;
    }

    private void dragBarTo(double my) {
        int max = this.maxScroll();
        int free = this.h - this.barHeight();

        if (max <= 0 || free <= 0) {
            return;
        }

        double t = (my - this.barGrabOffset - this.y) / free;
        float value = (float) (Math.max(0.0, Math.min(1.0, t)) * max);
        this.target = value;
        this.scroll = value;
    }

    public boolean mouseScrolled(double mx, double my, double amount) {
        if (!this.contains(mx, my) && !(mx >= this.x + this.w && mx <= this.x + this.w + 9 && my >= this.y && my < this.y + this.h)) {
            return false;
        }

        if (this.maxScroll() <= 0) {
            return false;
        }

        this.target = Math.max(0f, Math.min(this.maxScroll(), this.target - (float) amount * 34f));
        return true;
    }
}
