package net.developer.chromavisuals.client.gui.components;

import net.developer.chromavisuals.ModConfig;

import net.developer.chromavisuals.client.ModFont;
import net.developer.chromavisuals.api.module.ColorSetting;
import net.developer.chromavisuals.api.module.KeybindSetting;
import net.developer.chromavisuals.api.module.Module;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.lwjgl.glfw.GLFW;

import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

/** Набор готовых элементов меню: переключатели, слайдеры, кнопки, карточки модулей. */
public final class Widgets {

    private Widgets() {
    }

    public enum Icon {
        CLOSE, BACK, SLIDERS, SEARCH
    }

    public static void drawIcon(GuiGraphicsExtractor g, Icon icon, int cx, int cy, int color) {
        switch (icon) {
            case CLOSE -> {
                UiTheme.line(g, cx - 3.5f, cy - 3.5f, cx + 3.5f, cy + 3.5f, 1.3f, color);
                UiTheme.line(g, cx - 3.5f, cy + 3.5f, cx + 3.5f, cy - 3.5f, 1.3f, color);
            }
            case BACK -> {
                UiTheme.line(g, cx + 2f, cy - 4f, cx - 2f, cy, 1.4f, color);
                UiTheme.line(g, cx - 2f, cy, cx + 2f, cy + 4f, 1.4f, color);
            }
            case SLIDERS -> {
                UiTheme.fill(g, cx - 5, cy - 4, cx + 6, cy - 3, color);
                UiTheme.fill(g, cx - 5, cy, cx + 6, cy + 1, color);
                UiTheme.fill(g, cx - 5, cy + 4, cx + 6, cy + 5, color);
                UiTheme.rrect(g, cx - 4, cy - 6, 4, 5, 2, color);
                UiTheme.rrect(g, cx + 1, cy - 2, 4, 5, 2, color);
                UiTheme.rrect(g, cx - 3, cy + 2, 4, 5, 2, color);
            }
            case SEARCH -> {
                UiTheme.rrectBorder(g, cx - 5, cy - 5, 9, 9, 4, color);
                UiTheme.line(g, cx + 2.5f, cy + 2.5f, cx + 6f, cy + 6f, 1.4f, color);
            }
        }
    }

    private static void circle(GuiGraphicsExtractor g, float cx, float cy, float r, float t, int color, float from, float to) {
        int steps = 14;
        for (int i = 0; i < steps; i++) {
            double a0 = Math.toRadians(from + (to - from) * i / steps);
            double a1 = Math.toRadians(from + (to - from) * (i + 1) / steps);
            UiTheme.line(g, cx + (float) Math.cos(a0) * r, cy + (float) Math.sin(a0) * r,
                    cx + (float) Math.cos(a1) * r, cy + (float) Math.sin(a1) * r, t, color);
        }
    }

    /** Маленькая иконка вкладки (≈10×10), рисуется линиями - не зависит от шрифта и текстур. */
    public static void drawCategoryIcon(GuiGraphicsExtractor g, net.developer.chromavisuals.api.module.Category c,
                                        int cx, int cy, int color) {
        float t = 1.1f;
        switch (c) {
            case ACTIVE -> { // молния
                UiTheme.line(g, cx + 1.5f, cy - 5f, cx - 2.5f, cy + 0.5f, t, color);
                UiTheme.line(g, cx - 2.5f, cy + 0.5f, cx + 2.5f, cy - 0.5f, t, color);
                UiTheme.line(g, cx + 2.5f, cy - 0.5f, cx - 1.5f, cy + 5f, t, color);
            }
            case FAVORITES -> drawStar(g, cx, cy, color, false);
            case VISUALS -> { // глаз
                circle(g, cx, cy + 3.5f, 6.5f, t, color, 212, 328);
                circle(g, cx, cy - 3.5f, 6.5f, t, color, 32, 148);
                UiTheme.rrect(g, cx - 1, cy - 1, 3, 3, 1, color);
            }
            case HUD -> { // окно с панелями
                UiTheme.rrectBorder(g, cx - 5, cy - 4, 11, 9, 2, color);
                UiTheme.fill(g, cx - 3, cy - 2, cx, cy - 1, color);
                UiTheme.fill(g, cx - 3, cy + 1, cx + 3, cy + 2, color);
            }
            case ASSIST -> { // "i" в круге
                circle(g, cx, cy, 5f, t, color, 0, 360);
                UiTheme.fill(g, cx, cy - 3, cx + 1, cy - 2, color);
                UiTheme.fill(g, cx, cy - 1, cx + 1, cy + 3, color);
            }
            case PVP -> { // меч
                UiTheme.line(g, cx - 4f, cy + 4f, cx + 4.5f, cy - 4.5f, 1.3f, color);
                UiTheme.line(g, cx - 4f, cy + 1f, cx - 1f, cy + 4f, t, color);
            }
            case OVERVIEW -> { // камера
                UiTheme.rrectBorder(g, cx - 5, cy - 3, 11, 8, 2, color);
                circle(g, cx + 0.5f, cy + 1f, 2f, t, color, 0, 360);
                UiTheme.fill(g, cx - 2, cy - 5, cx + 2, cy - 3, color);
            }
            case WORLD -> { // глобус
                circle(g, cx, cy, 5f, t, color, 0, 360);
                UiTheme.line(g, cx - 5f, cy, cx + 5f, cy, t, color);
                UiTheme.line(g, cx, cy - 5f, cx, cy + 5f, t, color);
            }
            case EFFECTS -> { // искра
                UiTheme.line(g, cx, cy - 5f, cx, cy + 5f, t, color);
                UiTheme.line(g, cx - 5f, cy, cx + 5f, cy, t, color);
                UiTheme.line(g, cx - 2.5f, cy - 2.5f, cx + 2.5f, cy + 2.5f, t, color);
                UiTheme.line(g, cx - 2.5f, cy + 2.5f, cx + 2.5f, cy - 2.5f, t, color);
            }
            case PERFORMANCE -> { // спидометр
                circle(g, cx, cy + 2f, 5f, t, color, 180, 360);
                UiTheme.line(g, cx, cy + 2f, cx + 3f, cy - 2f, t, color);
            }
            case BUILD -> { // кирпичики
                UiTheme.rrectBorder(g, cx - 5, cy, 5, 5, 1, color);
                UiTheme.rrectBorder(g, cx + 1, cy, 5, 5, 1, color);
                UiTheme.rrectBorder(g, cx - 2, cy - 5, 5, 5, 1, color);
            }
            case MEDIA -> { // плёнка с кнопкой "play"
                UiTheme.rrectBorder(g, cx - 5, cy - 4, 11, 9, 2, color);
                UiTheme.line(g, cx - 1.5f, cy - 2f, cx - 1.5f, cy + 2.5f, t, color);
                UiTheme.line(g, cx - 1.5f, cy - 2f, cx + 2.5f, cy + 0.25f, t, color);
                UiTheme.line(g, cx - 1.5f, cy + 2.5f, cx + 2.5f, cy + 0.25f, t, color);
            }
            case CHAT -> { // облачко сообщения
                UiTheme.rrectBorder(g, cx - 5, cy - 4, 11, 8, 3, color);
                UiTheme.line(g, cx - 2f, cy + 3.5f, cx - 3.5f, cy + 6f, t, color);
                UiTheme.fill(g, cx - 2, cy - 1, cx - 1, cy, color);
                UiTheme.fill(g, cx, cy - 1, cx + 1, cy, color);
                UiTheme.fill(g, cx + 2, cy - 1, cx + 3, cy, color);
            }
            case UTILITY -> { // гаечный ключ
                UiTheme.line(g, cx - 4f, cy + 4f, cx + 1.5f, cy - 1.5f, 1.4f, color);
                circle(g, cx + 2.5f, cy - 2.5f, 2.6f, t, color, 100, 350);
            }
            case SETTINGS -> { // шестерёнка
                circle(g, cx, cy, 3.2f, 1.6f, color, 0, 360);
                for (int i = 0; i < 6; i++) {
                    double a = Math.PI / 3 * i;
                    UiTheme.line(g, cx + (float) Math.cos(a) * 3.5f, cy + (float) Math.sin(a) * 3.5f,
                            cx + (float) Math.cos(a) * 5.5f, cy + (float) Math.sin(a) * 5.5f, 1.5f, color);
                }
            }
            default -> UiTheme.rrect(g, cx - 2, cy - 2, 4, 4, 2, color);
        }
    }

    /** Переключатель в старом месте: теперь это чекбокс по центру отведённой области. */
    public static void drawSwitch(GuiGraphicsExtractor g, int x, int y, int w, int h, float t) {
        int s = h + 2;
        drawCheck(g, x + w - s, y + (h - s) / 2, s, t);
    }

    /** Чекбокс с крестиком: рамка, а при включении подсветка и X цвета темы. */
    public static void drawCheck(GuiGraphicsExtractor g, int x, int y, int s, float t) {
        int fill = UiTheme.lerpColor(0xFF0F111B, UiTheme.withAlpha(UiTheme.accent(), 0.28f), t);
        UiTheme.rrect(g, x, y, s, s, 3, fill);
        UiTheme.rrectBorder(g, x, y, s, s, 3, UiTheme.lerpColor(UiTheme.BORDER_STRONG, UiTheme.accentLight(), t));
        if (t > 0.02f) {
            float c = s / 2f;
            float r = s * 0.24f * (0.6f + 0.4f * t);
            int col = UiTheme.withAlpha(UiTheme.lerpColor(UiTheme.accentLight(), 0xFFFFFFFF, 0.25f), t);
            UiTheme.line(g, x + c - r, y + c - r, x + c + r, y + c + r, 1.4f, col);
            UiTheme.line(g, x + c - r, y + c + r, x + c + r, y + c - r, 1.4f, col);
        }
    }

    /** Карточка-панель с заголовком капсом и линией под ним (как блоки в современных меню). */
    public static final class Panel extends UiElement {
        public static final int HEADER = 28;
        private final String title;

        public Panel(String title, int width) {
            this.title = title == null ? "" : title.toUpperCase(Locale.ROOT);
            this.size(width, HEADER + 8);
        }

        @Override
        public void render(GuiGraphicsExtractor g, Font font, float dt) {
            UiTheme.rrect(g, this.x, this.y, this.w, this.h, 8, 0xC012141F);
            UiTheme.rrectBorder(g, this.x, this.y, this.w, this.h, 8, UiTheme.BORDER);
            if (!this.title.isEmpty()) {
                UiTheme.textBold(g, font, UiTheme.fit(font, this.title, this.w - 24), this.x + 12, this.y + 10, UiTheme.TEXT_DIM);
                UiTheme.fill(g, this.x + 12, this.y + HEADER - 5, this.x + this.w - 12, this.y + HEADER - 4, 0x1AFFFFFF);
            }
        }
    }

    private static int textY(Font font, int y, int h) {
        return y + (h - font.lineHeight) / 2 + 1;
    }

    public static final class Section extends UiElement {
        private final String title;

        public Section(String title, int width) {
            this.title = title.toUpperCase(Locale.ROOT);
            this.size(width, 17);
        }

        @Override
        public void render(GuiGraphicsExtractor g, Font font, float dt) {
            int ty = this.y + 5;
            UiTheme.fill(g, this.x + 2, ty, this.x + 4, ty + font.lineHeight - 1, UiTheme.accent());
            UiTheme.text(g, font, this.title, this.x + 9, ty, UiTheme.TEXT_DIM);
            int lineX = this.x + 9 + UiTheme.width(font, this.title) + 8;
            UiTheme.fill(g, lineX, ty + 4, this.x + this.w, ty + 5, 0x1AFFFFFF);
        }
    }

    public static final class TextBlock extends UiElement {
        private final List<String> lines;
        private final int color;

        public TextBlock(Font font, String text, int width, int color) {
            this.lines = UiTheme.wrap(font, text, width - 4, 6);
            this.color = color;
            this.size(width, Math.max(1, this.lines.size()) * (font.lineHeight + 2) + 6);
        }

        @Override
        public void render(GuiGraphicsExtractor g, Font font, float dt) {
            int ly = this.y + 3;
            for (String line : this.lines) {
                UiTheme.text(g, font, line, this.x + 2, ly, this.color);
                ly += font.lineHeight + 2;
            }
        }
    }

    public static final class Button extends UiElement {
        public static final int PRIMARY = 0;
        public static final int NEUTRAL = 1;
        public static final int DANGER = 2;

        private String label;
        private int style;
        private final Runnable action;
        private Icon icon;

        public Button(String label, int style, Runnable action) {
            this.label = label;
            this.style = style;
            this.action = action;
        }

        public Button icon(Icon icon) {
            this.icon = icon;
            return this;
        }

        public void setLabel(String label) {
            this.label = label;
        }

        public void setStyle(int style) {
            this.style = style;
        }

        @Override
        public void render(GuiGraphicsExtractor g, Font font, float dt) {
            int base = switch (this.style) {
                case PRIMARY -> UiTheme.accent();
                case DANGER -> 0xFF3A1D24;
                default -> UiTheme.CARD;
            };
            int hover = switch (this.style) {
                case PRIMARY -> UiTheme.lerpColor(UiTheme.accent(), 0xFFFFFFFF, 0.18f);
                case DANGER -> UiTheme.DANGER;
                default -> UiTheme.CARD_HOVER;
            };

            int fill = UiTheme.lerpColor(base, hover, this.hoverAnim);
            int border = this.style == PRIMARY
                    ? UiTheme.lerpColor(UiTheme.accentLight(), 0xFFFFFFFF, this.hoverAnim * 0.5f)
                    : UiTheme.lerpColor(UiTheme.BORDER, UiTheme.BORDER_STRONG, this.hoverAnim);

            if (!this.enabled) {
                fill = UiTheme.CARD;
                border = UiTheme.BORDER;
            }

            UiTheme.rrect(g, this.x, this.y, this.w, this.h, 5, fill);
            UiTheme.rrectBorder(g, this.x, this.y, this.w, this.h, 5, border);

            int color = this.enabled ? UiTheme.TEXT : UiTheme.TEXT_FAINT;
            int iconSpace = this.icon != null ? 14 : 0;
            String full = net.developer.chromavisuals.Translations.uiDraw(this.label);
            String text = UiTheme.fit(font, full, this.w - 12 - iconSpace);
            this.clippedTooltip(full.equals(text) ? null : full);
            int textW = ModFont.width(font, text);
            int startX = this.x + (this.w - textW - iconSpace) / 2;

            if (this.icon != null) {
                drawIcon(g, this.icon, startX + 3, this.y + this.h / 2, color);
            }

            UiTheme.text(g, font, text, startX + iconSpace, textY(font, this.y, this.h), color);
        }

        @Override
        public boolean mouseClicked(double mx, double my, int button) {
            if (button != 0 || !this.enabled) {
                return false;
            }
            playClick();
            this.action.run();
            return true;
        }
    }

    public static final class IconButton extends UiElement {
        private final Icon icon;
        private final Runnable action;
        private final boolean danger;

        public IconButton(Icon icon, boolean danger, Runnable action) {
            this.icon = icon;
            this.danger = danger;
            this.action = action;
        }

        @Override
        public void render(GuiGraphicsExtractor g, Font font, float dt) {
            int hoverColor = this.danger ? UiTheme.DANGER : UiTheme.CARD_HOVER;
            int fill = UiTheme.lerpColor(0x00FFFFFF, hoverColor, this.hoverAnim);

            UiTheme.rrect(g, this.x, this.y, this.w, this.h, 5, fill);

            int color = UiTheme.lerpColor(UiTheme.TEXT_DIM, 0xFFFFFFFF, this.hoverAnim);
            drawIcon(g, this.icon, this.x + this.w / 2, this.y + this.h / 2, color);
        }

        @Override
        public boolean mouseClicked(double mx, double my, int button) {
            if (button != 0) {
                return false;
            }
            playClick();
            this.action.run();
            return true;
        }
    }

    /** Строки лежат на панелях: фон только при наведении. */
    private static void rowBackground(GuiGraphicsExtractor g, UiElement e) {
        if (e.hoverAnim > 0.01f) {
            UiTheme.rrect(g, e.x, e.y, e.w, e.h, 5, UiTheme.withAlpha(0xFFFFFFFF, 0.045f * e.hoverAnim));
        }
    }

    public static final class ToggleRow extends UiElement {
        private final String name;
        private final String desc;
        private final BooleanSupplier getter;
        private final Consumer<Boolean> setter;
        private float anim = -1f;

        public ToggleRow(String name, String desc, BooleanSupplier getter, Consumer<Boolean> setter, int width) {
            this.name = name;
            this.desc = desc == null ? "" : desc;
            this.getter = getter;
            this.setter = setter;
            this.size(width, this.desc.isEmpty() ? UiTheme.ROW_H : 34);
            this.tooltip = this.desc.isEmpty() ? null : this.desc;
        }

        @Override
        public void render(GuiGraphicsExtractor g, Font font, float dt) {
            boolean on = this.getter.getAsBoolean();

            if (this.anim < 0f) {
                this.anim = on ? 1f : 0f;
            }

            this.anim = UiTheme.approach(this.anim, on ? 1f : 0f, dt, 16f);
            rowBackground(g, this);

            int box = 14;
            drawCheck(g, this.x + 6, this.y + (this.h - box) / 2, box, this.anim);
            int tx = this.x + 6 + box + 9;
            int textMax = this.x + this.w - 8 - tx;

            String full = net.developer.chromavisuals.Translations.uiDraw(this.name);
            String text = UiTheme.fit(font, full, textMax);
            this.clippedTooltip(full.equals(text) ? null : full);
            if (this.desc.isEmpty()) {
                UiTheme.text(g, font, text, tx, textY(font, this.y, this.h), UiTheme.TEXT);
            } else {
                UiTheme.text(g, font, text, tx, this.y + 7, UiTheme.TEXT);
                UiTheme.textFit(g, font, this.desc, tx, this.y + 19, textMax, UiTheme.TEXT_FAINT);
            }
        }

        @Override
        public boolean mouseClicked(double mx, double my, int button) {
            if (button != 0) {
                return false;
            }
            playClick();
            this.setter.accept(!this.getter.getAsBoolean());
            return true;
        }
    }

    public static final class SliderRow extends UiElement {
        private final String name;
        private final float min;
        private final float max;
        private final float step;
        private final String suffix;
        private final Supplier<Float> getter;
        private final Consumer<Float> setter;
        private int tint;
        private boolean dragging;
        private float shown = Float.NaN;
        private Runnable onRelease;

        public SliderRow(String name, float min, float max, float step, String suffix,
                         Supplier<Float> getter, Consumer<Float> setter, int width) {
            this.name = name;
            this.min = min;
            this.max = max;
            this.step = step;
            this.suffix = suffix == null ? "" : suffix;
            this.getter = getter;
            this.setter = setter;
            this.size(width, 36);
        }

        private int trackX;
        private int trackW = 1;

        public SliderRow tint(int color) {
            this.tint = color;
            return this;
        }

        /** Вызывается, когда пользователь отпустил ползунок (удобно для тяжёлых пересборок). */
        public SliderRow onRelease(Runnable action) {
            this.onRelease = action;
            return this;
        }

        private String format(float v) {
            String number;

            if (this.step >= 1f) {
                number = Integer.toString(Math.round(v));
            } else {
                int decimals = this.step < 0.1f ? 2 : 1;
                number = String.format(Locale.ROOT, "%." + decimals + "f", v);
            }

            return number + this.suffix;
        }

        private float fraction(float v) {
            if (this.max <= this.min) {
                return 0f;
            }
            return UiTheme.clamp01((v - this.min) / (this.max - this.min));
        }

        private void applyMouse(double mx) {
            float t = UiTheme.clamp01((float) ((mx - this.trackX) / Math.max(1, this.trackW)));
            float raw = this.min + t * (this.max - this.min);

            if (this.step > 0f) {
                raw = Math.round((raw - this.min) / this.step) * this.step + this.min;
            }

            raw = Math.max(this.min, Math.min(this.max, raw));

            if (Math.abs(raw - this.getter.get()) > 1e-6f) {
                this.setter.accept(raw);
            }
        }

        @Override
        public void render(GuiGraphicsExtractor g, Font font, float dt) {
            float value = this.getter.get();
            float target = this.fraction(value);

            if (Float.isNaN(this.shown)) {
                this.shown = target;
            }

            this.shown = this.dragging ? target : UiTheme.approach(this.shown, target, dt, 24f);

            rowBackground(g, this);

            // «Название: значение» сверху, ниже дорожка и значение в рамке справа
            String valueText = this.format(value);
            String full = net.developer.chromavisuals.Translations.uiDraw(this.name + ": " + valueText);
            String title = UiTheme.fit(font, full, this.w - 16);
            this.clippedTooltip(full.equals(title) ? null : full);
            UiTheme.text(g, font, title, this.x + 8, this.y + 5, UiTheme.TEXT);

            String boxText = "[" + valueText.strip() + "]";
            int boxW = Math.max(ModFont.width(font, "[" + this.format(this.max).strip() + "]"), ModFont.width(font, boxText)) + 14;
            int boxX = this.x + this.w - 6 - boxW;
            int trackMid = this.y + 25;
            UiTheme.rrect(g, boxX, trackMid - 8, boxW, 16, 4, 0xFF0F111B);
            UiTheme.rrectBorder(g, boxX, trackMid - 8, boxW, 16, 4,
                    UiTheme.lerpColor(UiTheme.BORDER, UiTheme.withAlpha(UiTheme.accent(), 0.7f), Math.max(this.hoverAnim, this.dragging ? 1f : 0f)));
            UiTheme.textCentered(g, font, boxText, boxX + boxW / 2, trackMid - 3, UiTheme.TEXT_DIM);

            this.trackX = this.x + 12;
            this.trackW = Math.max(30, boxX - 12 - this.trackX);
            int tx = this.trackX;
            int tw = this.trackW;
            int ty = trackMid - 2;
            int fillColor = this.tint != 0 ? this.tint : UiTheme.accent();

            UiTheme.rrect(g, tx, ty, tw, 4, 2, UiTheme.TRACK);
            int fw = Math.round(tw * this.shown);
            if (fw > 0) {
                UiTheme.rrect(g, tx, ty, Math.max(fw, 4), 4, 2, UiTheme.lerpColor(fillColor, UiTheme.accentLight(), 0.25f));
            }

            // круглая ручка с ореолом
            int kx = tx + Math.round((tw - 10) * this.shown);
            float grow = Math.max(this.hoverAnim * 0.6f, this.dragging ? 1f : 0f);
            UiTheme.rrect(g, kx - 3, ty - 6, 16, 16, 8, UiTheme.withAlpha(fillColor, 0.25f + 0.3f * grow));
            UiTheme.rrect(g, kx, ty - 3, 10, 10, 5, UiTheme.lerpColor(fillColor, 0xFFFFFFFF, 0.35f));
        }

        @Override
        public boolean mouseClicked(double mx, double my, int button) {
            if (button != 0) {
                return false;
            }
            this.dragging = true;
            this.applyMouse(mx);
            return true;
        }

        @Override
        public boolean mouseDragged(double mx, double my, int button) {
            if (!this.dragging) {
                return false;
            }
            this.applyMouse(mx);
            return true;
        }

        @Override
        public boolean mouseReleased(double mx, double my, int button) {
            boolean was = this.dragging;
            this.dragging = false;

            if (was && this.onRelease != null) {
                this.onRelease.run();
            }

            return true;
        }
    }

    /**
     * Выбор режима. До трёх коротких вариантов - сегментный переключатель, иначе ComboBox:
     * поле со значением и стрелкой, по клику - выпадающий список ({@link Dropdown}).
     * Правый клик по полю - следующий вариант без открытия списка.
     */
    public static final class ModeRow extends UiElement {
        private final String name;
        private final String[] modes;
        private final IntSupplier getter;
        private final IntConsumer setter;
        private final IntConsumer pick;
        private int[] segX;
        private int[] segW;
        private int boxX;
        private int boxW;
        private float arrow;

        public ModeRow(String name, String[] modes, IntSupplier getter, IntConsumer setter, int width) {
            this.name = name;
            this.modes = modes;
            this.getter = getter;
            this.setter = setter;
            this.pick = i -> this.setter.accept(i);
            this.size(width, UiTheme.ROW_H);
        }

        private boolean segmented(Font font) {
            int total = 0;
            for (String mode : this.modes) {
                total += UiTheme.width(font, mode) + 12;
            }
            return this.modes.length <= 3 && total <= this.w * 0.55f;
        }

        @Override
        public void render(GuiGraphicsExtractor g, Font font, float dt) {
            rowBackground(g, this);
            int current = this.getter.getAsInt();
            int ty = textY(font, this.y, this.h);
            String name = net.developer.chromavisuals.Translations.uiDraw(this.name);
            String value = this.modes.length == 0 ? "" : this.modes[Math.clamp(current, 0, this.modes.length - 1)];
            String currentValue = net.developer.chromavisuals.Translations.uiDraw(value);

            if (this.segmented(font)) {
                int total = 0;
                this.segX = new int[this.modes.length];
                this.segW = new int[this.modes.length];

                for (int i = 0; i < this.modes.length; i++) {
                    this.segW[i] = UiTheme.width(font, this.modes[i]) + 12;
                    total += this.segW[i];
                }

                int sx = this.x + this.w - 6 - total;
                String title = UiTheme.fit(font, name, sx - this.x - 16);
                this.clippedTooltip(name.equals(title) ? null : name + "  ·  " + currentValue);
                UiTheme.text(g, font, title, this.x + 10, ty, UiTheme.TEXT);
                UiTheme.rrect(g, sx - 2, this.y + 4, total + 4, this.h - 8, 5, 0xFF0F111B);

                int cx = sx;
                for (int i = 0; i < this.modes.length; i++) {
                    this.segX[i] = cx;
                    boolean sel = i == current;

                    if (sel) {
                        UiTheme.rrect(g, cx, this.y + 6, this.segW[i], this.h - 12, 4, UiTheme.accent());
                    }

                    UiTheme.textCentered(g, font, this.modes[i], cx + this.segW[i] / 2, ty,
                            sel ? 0xFFFFFFFF : UiTheme.TEXT_DIM);
                    cx += this.segW[i];
                }
                return;
            }

            this.segX = null;
            boolean open = Dropdown.isOpenFor(this.pick);
            this.arrow = UiTheme.approach(this.arrow, open ? 1f : 0f, dt, 16f);

            this.boxW = Math.max(70, Math.min(this.w / 2, UiTheme.width(font, value) + 30));
            this.boxX = this.x + this.w - 6 - this.boxW;
            int by = this.y + 4;
            int bh = this.h - 8;

            String title = UiTheme.fit(font, name, this.boxX - this.x - 16);
            String shownValue = UiTheme.fit(font, currentValue, this.boxW - 26);
            this.clippedTooltip(name.equals(title) && currentValue.equals(shownValue)
                    ? null : name + "  ·  " + currentValue);
            UiTheme.text(g, font, title, this.x + 10, ty, UiTheme.TEXT);
            UiTheme.rrect(g, this.boxX, by, this.boxW, bh, 5,
                    UiTheme.lerpColor(0xFF0F111B, 0xFF1A1E30, Math.max(this.hoverAnim, this.arrow)));
            UiTheme.rrectBorder(g, this.boxX, by, this.boxW, bh, 5,
                    UiTheme.withAlpha(UiTheme.accent(), 0.35f + 0.5f * Math.max(this.hoverAnim, this.arrow)));
            UiTheme.text(g, font, shownValue, this.boxX + 8, ty, UiTheme.TEXT);

            // Стрелка-шеврон: поворачивается вверх, пока список открыт
            int ax = this.boxX + this.boxW - 11;
            int ay = this.y + this.h / 2;
            float d = 2.5f - 5f * this.arrow;
            int ac = UiTheme.lerpColor(UiTheme.TEXT_DIM, UiTheme.accentLight(), Math.max(this.hoverAnim, this.arrow));
            UiTheme.line(g, ax - 3f, ay - d / 2f, ax, ay + d / 2f, 1.2f, ac);
            UiTheme.line(g, ax, ay + d / 2f, ax + 3f, ay - d / 2f, 1.2f, ac);
        }

        @Override
        public boolean mouseClicked(double mx, double my, int button) {
            if (this.modes.length == 0 || (button != 0 && button != 1)) {
                return false;
            }

            int current = this.getter.getAsInt();

            if (this.segX != null) {
                if (button == 0) {
                    for (int i = 0; i < this.segX.length; i++) {
                        if (mx >= this.segX[i] && mx < this.segX[i] + this.segW[i]) {
                            if (i != current) {
                                playClick();
                                this.setter.accept(i);
                            }
                            return true;
                        }
                    }
                } else {
                    playClick();
                    this.setter.accept((current + 1) % this.modes.length);
                }
                return true;
            }

            if (button == 1) {
                playClick();
                this.setter.accept((current + 1) % this.modes.length);
                return true;
            }

            playClick();
            Dropdown.show(this.modes, current, this.boxX, this.y + 4, this.boxW, this.h - 8, this.pick);
            return true;
        }
    }

    /** Выбор цвета: круг оттенков, яркость, прозрачность и палитра готовых цветов. */
    public static final class ColorRow extends UiElement {
        private static final int[] PALETTE = {
                0xFFFFFFFF, 0xFFB9BED4, 0xFF5C6070, 0xFF000000, 0xFFFF3B5C, 0xFFFF7A2F, 0xFFFFC93C, 0xFFB6F23C,
                0xFF3DD68C, 0xFF2FD9C4, 0xFF35B6FF, 0xFF5B6CFF, 0xFF8B5CFF, 0xFFC04BFF, 0xFFFF4FD2, 0xFFFF8FB1};
        private static final int WHEEL = 70;
        private static final int SWATCH = 11;
        private static final int GAP = 4;

        private final String name;
        private final ColorSetting setting;
        private final boolean withAlpha;
        /** 0 ничего, 1 круг, 2 яркость, 3 прозрачность. */
        private int dragging;
        private float hue;
        private float sat;
        private int lastRgb = -1;

        public ColorRow(String name, ColorSetting setting, boolean withAlpha, int width) {
            this.name = name;
            this.setting = setting;
            this.withAlpha = withAlpha;
            // высота: круг или палитра под ползунками, что выше
            int sideW = Math.max(60, width - 12 - (12 + WHEEL + 14));
            int perRow = Math.max(1, (sideW + GAP) / (SWATCH + GAP));
            int rows = (PALETTE.length + perRow - 1) / perRow;
            int paletteBottom = 6 + (withAlpha ? 2 : 1) * 18 + 2 + 8 + rows * (SWATCH + GAP);
            this.size(width, setting.isThemed() ? 62 : 26 + Math.max(WHEEL, paletteBottom) + 8);
        }

        private int rawRgb() {
            return (this.setting.rawR() << 16) | (this.setting.rawG() << 8) | this.setting.rawB();
        }

        /** Оттенок помним сами: у чёрного и серого его нет, и он не должен сбрасываться. */
        private float[] hsv() {
            int rgb = this.rawRgb();
            float[] h = ColorWheel.rgbToHsv(rgb);
            if (rgb != this.lastRgb) {
                this.lastRgb = rgb;
                if (h[1] > 0.01f && h[2] > 0.01f) {
                    this.hue = h[0];
                }
                if (h[2] > 0.01f) {
                    this.sat = h[1];
                }
            }
            return new float[]{this.hue, this.sat, h[2]};
        }

        private void apply(float h, float s, float v) {
            this.hue = h;
            this.sat = s;
            int rgb = net.minecraft.util.Mth.hsvToRgb(h, s, v) & 0xFFFFFF;
            this.lastRgb = rgb;
            this.setting.setRgb(rgb);
        }

        private int wheelX() {
            return this.x + 12;
        }

        private int wheelY() {
            return this.y + 26;
        }

        private int sideX() {
            return this.wheelX() + WHEEL + 14;
        }

        private int sideW() {
            return Math.max(60, this.x + this.w - 12 - this.sideX());
        }

        private int sliderY(int index) {
            return this.wheelY() + 6 + index * 18;
        }

        private int paletteY() {
            return this.sliderY(this.withAlpha ? 2 : 1) + 2;
        }

        private int swatchAt(double mx, double my) {
            int perRow = Math.max(1, (this.sideW() + GAP) / (SWATCH + GAP));
            for (int i = 0; i < PALETTE.length; i++) {
                int sx = this.sideX() + (i % perRow) * (SWATCH + GAP);
                int sy = this.paletteY() + (i / perRow) * (SWATCH + GAP);
                if (sy + SWATCH > this.y + this.h - 4) {
                    return -1;
                }
                if (mx >= sx && mx < sx + SWATCH && my >= sy && my < sy + SWATCH) {
                    return i;
                }
            }
            return -1;
        }

        private void drag(double mx, double my) {
            float[] hsv = this.hsv();
            switch (this.dragging) {
                case 1 -> {
                    float[] p = ColorWheel.pick(mx, my, this.wheelX(), this.wheelY(), WHEEL, true);
                    this.apply(p[0], p[1], hsv[2] < 0.05f ? 1f : hsv[2]);
                }
                case 2 -> this.apply(hsv[0], hsv[1], UiTheme.clamp01((float) ((mx - this.sideX()) / this.sideW())));
                case 3 -> this.setting.setA(Math.round(UiTheme.clamp01((float) ((mx - this.sideX()) / this.sideW())) * 255));
                default -> {
                }
            }
        }

        private void slider(GuiGraphicsExtractor g, Font font, String label, int y, float value, int from, int to) {
            int sx = this.sideX();
            int sw = this.sideW();
            String pct = Math.round(value * 100) + "%";
            int pctW = ModFont.width(font, pct);
            UiTheme.textFit(g, font, label, sx, y - 10, sw - pctW - 6, UiTheme.TEXT_FAINT);
            UiTheme.text(g, font, pct, sx + sw - pctW, y - 10, UiTheme.TEXT_DIM);
            // градиент полосы: несколько отрезков
            int steps = 12;
            for (int i = 0; i < steps; i++) {
                int x0 = sx + sw * i / steps;
                int x1 = sx + sw * (i + 1) / steps;
                UiTheme.fill(g, x0, y, x1, y + 5, UiTheme.lerpColor(from, to, (i + 0.5f) / steps));
            }
            UiTheme.rrectBorder(g, sx, y, sw, 5, 2, UiTheme.BORDER);
            int kx = sx + Math.round((sw - 8) * value);
            UiTheme.rrect(g, kx, y - 2, 8, 9, 4, 0xFFFFFFFF);
        }

        @Override
        public void render(GuiGraphicsExtractor g, Font font, float dt) {
            rowBackground(g, this);
            UiTheme.textFit(g, font, this.name, this.x + 12, this.y + 8, this.w - 130, UiTheme.TEXT);

            String hex = String.format("#%06X", this.setting.rgbHex());
            int pw = ModFont.width(font, hex) + 14;
            int px = this.x + this.w - 12 - pw;
            // цветная «таблетка» с hex, как в современных меню
            UiTheme.rrect(g, px, this.y + 5, pw, 15, 5, 0xFF2B2F45);
            UiTheme.rrectExact(g, px, this.y + 5, pw, 15, 5, this.setting.argb());
            UiTheme.textOn(g, font, hex, px + 7, this.y + 9, UiTheme.contrastOn(this.setting.rgbHex()));

            if (this.setting.isThemed()) {
                UiTheme.text(g, font, net.developer.chromavisuals.Translations.ui("Synced with the menu color"),
                        this.x + 12, this.y + this.h - 30, UiTheme.TEXT_DIM);
                String btn = net.developer.chromavisuals.Translations.ui("Click to pick your own color");
                int bw = ModFont.width(font, btn) + 16;
                UiTheme.rrect(g, this.x + 12, this.y + this.h - 19, bw, 14, 5, UiTheme.withAlpha(UiTheme.accent(), 0.35f + 0.4f * this.hoverAnim));
                UiTheme.text(g, font, btn, this.x + 20, this.y + this.h - 16, UiTheme.TEXT);
                return;
            }

            float[] hsv = this.hsv();
            ColorWheel.draw(g, this.wheelX(), this.wheelY(), WHEEL, Math.max(0.25f, hsv[2]));
            // метка на круге
            double ang = hsv[0] * Math.PI * 2;
            int mx = this.wheelX() + WHEEL / 2 + (int) Math.round(Math.cos(ang) * hsv[1] * (WHEEL / 2.0 - 2));
            int my = this.wheelY() + WHEEL / 2 + (int) Math.round(Math.sin(ang) * hsv[1] * (WHEEL / 2.0 - 2));
            UiTheme.rrect(g, mx - 4, my - 4, 9, 9, 4, 0xFF000000);
            UiTheme.rrect(g, mx - 3, my - 3, 7, 7, 3, 0xFFFFFFFF);
            UiTheme.rrect(g, mx - 2, my - 2, 5, 5, 2, 0xFF000000 | this.rawRgb());

            int full = 0xFF000000 | (net.minecraft.util.Mth.hsvToRgb(hsv[0], hsv[1], 1f) & 0xFFFFFF);
            this.slider(g, font, "Brightness", this.sliderY(0) + 4, hsv[2], 0xFF000000, full);
            if (this.withAlpha) {
                this.slider(g, font, "Opacity", this.sliderY(1) + 4, this.setting.a() / 255f, 0xFF2B2F45, full);
            }

            int perRow = Math.max(1, (this.sideW() + GAP) / (SWATCH + GAP));
            int over = this.hovered ? this.swatchAt(this.mouseX, this.mouseY) : -1;
            for (int i = 0; i < PALETTE.length; i++) {
                int sx = this.sideX() + (i % perRow) * (SWATCH + GAP);
                int sy = this.paletteY() + (i / perRow) * (SWATCH + GAP) + 8;
                if (sy + SWATCH > this.y + this.h - 2) {
                    break;
                }
                boolean sel = (PALETTE[i] & 0xFFFFFF) == this.rawRgb();
                if (sel || i == over) {
                    UiTheme.rrectBorder(g, sx - 2, sy - 2, SWATCH + 4, SWATCH + 4, 7, sel ? 0xFFFFFFFF : 0x88FFFFFF);
                }
                UiTheme.rrectExact(g, sx, sy, SWATCH, SWATCH, SWATCH / 2, PALETTE[i]);
            }
        }

        @Override
        public boolean mouseClicked(double mx, double my, int button) {
            if (my < y+22 && mx>=x+w-84 && (button==0 || button==1)) {
                var mc = net.minecraft.client.Minecraft.getInstance();
                if (button==0) mc.keyboardHandler.setClipboard(String.format("#%06X",setting.rgbHex()));
                else {
                    String value=mc.keyboardHandler.getClipboard().trim();
                    if (value.matches("#?[0-9a-fA-F]{6}")) {
                        setting.makeCustom();
                        setting.setRgb(Integer.parseInt(value.replace("#",""),16));
                        if (mc.screen instanceof net.developer.chromavisuals.client.gui.MenuScreenBase menu)
                            menu.requestRebuild();
                    }
                }
                return true;
            }
            if (button != 0) {
                return false;
            }
            if (this.setting.isThemed()) {
                if (my >= this.y + 22) {
                    // "Pick my own color": цвет перестаёт следовать за меню, появляется круг
                    this.setting.makeCustom();
                    if (net.minecraft.client.Minecraft.getInstance().screen instanceof net.developer.chromavisuals.client.gui.MenuScreenBase menu) {
                        menu.requestRebuild();
                    }
                }
                return true;
            }
            if (my < this.y + 22) {
                return true;
            }
            if (ColorWheel.pick(mx, my, this.wheelX(), this.wheelY(), WHEEL, false) != null) {
                this.dragging = 1;
            } else if (mx >= this.sideX() - 4 && mx <= this.sideX() + this.sideW() + 4
                    && Math.abs(my - (this.sliderY(0) + 6)) <= 6) {
                this.dragging = 2;
            } else if (this.withAlpha && mx >= this.sideX() - 4 && mx <= this.sideX() + this.sideW() + 4
                    && Math.abs(my - (this.sliderY(1) + 6)) <= 6) {
                this.dragging = 3;
            } else {
                int i = this.swatchAt(mx, my - 8);
                if (i >= 0) {
                    playClick();
                    this.lastRgb = -1;
                    this.setting.setRgb(PALETTE[i] & 0xFFFFFF);
                }
                return true;
            }
            this.drag(mx, my);
            return true;
        }

        @Override
        public boolean mouseDragged(double mx, double my, int button) {
            this.drag(mx, my);
            return this.dragging != 0;
        }

        @Override
        public boolean mouseReleased(double mx, double my, int button) {
            this.dragging = 0;
            return true;
        }
    }

    /** Ряд готовых цветов-пресетов с кольцом вокруг выбранного. */
    public static final class SwatchRow extends UiElement {
        private final int[] presets;
        private final Consumer<Integer> onPick;
        private final int size = 20;
        private final int gap = 6;

        public SwatchRow(int[] presets, Consumer<Integer> onPick, int width) {
            this.presets = presets;
            this.onPick = onPick;
            this.size(width, 26);
        }

        private int indexAt(double mx, double my) {
            int sy = this.y + (this.h - this.size) / 2;

            if (my < sy || my >= sy + this.size) {
                return -1;
            }

            for (int i = 0; i < this.presets.length; i++) {
                int sx = this.x + 4 + i * (this.size + this.gap);
                if (mx >= sx && mx < sx + this.size) {
                    return i;
                }
            }

            return -1;
        }

        @Override
        public void render(GuiGraphicsExtractor g, Font font, float dt) {
            int current = UiTheme.accent();
            int sy = this.y + (this.h - this.size) / 2;
            int over = this.hovered ? this.indexAt(this.mouseX, this.mouseY) : -1;

            for (int i = 0; i < this.presets.length; i++) {
                int sx = this.x + 4 + i * (this.size + this.gap);
                boolean selected = (this.presets[i] & 0xFFFFFF) == (current & 0xFFFFFF);

                if (selected) {
                    UiTheme.rrectBorder(g, sx - 3, sy - 3, this.size + 6, this.size + 6, 9, 0xFFFFFFFF);
                } else if (i == over) {
                    UiTheme.rrectBorder(g, sx - 2, sy - 2, this.size + 4, this.size + 4, 8, 0x88FFFFFF);
                }

                UiTheme.rrect(g, sx, sy, this.size, this.size, 7, this.presets[i]);
            }
        }

        @Override
        public boolean mouseClicked(double mx, double my, int button) {
            int i = this.indexAt(mx, my);

            if (button != 0 || i < 0) {
                return false;
            }

            playClick();
            this.onPick.accept(this.presets[i]);
            return true;
        }
    }

    public static final class KeybindRow extends UiElement {
        public static final int MOUSE_LEFT = 1000;
        public static final int MOUSE_RIGHT = 1001;

        /** Строка, которая сейчас ждёт нажатия клавиши. */
        public static KeybindRow listening;
        /** Строка, ждавшая клавишу до текущего клика (чтобы повторный клик отменял ввод). */
        public static KeybindRow previous;

        private final String name;
        private final KeybindSetting setting;

        public KeybindRow(String name, KeybindSetting setting, int width) {
            this.name = name;
            this.setting = setting;
            this.size(width, UiTheme.ROW_H);
        }

        public static String keyName(int key) {
            if (key == KeybindSetting.NONE) {
                return "Not set";
            }
            if (key == MOUSE_LEFT) {
                return "LMB";
            }
            if (key == MOUSE_RIGHT) {
                return "RMB";
            }
            if (key == 1002) {
                return "MMB";
            }
            if (key > 1002 && key <= 1007) {
                return "Mouse " + (key - 1000 + 1);
            }

            String printable = GLFW.glfwGetKeyName(key, 0);
            if (printable != null && !printable.isEmpty()) {
                return printable.toUpperCase(Locale.ROOT);
            }

            if (key >= GLFW.GLFW_KEY_F1 && key <= GLFW.GLFW_KEY_F25) {
                return "F" + (key - GLFW.GLFW_KEY_F1 + 1);
            }

            return switch (key) {
                case GLFW.GLFW_KEY_SPACE -> "Space";
                case GLFW.GLFW_KEY_LEFT_SHIFT -> "L-Shift";
                case GLFW.GLFW_KEY_RIGHT_SHIFT -> "R-Shift";
                case GLFW.GLFW_KEY_LEFT_CONTROL -> "L-Ctrl";
                case GLFW.GLFW_KEY_RIGHT_CONTROL -> "R-Ctrl";
                case GLFW.GLFW_KEY_LEFT_ALT -> "L-Alt";
                case GLFW.GLFW_KEY_RIGHT_ALT -> "R-Alt";
                case GLFW.GLFW_KEY_TAB -> "Tab";
                case GLFW.GLFW_KEY_CAPS_LOCK -> "Caps";
                case GLFW.GLFW_KEY_ENTER -> "Enter";
                case GLFW.GLFW_KEY_INSERT -> "Insert";
                case GLFW.GLFW_KEY_HOME -> "Home";
                case GLFW.GLFW_KEY_END -> "End";
                case GLFW.GLFW_KEY_PAGE_UP -> "PgUp";
                case GLFW.GLFW_KEY_PAGE_DOWN -> "PgDn";
                case GLFW.GLFW_KEY_UP -> "Up";
                case GLFW.GLFW_KEY_DOWN -> "Down";
                case GLFW.GLFW_KEY_LEFT -> "Left";
                case GLFW.GLFW_KEY_RIGHT -> "Right";
                default -> "Key " + key;
            };
        }

        /** Средняя или боковая кнопка мыши, пока строка ждёт клавишу. true - нажатие поглощено. */
        public static boolean onMouse(int button) {
            KeybindRow row = listening;
            if (row == null || button < 2 || button > 7) {
                return false;
            }
            listening = null;
            row.setting.setKey(1000 + button);
            return true;
        }

        /** Обрабатывает нажатие, пока строка ждёт клавишу. Возвращает true, если нажатие поглощено. */
        public static boolean onKey(int key) {
            KeybindRow row = listening;

            if (row == null) {
                return false;
            }

            listening = null;

            // Esc, Backspace и Delete снимают привязку (клавиша становится пустой)
            if (key == GLFW.GLFW_KEY_ESCAPE || key == GLFW.GLFW_KEY_BACKSPACE || key == GLFW.GLFW_KEY_DELETE) {
                row.setting.clear();
            } else {
                row.setting.setKey(key);
            }

            return true;
        }

        @Override
        public void render(GuiGraphicsExtractor g, Font font, float dt) {
            rowBackground(g, this);

            boolean wait = listening == this;
            int ty = textY(font, this.y, this.h);

            String label = wait ? "Press a key…" : keyName(this.setting.key());
            int pw = Math.max(70, (this.setting.isBound() && !wait ? ModFont.width(font, label) : UiTheme.width(font, label)) + 24);
            int px = this.x + this.w - 10 - pw;

            UiTheme.textFit(g, font, this.name, this.x + 10, ty, px - this.x - 16, UiTheme.TEXT);

            int border = wait ? UiTheme.accent() : UiTheme.lerpColor(UiTheme.BORDER, UiTheme.BORDER_STRONG, this.hoverAnim);
            UiTheme.rrect(g, px, this.y + 4, pw, this.h - 8, 5, wait ? UiTheme.withAlpha(UiTheme.accent(), 0.22f) : 0xFF0F111B);
            UiTheme.rrectBorder(g, px, this.y + 4, pw, this.h - 8, 5, border);
            int labelColor = wait ? UiTheme.accentLight() : (this.setting.isBound() ? UiTheme.TEXT : UiTheme.TEXT_FAINT);
            if (!wait && this.setting.isBound()) {
                // название клавиши не переводится: Insert остаётся Insert
                UiTheme.textCenteredRaw(g, font, label, px + pw / 2, ty, labelColor);
            } else {
                UiTheme.textCentered(g, font, label, px + pw / 2, ty, labelColor);
            }
        }

        @Override
        public boolean mouseClicked(double mx, double my, int button) {
            if (button == 1) {
                // ПКМ - сбросить клавишу
                playClick();
                this.setting.clear();
                listening = null;
                return true;
            }

            if (button != 0) {
                return false;
            }

            playClick();
            listening = previous == this ? null : this;
            return true;
        }
    }

    public static final class ModuleCard extends UiElement {
        public static final int HEIGHT = 30;
        private static final int ICON_W = 20;

        private final Module module;
        private final Runnable onOpen;
        private final Runnable onFavoriteChanged;
        private float anim = -1f;
        private float gearHover;
        private float starHover;

        public ModuleCard(Module module, int width, Runnable onOpen, Runnable onFavoriteChanged) {
            this.module = module;
            this.onOpen = onOpen;
            this.onFavoriteChanged = onFavoriteChanged;
            this.size(width, HEIGHT);
        }

        private boolean favorite() {
            return ModConfig.favorites.contains(this.module.name());
        }

        private int switchX() {
            return this.x + this.w - 2;
        }

        private int gearX() {
            return this.switchX() - 4 - ICON_W;
        }

        private int starX() {
            return this.gearX() - 2 - ICON_W;
        }

        private boolean over(int ix, double mx, double my) {
            return mx >= ix && mx < ix + ICON_W && my >= this.y && my < this.y + this.h;
        }

        @Override
        public String tooltipText() {
            if (!this.hovered || this.hoverTime < 0.4f) {
                return null;
            }
            if (this.over(this.gearX(), this.mouseX, this.mouseY)) {
                return ModConfig.descriptionsRussian ? "Настройки и клавиша (или ПКМ)" : "Settings and key (or right-click the card)";
            }
            if (this.over(this.starX(), this.mouseX, this.mouseY)) {
                return this.favorite() ? (ModConfig.descriptionsRussian ? "Убрать из избранного" : "Remove from favorites")
                        : (ModConfig.descriptionsRussian ? "В избранное" : "Add to favorites");
            }
            return this.module.description();
        }

        @Override
        public void render(GuiGraphicsExtractor g, Font font, float dt) {
            boolean on = this.module.isEnabled();
            boolean fav = this.favorite();

            if (this.anim < 0f) {
                this.anim = on ? 1f : 0f;
            }
            this.anim = UiTheme.approach(this.anim, on ? 1f : 0f, dt, 14f);

            int background = UiTheme.lerpColor(UiTheme.CARD, UiTheme.CARD_HOVER, this.hoverAnim);
            if (on) background = UiTheme.lerpColor(background, UiTheme.accent(), 0.09f);
            UiTheme.rrect(g, this.x, this.y, this.w, this.h, 6, background);
            UiTheme.rrectBorder(g, this.x, this.y, this.w, this.h, 6,
                    on ? UiTheme.lerpColor(UiTheme.BORDER, UiTheme.accent(), 0.55f) : UiTheme.BORDER);
            if (on) UiTheme.rrect(g, this.x + 1, this.y + 6, 2, this.h - 12, 1, UiTheme.accentLight());

            int box = 14;
            drawCheck(g, this.x + 7, this.y + (this.h - box) / 2, box, this.anim);

            int textX = this.x + 29;
            // Reserve both button slots every frame; text never moves when the pointer arrives.
            int iconsLeft = this.starX();

            // цвет функции «таблеткой» с hex, если он есть
            ColorSetting color = null;
            if (this.w > 270) {
                for (net.developer.chromavisuals.api.module.Setting st : this.module.settings()) {
                    if (st instanceof ColorSetting c && st.isVisible()) {
                        color = c;
                        break;
                    }
                }
            }
            if (color != null) {
                String hex = String.format("#%06X", color.rgbHex());
                int pw = ModFont.width(font, hex) + 10;
                int px = iconsLeft - 4 - pw;
                if (px - textX >= 100) {
                    UiTheme.rrectExact(g, px, this.y + 7, pw, this.h - 14, 4, 0xFF000000 | color.rgbHex());
                    UiTheme.textOn(g, font, hex, px + 5, textY(font, this.y, this.h), UiTheme.contrastOn(color.rgbHex()));
                    iconsLeft = px;
                }
            }
            int textMax = Math.max(0, iconsLeft - 6 - textX);

            String key = this.module.keybind().isBound() ? KeybindRow.keyName(this.module.keybind().key()) : null;
            int keyW = key != null ? ModFont.width(font, key) + 10 : 0;
            if (keyW > 0 && textMax - keyW < 60) { key = null; keyW = 0; }
            String name = UiTheme.fit(font, this.module.name(), Math.max(0, textMax - (keyW > 0 ? keyW + 6 : 0)));
            int ty = textY(font, this.y, this.h);
            UiTheme.text(g, font, name, textX, ty, UiTheme.lerpColor(UiTheme.TEXT_DIM, UiTheme.TEXT, Math.max(this.anim, this.hoverAnim)));

            if (key != null) {
                int kx = textX + ModFont.width(font, name) + 6;
                UiTheme.rrect(g, kx, this.y + 4, keyW, this.h - 8, 4, 0xFF0F111B);
                UiTheme.rrectBorder(g, kx, this.y + 4, keyW, this.h - 8, 4, UiTheme.BORDER_STRONG);
                UiTheme.textCenteredRaw(g, font, key, kx + keyW / 2, ty, UiTheme.TEXT);
            }

            // Иконки: звезда (видна при наведении или если в избранном), настройки, переключатель
            boolean starOver = this.hovered && this.over(this.starX(), this.mouseX, this.mouseY);
            boolean gearOver = this.hovered && this.over(this.gearX(), this.mouseX, this.mouseY);
            this.starHover = UiTheme.approach(this.starHover, starOver ? 1f : 0f, dt, 18f);
            this.gearHover = UiTheme.approach(this.gearHover, gearOver ? 1f : 0f, dt, 18f);

            int cy = this.y + this.h / 2;
            int sx = this.starX();
            if (starOver || fav) UiTheme.rrect(g, sx, this.y + 5, ICON_W, this.h - 10, 4,
                    UiTheme.withAlpha(UiTheme.accent(), starOver ? 0.24f : 0.12f));
            int sc = fav ? 0xFFF5B83D : UiTheme.lerpColor(UiTheme.TEXT_DIM, UiTheme.TEXT, this.starHover);
            drawStar(g, sx + ICON_W / 2, cy, sc, fav);

            int gx = this.gearX();
            if (gearOver) UiTheme.rrect(g, gx, this.y + 5, ICON_W, this.h - 10, 4,
                    UiTheme.withAlpha(UiTheme.accent(), 0.24f));
            drawIcon(g, Icon.SLIDERS, gx + ICON_W / 2, cy,
                    UiTheme.lerpColor(UiTheme.TEXT_DIM, UiTheme.TEXT, this.gearHover));

        }

        @Override
        public boolean mouseClicked(double mx, double my, int button) {
            if (button == 0 && this.over(this.starX(), mx, my)) {
                playClick();
                if (!ModConfig.favorites.remove(this.module.name())) {
                    ModConfig.favorites.add(this.module.name());
                }
                if (this.onFavoriteChanged != null) {
                    this.onFavoriteChanged.run();
                }
                return true;
            }

            if (button == 1 || (button == 0 && this.over(this.gearX(), mx, my))) {
                playClick();
                this.onOpen.run();
                return true;
            }

            if (button == 0) {
                playClick();
                this.module.toggle();
                return true;
            }

            return false;
        }
    }

    private static final float[] STAR_X = new float[10], STAR_Y = new float[10];
    static {
        for (int i = 0; i < 10; i++) {
            double a = -Math.PI / 2 + i * Math.PI / 5;
            float r = i % 2 == 0 ? 5.2f : 2.3f;
            STAR_X[i] = (float)Math.cos(a) * r;
            STAR_Y[i] = (float)Math.sin(a) * r + 0.5f;
        }
    }

    /** Reuse one small star mesh; no array allocations or trigonometry during painting. */
    public static void drawStar(GuiGraphicsExtractor g, int cx, int cy, int color, boolean filled) {
        if (filled) {
            for (int i = 0; i < 10; i++) UiTheme.line(g, cx, cy + 0.5f, cx + STAR_X[i], cy + STAR_Y[i], 2.2f, color);
        }
        for (int i = 0; i < 10; i++) {
            int j = (i + 1) % 10;
            UiTheme.line(g, cx + STAR_X[i], cy + STAR_Y[i], cx + STAR_X[j], cy + STAR_Y[j], 1.1f, color);
        }
    }

}
