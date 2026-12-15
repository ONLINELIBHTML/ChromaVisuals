package net.developer.chromavisuals.client.gui.components;

import net.developer.chromavisuals.client.ModFont;
import net.developer.chromavisuals.ModConfig;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/**
 * Палитра и примитивы отрисовки интерфейса мода: скруглённые панели, тени,
 * текст с обрезкой. Весь код меню рисует только через эти методы, поэтому
 * плавное появление окна ({@link #fade}) работает сразу для всех элементов.
 */
public final class UiTheme {

    // Нейтральная тёмная палитра "матового стекла"
    /** Высота строки настроек (компактная). */
    public static final int ROW_H = 24;

    public static final int WINDOW_BG = 0xD00B0D16;
    public static final int WINDOW_BG_TOP = 0xEE151826;
    public static final int PANEL = 0xFF141724;
    public static final int CARD = 0xFF181B2B;
    public static final int CARD_HOVER = 0xFF1F2336;
    public static final int BORDER = 0x26FFFFFF;
    public static final int BORDER_STRONG = 0x44FFFFFF;
    public static final int TRACK = 0xFF262A3F;

    public static final int TEXT = 0xFFF1F3FA;
    public static final int TEXT_DIM = 0xFFA4A9C0;
    public static final int TEXT_FAINT = 0xFF6B7088;

    public static final int DANGER = 0xFFE5484D;
    public static final int SUCCESS = 0xFF3DD68C;
    public static final int WARNING = 0xFFF5B83D;

    /** Множитель прозрачности для всей отрисовки (плавное появление окна). */
    public static float fade = 1.0f;

    private UiTheme() {
    }

    public static int argb(int r, int g, int b) {
        return 0xFF000000 | ((r & 0xFF) << 16) | ((g & 0xFF) << 8) | (b & 0xFF);
    }

    public static int accent() {
        return argb(ModConfig.menuAccentR, ModConfig.menuAccentG, ModConfig.menuAccentB);
    }

    /** Осветлённый акцент - для текста и подсветки поверх тёмного фона. */
    public static int accentLight() {
        return lerpColor(accent(), 0xFFFFFFFF, 0.35f);
    }

    /** Акцент HUD: цвет меню, если включена синхронизация, иначе классический фиолетовый. */
    public static int hudAccent() {
        return ModConfig.hudSyncAccent ? accent() : 0xFF7700EE;
    }

    /** Тёмный фон HUD-панелей с лёгким оттенком акцента. */
    public static int hudPanel(int alpha) {
        int base = ModConfig.hudSyncAccent ? lerpColor(0xFF08080F, accent(), 0.10f) : 0xFF100A20;
        return (alpha << 24) | (base & 0x00FFFFFF);
    }

    /**
     * Акцентная полоска HUD-элемента: слева, если элемент в левой половине экрана,
     * и справа, если в правой (чтобы она всегда смотрела к ближайшему краю).
     */
    public static void hudAccentBar(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
        int screenW = net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScaledWidth();
        boolean right = x + w / 2 > screenW / 2;

        if (right) {
            g.fill(x + w - 2, y, x + w, y + h, color);
        } else {
            g.fill(x, y, x + 2, y + h, color);
        }
    }

    public static int accentDark() {
        return lerpColor(accent(), 0xFF000000, 0.45f);
    }

    public static int withAlpha(int color, float alpha01) {
        int a = Math.round(((color >>> 24) & 0xFF) * clamp01(alpha01));
        return (a << 24) | (color & 0x00FFFFFF);
    }

    public static int lerpColor(int from, int to, float t) {
        t = clamp01(t);
        int a = Math.round(lerp((from >>> 24) & 0xFF, (to >>> 24) & 0xFF, t));
        int r = Math.round(lerp((from >> 16) & 0xFF, (to >> 16) & 0xFF, t));
        int g = Math.round(lerp((from >> 8) & 0xFF, (to >> 8) & 0xFF, t));
        int b = Math.round(lerp(from & 0xFF, to & 0xFF, t));
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    public static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    public static float clamp01(float v) {
        return v < 0f ? 0f : Math.min(v, 1f);
    }

    private static int f(int color) {
        if (fade >= 0.999f) {
            return color;
        }
        return withAlpha(color, fade);
    }

    /** Плавное приближение значения к цели (экспоненциально, не зависит от FPS). */
    public static float approach(float current, float target, float dt, float speed) {
        float k = 1f - (float) Math.exp(-speed * ModConfig.menuAnimationSpeed * dt);
        return current + (target - current) * k;
    }

    public static void fill(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int color) {
        if (x2 > x1 && y2 > y1) {
            g.fill(x1, y1, x2, y2, f(color));
        }
    }

    public static void gradientV(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int top, int bottom) {
        if (x2 > x1 && y2 > y1) {
            g.fillGradient(x1, y1, x2, y2, f(top), f(bottom));
        }
    }

    /**
     * Физических пикселей на один GUI-пиксель. Экран обновляет значение каждый кадр;
     * скругления рисуются с таким разрешением (не больше 2x), чтобы края были гладкими.
     */
    public static int deviceScale = 1;

    private static int ss() {
        return Math.max(1, Math.min(2, deviceScale));
    }

    private static void beginDevice(GuiGraphicsExtractor g, int scale) {
        if (scale > 1) {
            g.pose().pushMatrix();
            g.pose().scale(1f / scale, 1f / scale);
        }
    }

    private static void endDevice(GuiGraphicsExtractor g, int scale) {
        if (scale > 1) {
            g.pose().popMatrix();
        }
    }

    private static int clampRadius(int r, int w, int h) {
        return Math.max(0, Math.min(r, Math.min(w, h) / 2));
    }

    private static float edge(float radius, float yc) {
        float d = radius - yc;

        if (d <= 0f) {
            return 0f;
        }

        return radius - (float) Math.sqrt(Math.max(0f, radius * radius - d * d));
    }

    private static int scaleAlpha(int color, float coverage) {
        int a = Math.round(((color >>> 24) & 0xFF) * Math.max(0f, Math.min(1f, coverage)));
        return (a << 24) | (color & 0x00FFFFFF);
    }

    private static void span(GuiGraphicsExtractor g, int y, float x1, float x2, int color) {
        if (x2 <= x1) {
            return;
        }

        int a = (int) Math.ceil(x1);
        int b = (int) Math.floor(x2);

        if (a > b) {
            int px = (int) Math.floor(x1);
            g.fill(px, y, px + 1, y + 1, scaleAlpha(color, x2 - x1));
            return;
        }

        if (b > a) {
            g.fill(a, y, b, y + 1, color);
        }

        if (x1 < a - 0.04f) {
            g.fill(a - 1, y, a, y + 1, scaleAlpha(color, a - x1));
        }

        if (x2 > b + 0.04f) {
            g.fill(b, y, b + 1, y + 1, scaleAlpha(color, x2 - b));
        }
    }

    /** Скруглённый прямоугольник со сглаженными краями: 4 угла-текстуры и 3 заливки. */
    public static void rrect(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, int color) {
        if (w <= 0 || h <= 0) {
            return;
        }

        int c = f(color);
        r = clampRadius(r, w, h);

        if (r == 0) {
            g.fill(x, y, x + w, y + h, c);
            return;
        }

        Identifier tex = ShapeTextures.get(r, scale(), false);

        if (tex == null) {
            rrectFast(g, x, y, w, h, r, color);
            return;
        }

        corners(g, tex, x, y, w, h, r, c);
        g.fill(x + r, y, x + w - r, y + r, c);
        g.fill(x + r, y + h - r, x + w - r, y + h, c);
        g.fill(x, y + r, x + w, y + h - r, c);
    }

    private static int scale() {
        return Math.max(1, Math.min(8, deviceScale));
    }

    private static void corners(GuiGraphicsExtractor g, Identifier tex, int x, int y, int w, int h, int r, int color) {
        int device = r * scale();
        int size = device * 2;

        g.blit(RenderPipelines.GUI_TEXTURED, tex, x, y, 0f, 0f, r, r, device, device, size, size, color);
        g.blit(RenderPipelines.GUI_TEXTURED, tex, x + w - r, y, (float) device, 0f, r, r, device, device, size, size, color);
        g.blit(RenderPipelines.GUI_TEXTURED, tex, x, y + h - r, 0f, (float) device, r, r, device, device, size, size, color);
        g.blit(RenderPipelines.GUI_TEXTURED, tex, x + w - r, y + h - r, (float) device, (float) device, r, r, device, device, size, size, color);
    }

    private static void rrectFast(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, int color) {
        int c = f(color);
        r = clampRadius(r, w, h);

        for (int i = 0; i < r; i++) {
            int in = (int) Math.round(edge(r, i + 0.5f));
            g.fill(x + in, y + i, x + w - in, y + i + 1, c);
            g.fill(x + in, y + h - 1 - i, x + w - in, y + h - i, c);
        }

        g.fill(x, y + r, x + w, y + h - r, c);
    }

    /** Скруглённая рамка толщиной 1 GUI-пиксель со сглаженными углами. */
    public static void rrectBorder(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, int color) {
        if (w <= 2 || h <= 2) {
            return;
        }

        int c = f(color);
        r = clampRadius(r, w, h);

        if (r == 0) {
            g.fill(x, y, x + w, y + 1, c);
            g.fill(x, y + h - 1, x + w, y + h, c);
            g.fill(x, y + 1, x + 1, y + h - 1, c);
            g.fill(x + w - 1, y + 1, x + w, y + h - 1, c);
            return;
        }

        Identifier tex = ShapeTextures.get(r, scale(), true);

        if (tex == null) {
            rrectBorderFast(g, x, y, w, h, r, c);
            return;
        }

        corners(g, tex, x, y, w, h, r, c);
        g.fill(x + r, y, x + w - r, y + 1, c);
        g.fill(x + r, y + h - 1, x + w - r, y + h, c);
        g.fill(x, y + r, x + 1, y + h - r, c);
        g.fill(x + w - 1, y + r, x + w, y + h - r, c);
    }

    private static void rrectBorderFast(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, int c) {
        g.fill(x + r, y, x + w - r, y + 1, c);
        g.fill(x + r, y + h - 1, x + w - r, y + h, c);
        g.fill(x, y + r, x + 1, y + h - r, c);
        g.fill(x + w - 1, y + r, x + w, y + h - r, c);

        for (int i = 0; i < r; i++) {
            int in = (int) Math.round(edge(r, i + 0.5f));
            int end = i == 0 ? r : Math.max(in + 1, (int) Math.round(edge(r, i - 0.5f)));
            g.fill(x + in, y + i, x + end, y + i + 1, c);
            g.fill(x + w - end, y + i, x + w - in, y + i + 1, c);
            g.fill(x + in, y + h - 1 - i, x + end, y + h - i, c);
            g.fill(x + w - end, y + h - 1 - i, x + w - in, y + h - i, c);
        }
    }

    /** Панель: заливка + тонкая рамка. */
    public static void panel(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, int fill, int border) {
        rrect(g, x, y, w, h, r, fill);
        rrectBorder(g, x, y, w, h, r, border);
    }

    /** Мягкая тень вокруг скруглённой панели (несколько полупрозрачных слоёв). */
    public static void shadow(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, int spread, int maxAlpha) {
        // Два слоя вместо spread/2: на вид почти так же, но каждая панель HUD рисуется заметно дешевле
        int outer = Math.max(2, spread);
        int inner = Math.max(1, spread / 3);
        rrect(g, x - outer, y - outer + 2, w + outer * 2, h + outer * 2, r + outer, (Math.round(maxAlpha * 0.18f) << 24));
        rrect(g, x - inner, y - inner + 2, w + inner * 2, h + inner * 2, r + inner, (Math.round(maxAlpha * 0.32f) << 24));
    }

    /** Линия заданной толщины (в GUI-пикселях) с субпиксельным разрешением - для иконок. */
    public static void line(GuiGraphicsExtractor g, float x1, float y1, float x2, float y2, float thickness, int color) {
        int c = f(color);
        int s = ss();
        beginDevice(g, s);

        float dx = (x2 - x1) * s;
        float dy = (y2 - y1) * s;
        float length = (float) Math.sqrt(dx * dx + dy * dy);
        int steps = Math.max(1, (int) Math.ceil(length * 2));
        float th = Math.max(1f, thickness * s);
        float half = th / 2f;

        for (int i = 0; i <= steps; i++) {
            float t = (float) i / steps;
            float px = x1 * s + dx * t;
            float py = y1 * s + dy * t;
            int ix = Math.round(px - half);
            int iy = Math.round(py - half);
            int size = Math.max(1, Math.round(th));
            g.fill(ix, iy, ix + size, iy + size, c);
        }

        endDevice(g, s);
    }

    public static void text(GuiGraphicsExtractor g, Font font, String s, int x, int y, int color) {
        ModFont.draw(g, font, s, x, y, f(color), false);
    }

    public static int widthBold(Font font, String s) {
        return ModFont.widthBold(font, s);
    }

    public static int width(Font font, String s) {
        return ModFont.width(font, s);
    }

    public static void textBold(GuiGraphicsExtractor g, Font font, String s, int x, int y, int color) {
        ModFont.drawBold(g, font, s, x, y, f(color), false);
    }

    public static void textShadow(GuiGraphicsExtractor g, Font font, String s, int x, int y, int color) {
        ModFont.draw(g, font, s, x, y, f(color), true);
    }

    public static void textCentered(GuiGraphicsExtractor g, Font font, String s, int cx, int y, int color) {
        ModFont.draw(g, font, s, cx - ModFont.width(font, s) / 2, y, f(color), false);
    }

    /** Текст, обрезанный до maxW пикселей с многоточием. */
    public static String fit(Font font, String s, int maxW) {
        if (maxW <= 0) {
            return "";
        }
        if (ModFont.width(font, s) <= maxW) {
            return s;
        }
        String ellipsis = "…";
        int limit = maxW - ModFont.width(font, ellipsis);
        if (limit <= 0) {
            return "";
        }
        return ModFont.head(font, s, limit) + ellipsis;
    }

    public static void textFit(GuiGraphicsExtractor g, Font font, String s, int x, int y, int maxW, int color) {
        text(g, font, fit(font, s, maxW), x, y, color);
    }

    /** Перенос по словам на maxLines строк; последняя строка обрезается с многоточием. */
    public static java.util.List<String> wrap(Font font, String text, int maxW, int maxLines) {
        java.util.List<String> lines = new java.util.ArrayList<>();

        if (text == null || text.isEmpty() || maxW <= 0 || maxLines <= 0) {
            return lines;
        }

        String[] words = text.split(" ");
        StringBuilder line = new StringBuilder();

        for (int i = 0; i < words.length; i++) {
            String word = words[i];
            String candidate = line.length() == 0 ? word : line + " " + word;

            if (ModFont.width(font, candidate) <= maxW) {
                line.setLength(0);
                line.append(candidate);
                continue;
            }

            if (line.length() > 0) {
                lines.add(line.toString());
                line.setLength(0);

                if (lines.size() == maxLines) {
                    break;
                }
            }

            // Слово длиннее строки режем по ширине
            while (ModFont.width(font, word) > maxW) {
                String part = ModFont.head(font, word, maxW);
                if (part.isEmpty()) {
                    return lines;
                }
                lines.add(part);
                word = word.substring(part.length());

                if (lines.size() == maxLines) {
                    break;
                }
            }

            if (lines.size() == maxLines) {
                break;
            }

            line.append(word);
        }

        if (line.length() > 0 && lines.size() < maxLines) {
            lines.add(line.toString());
        }

        // Если текст не поместился целиком - многоточие на последней строке
        String joined = String.join(" ", lines);
        if (lines.size() == maxLines && joined.length() < text.length()) {
            int last = lines.size() - 1;
            lines.set(last, fit(font, lines.get(last) + "…", maxW));
        }

        return lines;
    }
}
