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

    public static void drawSwitch(GuiGraphicsExtractor g, int x, int y, int w, int h, float t) {
        int track = UiTheme.lerpColor(UiTheme.TRACK, UiTheme.accent(), t);
        UiTheme.rrect(g, x, y, w, h, h / 2, track);

        int knob = h - 4;
        int kx = x + 2 + Math.round((w - knob - 4) * t);
        UiTheme.rrect(g, kx, y + 2, knob, knob, knob / 2, UiTheme.lerpColor(0xFFB9BED4, 0xFFFFFFFF, t));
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
            int lineX = this.x + 9 + ModFont.width(font, this.title) + 8;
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
            String text = UiTheme.fit(font, this.label, this.w - 12 - iconSpace);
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

    private static void rowBackground(GuiGraphicsExtractor g, UiElement e) {
        int fill = UiTheme.lerpColor(UiTheme.CARD, UiTheme.CARD_HOVER, e.hoverAnim);
        UiTheme.rrect(g, e.x, e.y, e.w, e.h, 6, fill);
        UiTheme.rrectBorder(g, e.x, e.y, e.w, e.h, 6, UiTheme.lerpColor(UiTheme.BORDER, UiTheme.BORDER_STRONG, e.hoverAnim));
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

            int textMax = this.w - 70;

            if (this.desc.isEmpty()) {
                UiTheme.textFit(g, font, this.name, this.x + 10, textY(font, this.y, this.h), textMax, UiTheme.TEXT);
            } else {
                UiTheme.textFit(g, font, this.name, this.x + 10, this.y + 7, textMax, UiTheme.TEXT);
                UiTheme.textFit(g, font, this.desc, this.x + 10, this.y + 19, textMax, UiTheme.TEXT_FAINT);
            }

            drawSwitch(g, this.x + this.w - 34, this.y + (this.h - 12) / 2, 24, 12, this.anim);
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
            this.size(width, UiTheme.ROW_H);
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

            // Одна строка: название | дорожка | значение
            int ty0 = textY(font, this.y, this.h);
            String valueText = this.format(value);
            int valueW = Math.max(ModFont.width(font, valueText), ModFont.width(font, this.format(this.max)));
            int nameW = Math.round(this.w * 0.34f); // одинаковая колонка названий - ползунки выровнены
            this.trackX = this.x + 10 + nameW + 10;
            this.trackW = Math.max(30, this.x + this.w - 10 - valueW - 10 - this.trackX);

            UiTheme.textFit(g, font, this.name, this.x + 10, ty0, nameW, UiTheme.TEXT);
            UiTheme.text(g, font, valueText, this.x + this.w - 10 - ModFont.width(font, valueText), ty0,
                    UiTheme.lerpColor(UiTheme.TEXT_DIM, UiTheme.accentLight(), Math.max(this.hoverAnim, this.dragging ? 1f : 0f)));

            int tx = this.trackX;
            int tw = this.trackW;
            int ty = this.y + this.h / 2 - 2;
            int fillColor = this.tint != 0 ? this.tint : UiTheme.accent();

            UiTheme.rrect(g, tx, ty, tw, 4, 2, UiTheme.TRACK);

            int fw = Math.round(tw * this.shown);
            if (fw > 0) {
                UiTheme.rrect(g, tx, ty, Math.max(fw, 4), 4, 2, fillColor);
            }

            int kx = tx + Math.round((tw - 8) * this.shown);
            float grow = Math.max(this.hoverAnim * 0.6f, this.dragging ? 1f : 0f);
            UiTheme.rrect(g, kx - 2, ty - 4, 12, 12, 6, UiTheme.withAlpha(fillColor, 0.35f * grow));
            UiTheme.rrect(g, kx, ty - 2, 8, 8, 4, 0xFFFFFFFF);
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
                total += ModFont.width(font, mode) + 12;
            }
            return this.modes.length <= 3 && total <= this.w * 0.55f;
        }

        @Override
        public void render(GuiGraphicsExtractor g, Font font, float dt) {
            rowBackground(g, this);
            int current = this.getter.getAsInt();
            int ty = textY(font, this.y, this.h);

            if (this.segmented(font)) {
                int total = 0;
                this.segX = new int[this.modes.length];
                this.segW = new int[this.modes.length];

                for (int i = 0; i < this.modes.length; i++) {
                    this.segW[i] = ModFont.width(font, this.modes[i]) + 12;
                    total += this.segW[i];
                }

                int sx = this.x + this.w - 6 - total;
                UiTheme.textFit(g, font, this.name, this.x + 10, ty, sx - this.x - 16, UiTheme.TEXT);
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
            String value = this.modes.length == 0 ? "" : this.modes[Math.max(0, Math.min(current, this.modes.length - 1))];
            boolean open = Dropdown.isOpenFor(this.pick);
            this.arrow = UiTheme.approach(this.arrow, open ? 1f : 0f, dt, 16f);

            this.boxW = Math.max(70, Math.min(this.w / 2, ModFont.width(font, value) + 30));
            this.boxX = this.x + this.w - 6 - this.boxW;
            int by = this.y + 4;
            int bh = this.h - 8;

            UiTheme.textFit(g, font, this.name, this.x + 10, ty, this.boxX - this.x - 16, UiTheme.TEXT);
            UiTheme.rrect(g, this.boxX, by, this.boxW, bh, 5,
                    UiTheme.lerpColor(0xFF0F111B, 0xFF1A1E30, Math.max(this.hoverAnim, this.arrow)));
            UiTheme.rrectBorder(g, this.boxX, by, this.boxW, bh, 5,
                    UiTheme.withAlpha(UiTheme.accent(), 0.35f + 0.5f * Math.max(this.hoverAnim, this.arrow)));
            UiTheme.textFit(g, font, value, this.boxX + 8, ty, this.boxW - 26, UiTheme.TEXT);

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

    public static final class ColorRow extends UiElement {
        private static final String[] LETTERS = {"R", "G", "B", "A"};
        private static final int[] LETTER_COLORS = {0xFFE5484D, 0xFF3DD68C, 0xFF5B8DEF, 0xFFB9BED4};

        private final String name;
        private final ColorSetting setting;
        private final boolean withAlpha;
        private int activeChannel = -1;

        public ColorRow(String name, ColorSetting setting, boolean withAlpha, int width) {
            this.name = name;
            this.setting = setting;
            this.withAlpha = withAlpha;
            this.size(width, 62);
        }

        private int channels() {
            return this.withAlpha ? 4 : 3;
        }

        private int columnWidth() {
            int gap = 10;
            return (this.w - 24 - gap * (this.channels() - 1)) / this.channels();
        }

        private int channelAt(double mx) {
            int cw = this.columnWidth();
            int best = 0;

            for (int i = 0; i < this.channels(); i++) {
                int cx = this.x + 12 + i * (cw + 10);
                if (mx >= cx - 5) {
                    best = i;
                }
            }

            return best;
        }

        private int get(int ch) {
            return switch (ch) {
                case 0 -> this.setting.rawR();
                case 1 -> this.setting.rawG();
                case 2 -> this.setting.rawB();
                default -> this.setting.a();
            };
        }

        private void set(int ch, int v) {
            switch (ch) {
                case 0 -> this.setting.setR(v);
                case 1 -> this.setting.setG(v);
                case 2 -> this.setting.setB(v);
                default -> this.setting.setA(v);
            }
        }

        private void applyMouse(double mx) {
            if (this.activeChannel < 0) {
                return;
            }

            int cw = this.columnWidth();
            int cx = this.x + 12 + this.activeChannel * (cw + 10);
            float t = UiTheme.clamp01((float) ((mx - cx) / Math.max(1, cw)));
            this.set(this.activeChannel, Math.round(t * 255f));
        }

        @Override
        public void render(GuiGraphicsExtractor g, Font font, float dt) {
            rowBackground(g, this);

            UiTheme.textFit(g, font, this.name, this.x + 12, this.y + 8, this.w - 130, UiTheme.TEXT);

            String hex = String.format("#%06X", this.setting.rgbHex());
            int sw = 26;
            int sx = this.x + this.w - 12 - sw;
            UiTheme.text(g, font, hex, sx - 8 - ModFont.width(font, hex), this.y + 8, UiTheme.TEXT_DIM);

            // Образец цвета с подложкой, чтобы была видна прозрачность
            UiTheme.rrect(g, sx, this.y + 6, sw, 13, 4, 0xFF2B2F45);
            UiTheme.rrect(g, sx, this.y + 6, sw, 13, 4, this.setting.argb());
            UiTheme.rrectBorder(g, sx, this.y + 6, sw, 13, 4, UiTheme.BORDER_STRONG);

            if (this.setting.isThemed()) {
                UiTheme.text(g, font, "Synced with the menu color", this.x + 12, this.y + this.h - 24, UiTheme.accentLight());
                UiTheme.text(g, font, "Turn it off in Settings → HUD to pick your own", this.x + 12, this.y + this.h - 13,
                        UiTheme.TEXT_FAINT);
                return;
            }

            int cw = this.columnWidth();

            for (int i = 0; i < this.channels(); i++) {
                int cx = this.x + 12 + i * (cw + 10);
                int value = this.get(i);
                int ty = this.y + 27;

                UiTheme.text(g, font, LETTERS[i], cx, ty, LETTER_COLORS[i]);
                String vt = Integer.toString(value);
                UiTheme.text(g, font, vt, cx + cw - ModFont.width(font, vt), ty, UiTheme.TEXT_DIM);

                int trackY = this.y + this.h - 16;
                UiTheme.rrect(g, cx, trackY, cw, 5, 2, UiTheme.TRACK);

                int fw = Math.round(cw * value / 255f);
                if (fw > 0) {
                    UiTheme.rrect(g, cx, trackY, Math.max(fw, 4), 5, 2, LETTER_COLORS[i]);
                }

                int kx = cx + Math.round((cw - 7) * value / 255f);
                UiTheme.rrect(g, kx, trackY - 1, 7, 7, 3, 0xFFFFFFFF);
            }
        }

        @Override
        public boolean mouseClicked(double mx, double my, int button) {
            if (button != 0) {
                return false;
            }

            // Клик по верхней строке (имя/образец) выбирает канал только в зоне ползунков
            if (this.setting.isThemed() || my < this.y + 24) {
                return true;
            }

            this.activeChannel = this.channelAt(mx);
            this.applyMouse(mx);
            return true;
        }

        @Override
        public boolean mouseDragged(double mx, double my, int button) {
            this.applyMouse(mx);
            return this.activeChannel >= 0;
        }

        @Override
        public boolean mouseReleased(double mx, double my, int button) {
            this.activeChannel = -1;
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

            if (key == GLFW.GLFW_KEY_ESCAPE) {
                return true;
            }

            if (key == GLFW.GLFW_KEY_BACKSPACE || key == GLFW.GLFW_KEY_DELETE) {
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
            int pw = Math.max(70, ModFont.width(font, label) + 24);
            int px = this.x + this.w - 10 - pw;

            UiTheme.textFit(g, font, this.name, this.x + 10, ty, px - this.x - 16, UiTheme.TEXT);

            int border = wait ? UiTheme.accent() : UiTheme.lerpColor(UiTheme.BORDER, UiTheme.BORDER_STRONG, this.hoverAnim);
            UiTheme.rrect(g, px, this.y + 4, pw, this.h - 8, 5, wait ? UiTheme.withAlpha(UiTheme.accent(), 0.22f) : 0xFF0F111B);
            UiTheme.rrectBorder(g, px, this.y + 4, pw, this.h - 8, 5, border);
            UiTheme.textCentered(g, font, label, px + pw / 2, ty,
                    wait ? UiTheme.accentLight() : (this.setting.isBound() ? UiTheme.TEXT : UiTheme.TEXT_FAINT));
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
        public static final int HEIGHT = 34;
        private static final int ICON_W = 16;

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
            return this.x + this.w - 30;
        }

        private int gearX() {
            return this.switchX() - 4 - ICON_W;
        }

        private int starX() {
            return this.gearX() - 2 - ICON_W;
        }

        private boolean over(int ix, double mx, double my) {
            return mx >= ix && mx < ix + ICON_W && my >= this.y + 3 && my < this.y + this.h - 3;
        }

        @Override
        public String tooltipText() {
            if (!this.hovered || this.hoverTime < 0.4f) {
                return null;
            }
            if (this.over(this.gearX(), this.mouseX, this.mouseY)) {
                return "Settings and key (or right-click the card)";
            }
            if (this.over(this.starX(), this.mouseX, this.mouseY)) {
                return this.favorite() ? "Remove from favorites" : "Add to favorites";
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

            int fill = UiTheme.lerpColor(UiTheme.CARD, UiTheme.CARD_HOVER, this.hoverAnim);
            fill = UiTheme.lerpColor(fill, UiTheme.withAlpha(UiTheme.accent(), 1f), this.anim * 0.10f);
            int border = UiTheme.lerpColor(
                    UiTheme.lerpColor(UiTheme.BORDER, UiTheme.BORDER_STRONG, this.hoverAnim),
                    UiTheme.withAlpha(UiTheme.accent(), 0.7f), this.anim);

            UiTheme.rrect(g, this.x, this.y, this.w, this.h, 6, fill);
            UiTheme.rrectBorder(g, this.x, this.y, this.w, this.h, 6, border);

            // Точка-индикатор состояния слева
            int dotColor = UiTheme.lerpColor(0xFF3A3F57, UiTheme.accent(), this.anim);
            UiTheme.rrect(g, this.x + 7, this.y + this.h / 2 - 3, 6, 6, 3, dotColor);
            if (this.anim > 0.05f) {
                UiTheme.rrect(g, this.x + 5, this.y + this.h / 2 - 5, 10, 10, 5, UiTheme.withAlpha(UiTheme.accent(), 0.25f * this.anim));
            }

            int textX = this.x + 19;
            int iconsLeft = (this.hoverAnim > 0.05f || fav) ? this.starX() : this.gearX();
            int textMax = iconsLeft - 4 - textX;

            String key = this.module.keybind().isBound() ? KeybindRow.keyName(this.module.keybind().key()) : null;
            int keyW = key != null ? ModFont.width(font, key) + 6 : 0;
            String name = UiTheme.fit(font, this.module.name(), textMax - (keyW > 0 ? keyW + 4 : 0));
            UiTheme.text(g, font, name, textX, this.y + 6, UiTheme.TEXT);

            if (key != null) {
                int kx = textX + ModFont.width(font, name) + 4;
                UiTheme.rrect(g, kx, this.y + 4, keyW, 11, 3, 0xFF0F111B);
                UiTheme.textCentered(g, font, key, kx + keyW / 2, this.y + 6, UiTheme.TEXT_DIM);
            }

            UiTheme.textFit(g, font, this.module.description(), textX, this.y + 19, textMax, UiTheme.TEXT_FAINT);

            // Иконки: звезда (видна при наведении или если в избранном), настройки, переключатель
            boolean starOver = this.hovered && this.over(this.starX(), this.mouseX, this.mouseY);
            boolean gearOver = this.hovered && this.over(this.gearX(), this.mouseX, this.mouseY);
            this.starHover = UiTheme.approach(this.starHover, starOver ? 1f : 0f, dt, 18f);
            this.gearHover = UiTheme.approach(this.gearHover, gearOver ? 1f : 0f, dt, 18f);

            int cy = this.y + this.h / 2;
            float starVis = fav ? 1f : this.hoverAnim;
            if (starVis > 0.02f) {
                int sc = fav ? 0xFFF5B83D : UiTheme.lerpColor(UiTheme.TEXT_FAINT, 0xFFFFFFFF, this.starHover);
                drawStar(g, this.starX() + ICON_W / 2, cy, UiTheme.withAlpha(sc, starVis), fav);
            }

            int gx = this.gearX();
            if (this.gearHover > 0.02f) {
                UiTheme.rrect(g, gx, this.y + 7, ICON_W, this.h - 14, 4, UiTheme.withAlpha(UiTheme.accent(), 0.8f * this.gearHover));
            }
            drawIcon(g, Icon.SLIDERS, gx + ICON_W / 2, cy,
                    UiTheme.lerpColor(UiTheme.TEXT_FAINT, 0xFFFFFFFF, Math.max(this.gearHover, this.hoverAnim * 0.5f)));

            drawSwitch(g, this.switchX(), cy - 6, 22, 12, this.anim);
        }

        @Override
        public boolean mouseClicked(double mx, double my, int button) {
            if (button == 0 && (this.favorite() || this.hoverAnim > 0.05f) && this.over(this.starX(), mx, my)) {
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

    /** Пятиконечная звезда линиями (заполненная - если filled). */
    public static void drawStar(GuiGraphicsExtractor g, int cx, int cy, int color, boolean filled) {
        float[] px = new float[10];
        float[] py = new float[10];
        for (int i = 0; i < 10; i++) {
            double a = -Math.PI / 2 + i * Math.PI / 5;
            float r = i % 2 == 0 ? 5.2f : 2.3f;
            px[i] = cx + (float) Math.cos(a) * r;
            py[i] = cy + 0.5f + (float) Math.sin(a) * r;
        }
        if (filled) {
            for (int i = 0; i < 10; i++) {
                UiTheme.line(g, cx, cy + 0.5f, px[i], py[i], 2.2f, color);
            }
        }
        for (int i = 0; i < 10; i++) {
            int j = (i + 1) % 10;
            UiTheme.line(g, px[i], py[i], px[j], py[j], 1.1f, color);
        }
    }
}
