package net.developer.chromavisuals.client.gui.components;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;

/**
 * Базовый элемент интерфейса мода. Не наследует ванильные виджеты: вся логика
 * ввода и отрисовки в нашем коде, поэтому нет скрытых зависимостей от
 * внутренностей Screen (фокус, пересборка, навигация табом).
 */
public abstract class UiElement {

    /** Абсолютные координаты на экране (обновляются при раскладке/прокрутке). */
    public int x;
    public int y;
    public int w;
    public int h;

    /** Координаты внутри области прокрутки (до учёта прокрутки). */
    public int relX;
    public int relY;

    public boolean visible = true;
    public boolean enabled = true;

    protected boolean hovered;
    protected double mouseX;
    protected double mouseY;
    protected float hoverAnim;
    protected float hoverTime;
    protected String tooltip;
    private String clippedText;

    public UiElement size(int w, int h) {
        this.w = w;
        this.h = h;
        return this;
    }

    public UiElement tooltip(String text) {
        this.tooltip = text;
        return this;
    }

    /** Keep full display text accessible when the current layout has to ellipsize it. */
    protected final void clippedTooltip(String fullText) {
        this.clippedText = fullText;
    }

    public String tooltipText() {
        if (!this.hovered || this.hoverTime <= 0.4f) return null;
        if (this.clippedText == null || this.clippedText.isBlank()) return this.tooltip;
        if (this.tooltip == null || this.tooltip.isBlank()) return this.clippedText;
        String help = net.developer.chromavisuals.Translations.uiDraw(this.tooltip);
        return this.clippedText.equals(help) ? help : this.clippedText + "  ·  " + help;
    }

    public boolean contains(double mx, double my) {
        return mx >= this.x && mx < this.x + this.w && my >= this.y && my < this.y + this.h;
    }

    /** Вызывается каждый кадр до отрисовки. */
    public void update(float dt, boolean hovered, double mx, double my) {
        this.mouseX = mx;
        this.mouseY = my;
        this.hovered = hovered && this.enabled && this.visible;
        this.hoverAnim = UiTheme.approach(this.hoverAnim, this.hovered ? 1f : 0f, dt, 18f);
        this.hoverTime = this.hovered ? this.hoverTime + dt : 0f;
    }

    public abstract void render(GuiGraphicsExtractor g, Font font, float dt);

    public boolean mouseClicked(double mx, double my, int button) {
        return false;
    }

    public boolean mouseReleased(double mx, double my, int button) {
        return false;
    }

    public boolean mouseDragged(double mx, double my, int button) {
        return false;
    }

    protected static void playClick() {
        AbstractWidget.playButtonClickSound(Minecraft.getInstance().getSoundManager());
    }
}
