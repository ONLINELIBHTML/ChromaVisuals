package net.developer.chromavisuals.client.gui.components;

import net.developer.chromavisuals.client.ModFont;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import org.lwjgl.glfw.GLFW;

import java.util.function.Consumer;

/**
 * Однострочное текстовое поле в стиле меню: курсор, Backspace/Delete,
 * стрелки/Home/End, Ctrl+A/C/V/X, горизонтальная прокрутка длинного текста.
 */
public final class TextField extends UiElement {

    private String value = "";
    private int cursor;
    private boolean selectAll;
    private boolean focused;
    private float caretTime;
    private float focusAnim;

    private final String hint;
    private int maxLength = 64;
    private int rightPadding;
    private String prefix = "";
    private boolean numeric;
    private boolean invalid;
    private Consumer<String> onChange;
    private Runnable onEnter;

    public TextField(String hint) {
        this.hint = hint;
    }

    public TextField maxLength(int max) {
        this.maxLength = max;
        return this;
    }

    /** Резерв справа (например, под иконку), чтобы текст не заезжал под неё. */
    public TextField rightPadding(int px) {
        this.rightPadding = px;
        return this;
    }

    /** Короткая подпись слева внутри поля (например, X, Y, Z). */
    public TextField prefix(String text) {
        this.prefix = text == null ? "" : text;
        return this;
    }

    /** Разрешает вводить только числа: цифры, минус, точку и запятую. */
    public TextField numeric() {
        this.numeric = true;
        return this;
    }

    /** Подсвечивает поле красным (значение не распознано). */
    public void setInvalid(boolean invalid) {
        this.invalid = invalid;
    }

    private int prefixOffset(Font font) {
        return this.prefix.isEmpty() ? 0 : UiTheme.width(font, this.prefix) + 8;
    }

    private String sanitize(String text) {
        if (!this.numeric) {
            return text;
        }

        StringBuilder out = new StringBuilder();
        for (char c : text.toCharArray()) {
            if ((c >= '0' && c <= '9') || c == '-' || c == '.' || c == ',') {
                out.append(c);
            }
        }
        return out.toString();
    }

    public TextField onChange(Consumer<String> listener) {
        this.onChange = listener;
        return this;
    }

    public TextField onEnter(Runnable listener) {
        this.onEnter = listener;
        return this;
    }

    public String value() {
        return this.value;
    }

    public void setValue(String text) {
        this.value = text == null ? "" : text;

        if (this.value.length() > this.maxLength) {
            this.value = this.value.substring(0, safeEnd(this.value, this.maxLength));
        }

        this.cursor = this.value.length();
        this.selectAll = false;
    }

    public boolean isFocused() {
        return this.focused;
    }

    public void setFocused(boolean focused) {
        if (this.focused != focused) {
            this.focused = focused;
            this.selectAll = false;
            this.caretTime = 0f;
        }
    }

    private void changed() {
        if (this.onChange != null) {
            this.onChange.accept(this.value);
        }
    }

    private void insert(String text) {
        text = this.sanitize(text);
        int room = this.maxLength - (this.selectAll ? 0 : this.value.length());
        int end = safeEnd(text, Math.max(0, Math.min(room, text.length())));
        // An empty clipboard, filtered numeric character or incomplete glyph is not a replacement.
        if (end == 0) return;
        text = text.substring(0, end);
        if (this.selectAll) {
            this.value = "";
            this.cursor = 0;
            this.selectAll = false;
        }
        this.value = this.value.substring(0, this.cursor) + text + this.value.substring(this.cursor);
        this.cursor += text.length();
        this.changed();
    }

    /** Never cut a supplementary character between its two UTF-16 units. */
    private static int safeEnd(String text, int end) {
        return end > 0 && end < text.length() && Character.isSurrogatePair(text.charAt(end - 1), text.charAt(end))
                ? end - 1 : end;
    }

    public boolean charTyped(CharacterEvent event) {
        if (!this.focused || !event.isAllowedChatCharacter()) {
            return false;
        }

        this.insert(event.codepointAsString());
        return true;
    }

    public boolean keyPressed(KeyEvent event) {
        if (!this.focused) {
            return false;
        }

        int key = event.key();
        boolean ctrl = event.hasControlDown();

        if (ctrl && key == GLFW.GLFW_KEY_A) {
            this.selectAll = !this.value.isEmpty();
            this.cursor = this.value.length();
            return true;
        }

        if (ctrl && key == GLFW.GLFW_KEY_C) {
            Minecraft.getInstance().keyboardHandler.setClipboard(this.value);
            return true;
        }

        if (ctrl && key == GLFW.GLFW_KEY_X) {
            Minecraft.getInstance().keyboardHandler.setClipboard(this.value);
            this.value = "";
            this.cursor = 0;
            this.selectAll = false;
            this.changed();
            return true;
        }

        if (ctrl && key == GLFW.GLFW_KEY_V) {
            String clip = Minecraft.getInstance().keyboardHandler.getClipboard();
            if (clip != null) {
                this.insert(clip.replaceAll("[\\r\\n\\t]", " "));
            }
            return true;
        }

        switch (key) {
            case GLFW.GLFW_KEY_BACKSPACE -> {
                if (this.selectAll) {
                    this.value = "";
                    this.cursor = 0;
                    this.selectAll = false;
                    this.changed();
                } else if (this.cursor > 0) {
                    int from = this.value.offsetByCodePoints(this.cursor, -1);

                    if (ctrl) {
                        while (from > 0 && this.value.charAt(from - 1) != ' ') {
                            from--;
                        }
                    }

                    this.value = this.value.substring(0, from) + this.value.substring(this.cursor);
                    this.cursor = from;
                    this.changed();
                }
                return true;
            }
            case GLFW.GLFW_KEY_DELETE -> {
                if (this.selectAll) {
                    this.value = "";
                    this.cursor = 0;
                    this.selectAll = false;
                    this.changed();
                } else if (this.cursor < this.value.length()) {
                    this.value = this.value.substring(0, this.cursor) + this.value.substring(this.value.offsetByCodePoints(this.cursor, 1));
                    this.changed();
                }
                return true;
            }
            case GLFW.GLFW_KEY_LEFT -> {
                this.selectAll = false;
                if (this.cursor > 0) this.cursor = this.value.offsetByCodePoints(this.cursor, -1);
                return true;
            }
            case GLFW.GLFW_KEY_RIGHT -> {
                this.selectAll = false;
                if (this.cursor < this.value.length()) this.cursor = this.value.offsetByCodePoints(this.cursor, 1);
                return true;
            }
            case GLFW.GLFW_KEY_HOME -> {
                this.selectAll = false;
                this.cursor = 0;
                return true;
            }
            case GLFW.GLFW_KEY_END -> {
                this.selectAll = false;
                this.cursor = this.value.length();
                return true;
            }
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> {
                if (this.onEnter != null) {
                    this.onEnter.run();
                }
                return true;
            }
            default -> {
                // Остальные клавиши (кроме Esc/Tab) не должны "протекать" дальше, пока идёт ввод.
                return key != GLFW.GLFW_KEY_ESCAPE && key != GLFW.GLFW_KEY_TAB;
            }
        }
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        return button == 0;
    }

    /** Позиция курсора по X клика (в пределах текстовой области). */
    public void placeCursorAt(Font font, double mx) {
        int textX = this.x + 8 + this.prefixOffset(font);
        Viewport viewport = this.viewport(font);
        String visible = viewport.text();
        int at = 0;
        int left = 0;
        for (int next; at < visible.length(); at = next) {
            next = visible.offsetByCodePoints(at, 1);
            int right = ModFont.width(font, visible.substring(0, next));
            if (mx - textX < (left + right) / 2.0) break;
            left = right;
        }
        this.cursor = viewport.start() + at;
        this.selectAll = false;
        this.caretTime = 0f;
    }

    private record Viewport(int start, String text) {}

    /** Carry the actual start: a clipped window may show a prefix, middle or suffix. */
    private Viewport viewport(Font font) {
        int maxW = this.w - 16 - this.rightPadding - this.prefixOffset(font);
        if (ModFont.width(font, this.value) <= maxW) return new Viewport(0, this.value);
        String before = this.value.substring(0, this.cursor);
        int start = this.cursor - ModFont.tail(font, before, maxW).length();
        // The font's width helpers return UTF-16 substrings; skip a partially visible glyph on either edge.
        if (safeEnd(this.value, start) != start) start++;
        String rest = this.value.substring(start);
        int end = safeEnd(rest, ModFont.head(font, rest, maxW).length());
        return new Viewport(start, rest.substring(0, end));
    }

    @Override
    public void render(GuiGraphicsExtractor g, Font font, float dt) {
        this.focusAnim = UiTheme.approach(this.focusAnim, this.focused ? 1f : 0f, dt, 16f);
        this.caretTime += dt;

        int bg = UiTheme.lerpColor(0xFF10121C, 0xFF151827, Math.max(this.hoverAnim * 0.6f, this.focusAnim));
        int border = UiTheme.lerpColor(UiTheme.BORDER, UiTheme.accent(), this.focusAnim);

        if (this.invalid) {
            border = UiTheme.DANGER;
        }

        UiTheme.rrect(g, this.x, this.y, this.w, this.h, 5, bg);
        UiTheme.rrectBorder(g, this.x, this.y, this.w, this.h, 5, border);

        int ty = this.y + (this.h - font.lineHeight) / 2 + 1;
        int off = this.prefixOffset(font);
        int textX = this.x + 8 + off;
        int maxW = this.w - 16 - this.rightPadding - off;

        if (!this.prefix.isEmpty()) {
            UiTheme.text(g, font, this.prefix, this.x + 8, ty, this.focused ? UiTheme.accentLight() : UiTheme.TEXT_DIM);
        }

        if (this.value.isEmpty()) {
            UiTheme.textFit(g, font, this.hint, textX, ty, maxW, UiTheme.TEXT_FAINT);

            if (this.focused && (int) (this.caretTime * 2.2f) % 2 == 0) {
                UiTheme.fill(g, textX, ty - 1, textX + 1, ty + font.lineHeight, UiTheme.TEXT);
            }
            return;
        }

        Viewport viewport = this.viewport(font);
        String shown = viewport.text();

        if (this.selectAll && this.focused) {
            UiTheme.fill(g, textX - 1, ty - 2, textX + 1 + ModFont.width(font, shown), ty + font.lineHeight + 1,
                    UiTheme.withAlpha(UiTheme.accent(), 0.45f));
        }

        UiTheme.text(g, font, shown, textX, ty, UiTheme.TEXT);

        if (this.focused && !this.selectAll && (int) (this.caretTime * 2.2f) % 2 == 0) {
            int local = Math.max(0, Math.min(shown.length(), this.cursor - viewport.start()));
            int cx = textX + ModFont.width(font, shown.substring(0, local));
            UiTheme.fill(g, cx, ty - 1, cx + 1, ty + font.lineHeight, UiTheme.TEXT);
        }
    }
}
