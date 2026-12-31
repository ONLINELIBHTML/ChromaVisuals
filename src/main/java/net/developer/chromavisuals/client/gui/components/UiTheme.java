package net.developer.chromavisuals.client.gui.components;

import net.developer.chromavisuals.module.visuals.NeonStudioModule;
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

    public static int WINDOW_BG = 0xD00B0D16;
    public static int WINDOW_BG_TOP = 0xEE151826;
    public static int PANEL = 0xFF141724;
    public static int CARD = 0xFF181B2B;
    public static int CARD_HOVER = 0xFF1F2336;
    public static int BORDER = 0x26FFFFFF;
    public static int BORDER_STRONG = 0x44FFFFFF;
    public static int TRACK = 0xFF262A3F;

    public static int TEXT = 0xFFF1F3FA;
    public static int TEXT_DIM = 0xFFA4A9C0;
    public static int TEXT_FAINT = 0xFF6B7088;

    public static final int DANGER = 0xFFE5484D;
    public static final int SUCCESS = 0xFF3DD68C;
    public static final int WARNING = 0xFFF5B83D;

    /** Темы меню. Rainbow: стандартные цвета, но акцент переливается. */
    public static final String[] THEMES = {"Default", "Pure Black", "Pure White", "Midnight", "Rainbow", "Custom",
            "Amethyst", "Arctic", "Crimson", "Sakura", "Obsidian", "Galaxy", "Sunset"};
    private static final int[] INK = {0xFFC296FF,0xFF6EF4FF,0xFFFF526E,0xFFFFA3CB,0xFFCCD4EF,0xFF818AFF,0xFFFFAB64};
    private static final int[][] GLASS = new int[INK.length][];


    private static final int[] NEON = {0xE2090B19, 0xEF16182D, 0xFF101326, 0xFF191D35, 0xFF252B49,
            0x386F87D8, 0x897C9DF5, 0xFF303657, 0xFFF4F6FF, 0xFFBDC6E5, 0xFF939FC4};

    static {
        for (int i=0;i<INK.length;i++) {
            int[] colors = GLASS[i] = NEON.clone();
            for (int j : new int[]{0,1,2,3,4,5,6,7})
                colors[j] = (colors[j]&0xFF000000) | (lerpColor(colors[j],INK[i],j<5?0.085f:0.5f)&0xFFFFFF);
        }
    }

    private static final int[] DEFAULTS = {0xD00B0D16, 0xEE151826, 0xFF141724, 0xFF181B2B, 0xFF1F2336, 0x26FFFFFF, 0x44FFFFFF,
            0xFF262A3F, 0xFFF1F3FA, 0xFFA4A9C0, 0xFF6B7088};

    private static void set(int[] c) {
        WINDOW_BG = c[0];
        WINDOW_BG_TOP = c[1];
        PANEL = c[2];
        CARD = c[3];
        CARD_HOVER = c[4];
        BORDER = c[5];
        BORDER_STRONG = c[6];
        TRACK = c[7];
        TEXT = c[8];
        TEXT_DIM = c[9];
        TEXT_FAINT = c[10];
    }

    /** Цвета окна меню по выбранной теме (вызывается перед отрисовкой меню). */
    public static void applyTheme() {
        applyTheme(ModConfig.menuTheme);
    }

    /** Свой цвет акцента для отдельного окна (например, плеера) или 0. */
    public static int accentOverride;
    /** Тема Rainbow включена в текущем окне. */
    private static boolean rainbowNow;

    /** Масштаб окна меню (pose scale). Модели игрока в окне рисуются без него, поэтому координаты умножаются. */
    public static float uiScale = 1f;

    /** Меню с темой сейчас рисуется: текст подстраивается под фон, чтобы его было видно. */
    public static boolean menuActive;

    public static void applyTheme(int theme) {
        menuActive = true;
        rainbowNow = theme == 4;
        if (theme>=6 && theme<THEMES.length) { set(GLASS[theme-6]); return; }
        switch (theme) {
            case 0 -> set(NeonStudioModule.themed() ? NEON : DEFAULTS);
            case 1 -> set(new int[]{0xF0000000, 0xFF050505, 0xFF000000, 0xFF0A0A0A, 0xFF161616, 0x22FFFFFF, 0x40FFFFFF,
                    0xFF1E1E1E, 0xFFF4F4F4, 0xFFA8A8A8, 0xFF6A6A6A});
            case 2 -> set(new int[]{0xF2F3F4F8, 0xFFFFFFFF, 0xFFFFFFFF, 0xFFF0F1F5, 0xFFE3E5ED, 0x24000000, 0x44000000,
                    0xFFD3D6E0, 0xFF14161E, 0xFF4A4F63, 0xFF8A8FA3});
            case 3 -> set(new int[]{0xD8070B1C, 0xEE0E1630, 0xFF0C1430, 0xFF111B3B, 0xFF18244B, 0x2690B0FF, 0x4490B0FF,
                    0xFF1C2A55, 0xFFEAF0FF, 0xFF9AA8D0, 0xFF62709A});
            case 5 -> {
                int bg = argb(ModConfig.menuBgR, ModConfig.menuBgG, ModConfig.menuBgB);
                int text = argb(ModConfig.menuTextR, ModConfig.menuTextG, ModConfig.menuTextB);
                boolean light = (ModConfig.menuBgR * 299 + ModConfig.menuBgG * 587 + ModConfig.menuBgB * 114) / 1000 > 140;
                int line = light ? 0x000000 : 0xFFFFFF;
                set(new int[]{(0xEE << 24) | (bg & 0xFFFFFF), lerpColor(bg, text, 0.04f), bg, lerpColor(bg, text, 0.05f),
                        lerpColor(bg, text, 0.10f), (0x26 << 24) | line, (0x44 << 24) | line, lerpColor(bg, text, 0.16f),
                        text, lerpColor(text, bg, 0.35f), lerpColor(text, bg, 0.6f)});
            }
            default -> set(DEFAULTS);
        }
    }

    /** Вернуть стандартные цвета (для HUD и остального, что рисуется вне меню). */
    public static void resetTheme() {
        menuActive = false;
        set(DEFAULTS);
        accentOverride = 0;
        rainbowNow = false;
    }

    /** Цвет акцента с учётом темы Rainbow (оттенок плавно меняется). */
    private static int rainbowAccent() {
        float hue = (System.currentTimeMillis() % 6000L) / 6000f;
        return 0xFF000000 | (java.awt.Color.HSBtoRGB(hue, 0.75f, 0.95f) & 0xFFFFFF);
    }

    /** Множитель прозрачности для всей отрисовки (плавное появление окна). */
    public static float fade = 1.0f;

    private UiTheme() {
    }

    public static int argb(int r, int g, int b) {
        return 0xFF000000 | ((r & 0xFF) << 16) | ((g & 0xFF) << 8) | (b & 0xFF);
    }

    public static int accent() {
        if (accentOverride != 0) {
            return accentOverride;
        }
        if (rainbowNow || ModConfig.menuTheme == 4) {
            return rainbowAccent();
        }
        if (ModConfig.menuTheme>=6 && ModConfig.menuTheme<THEMES.length) return INK[ModConfig.menuTheme-6];
        if (NeonStudioModule.themed()) return NeonStudioModule.accent();
        return argb(ModConfig.menuAccentR, ModConfig.menuAccentG, ModConfig.menuAccentB);
    }

    /** Осветлённый акцент - для текста и подсветки поверх тёмного фона. */
    public static int accentLight() {
        if (lightBackground()) {
            return lerpColor(accent(), 0xFF000000, 0.3f);
        }
        return lerpColor(accent(), 0xFFFFFFFF, 0.35f);
    }

    /** Акцент HUD: цвет меню, если включена синхронизация, иначе классический фиолетовый. */
    public static int hudAccent() {
        if (ModConfig.hudRainbow) {
            return rainbowAccent();
        }
        return ModConfig.hudSyncAccent ? accent() : 0xFF7700EE;
    }

    public static final String[] HUD_PRESETS = {"Default", "Pure Black", "Frost White", "Rainbow", "Clear"};

    /** Готовый вид HUD: выставляет сразу прозрачность, рамку, цвет панелей и т.д. */
    public static void applyHudPreset(int preset) {
        ModConfig.hudPreset = preset;
        ModConfig.hudRainbow = preset == 3;
        switch (preset) {
            case 1 -> hudLook(0, 0, 0, 0.9f, false, false, false, false);
            case 2 -> hudLook(235, 238, 245, 0.32f, true, true, false, true);
            case 3 -> hudLook(8, 8, 14, 0.75f, true, true, true, true);
            case 4 -> hudLook(0, 0, 0, 0.1f, false, false, false, false);
            default -> hudLook(11, 12, 20, 1.0f, true, true, true, true);
        }
    }

    private static void hudLook(int r, int g, int b, float opacity, boolean border, boolean shadow, boolean strip, boolean shine) {
        ModConfig.hudPanelR = r;
        ModConfig.hudPanelG = g;
        ModConfig.hudPanelB = b;
        ModConfig.hudOpacity = opacity;
        ModConfig.hudBorder = border;
        ModConfig.hudShadow = shadow;
        ModConfig.hudAccentStrip = strip;
        ModConfig.hudShine = shine;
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

    private static int luma(int c) {
        return (((c >> 16) & 0xFF) * 299 + ((c >> 8) & 0xFF) * 587 + (c & 0xFF) * 114) / 1000;
    }

    /** Светлый ли фон у текущей темы меню. */
    public static boolean lightBackground() {
        return menuActive && luma(PANEL) > 140;
    }

    /**
     * Цвет текста, который точно читается на фоне темы: если он слишком близок
     * к фону (белый текст на Pure White, тёмный на Pure Black), он сдвигается к цвету текста темы.
     */
    /** Пока true, цвет текста не подгоняется под тему (текст на цветной плашке). */
    private static boolean exactColor;

    public static int readable(int color) {
        if (!menuActive || exactColor) {
            return color;
        }
        int bg = luma(CARD);
        int diff = Math.abs(luma(color) - bg);
        if (diff >= 110) {
            return color;
        }
        float t = 1f - diff / 110f;
        int fixed = lerpColor(color | 0xFF000000, TEXT | 0xFF000000, Math.min(1f, 0.35f + t));
        return (color & 0xFF000000) | (fixed & 0xFFFFFF);
    }

    /**
     * Тёмные плашки, заданные числом (поля ввода, коробки, выбранный пункт), на светлой теме
     * становятся светлыми, иначе тёмный текст темы на них не видно.
     */
    private static int themedFill(int color) {
        if (!lightBackground()) {
            return color;
        }
        int alpha = color >>> 24;
        int r = (color >> 16) & 0xFF;
        int g = (color >> 8) & 0xFF;
        int b = color & 0xFF;
        int chroma = Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b));
        if (alpha < 0x60 || luma(color) >= 80 || chroma > 60) {
            return color; // светлые и цветные (акцент) не трогаем
        }
        int base = r - g > 20 ? lerpColor(DANGER, 0xFFFFFFFF, 0.78f) : luma(color) < 25 ? CARD_HOVER : CARD;
        return (Math.max(alpha, 0xC0) << 24) | (base & 0xFFFFFF);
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
        if ((color & 0xFFFFFF) == 0xFFFFFF && (color >>> 24) < 0x60 && lightBackground()) {
            color &= 0xFF000000; // тонкие белые линии-разделители на светлой теме делаем тёмными
        }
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
    /** Скруглённый прямоугольник точно заданного цвета (образцы цвета), без подстройки под тему. */
    public static void rrectExact(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, int color) {
        boolean was = exact;
        exact = true;
        try {
            rrect(g, x, y, w, h, r, color);
        } finally {
            exact = was;
        }
    }

    private static boolean exact;

    public static void rrect(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, int color) {
        if (w <= 0 || h <= 0) {
            return;
        }
        if (!exact) {
            color = themedFill(color);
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
        // Один повёрнутый прямоугольник вместо цепочки квадратиков: в десятки раз меньше элементов в кадре
        int c = f(color);
        float dx = x2 - x1;
        float dy = y2 - y1;
        float length = (float) Math.sqrt(dx * dx + dy * dy);
        float th = Math.max(0.5f, thickness);
        g.pose().pushMatrix();
        g.pose().translate(x1, y1);
        g.pose().rotate((float) Math.atan2(dy, dx));
        g.pose().translate(-th / 2f, -th / 2f);
        g.pose().scale((length + th) / 256f, th / 16f);
        g.fill(0, 0, 256, 16, c);
        g.pose().popMatrix();
    }

    private static String tr(String s) {
        return net.developer.chromavisuals.Translations.uiDraw(s);
    }

    public static void text(GuiGraphicsExtractor g, Font font, String s, int x, int y, int color) {
        ModFont.draw(g, font, tr(s), x, y, f(color), false);
    }

    /** Draw a player's input as measured, without looking up menu-label translations. */
    public static void textLiteral(GuiGraphicsExtractor g, Font font, String s, int x, int y, int color) {
        ModFont.drawLiteral(g, font, s, x, y, f(color), false);
    }

    /** Текст поверх цветной плашки: цвет берётся как есть, без подгонки под тему. */
    public static void textOn(GuiGraphicsExtractor g, Font font, String s, int x, int y, int color) {
        exactColor = true;
        try {
            ModFont.draw(g, font, s, x, y, f(color), false);
        } finally {
            exactColor = false;
        }
    }

    /** Чёрный или белый текст, смотря что лучше видно на цвете rgb. */
    public static int contrastOn(int rgb) {
        return luma(rgb & 0xFFFFFF) > 150 ? 0xFF101218 : 0xFFFFFFFF;
    }

    public static int widthBold(Font font, String s) {
        return ModFont.widthBold(font, tr(s));
    }

    public static int width(Font font, String s) {
        return ModFont.width(font, tr(s));
    }

    public static void textBold(GuiGraphicsExtractor g, Font font, String s, int x, int y, int color) {
        ModFont.drawBold(g, font, tr(s), x, y, f(color), false);
    }

    public static void textShadow(GuiGraphicsExtractor g, Font font, String s, int x, int y, int color) {
        ModFont.draw(g, font, tr(s), x, y, f(color), true);
    }

    public static void textCentered(GuiGraphicsExtractor g, Font font, String s, int cx, int y, int color) {
        s = tr(s);
        ModFont.draw(g, font, s, cx - ModFont.width(font, s) / 2, y, f(color), false);
    }

    /** Как textCentered, но без перевода (названия клавиш, ники). */
    public static void textCenteredRaw(GuiGraphicsExtractor g, Font font, String s, int cx, int y, int color) {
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
        text(g, font, fit(font, tr(s), maxW), x, y, color);
    }

    /** Fit stored/player text without looking up either the full string or a clipped fragment. */
    public static String fitLiteral(Font font, String s, int maxW) {
        if (s == null || s.isEmpty() || maxW <= 0) return "";
        if (ModFont.widthLiteral(font, s) <= maxW) return s;
        int ellipsisWidth = ModFont.widthLiteral(font, "…");
        if (ellipsisWidth > maxW) return "";
        return ModFont.headLiteral(font, s, maxW - ellipsisWidth) + "…";
    }

    public static void textFitLiteral(GuiGraphicsExtractor g, Font font, String s, int x, int y, int maxW, int color) {
        textLiteral(g, font, fitLiteral(font, s, maxW), x, y, color);
    }

    /** Wrap literal notes, including pasted line breaks. Split long words on code-point boundaries. */
    public static java.util.List<String> wrapLiteral(Font font, String text, int maxW, int maxLines) {
        java.util.List<String> lines = new java.util.ArrayList<>();
        if (text == null || text.isEmpty() || maxW <= 0 || maxLines <= 0) return lines;
        text = text.replace("\r\n", "\n").replace('\r', '\n');
        int start = 0;
        while (true) {
            int newline = text.indexOf('\n', start);
            String rest = text.substring(start, newline < 0 ? text.length() : newline);
            if (lines.size() == maxLines - 1) {
                lines.add(fitLiteral(font, newline < 0 ? rest : rest + "…", maxW));
                return lines;
            }
            String head = ModFont.headLiteral(font, rest, maxW);
            if (head.length() == rest.length()) {
                lines.add(head);
                if (newline < 0) return lines;
                start = newline + 1;
            } else if (head.isEmpty()) {
                // Even one glyph is wider than the entire column; never split it or spin.
                lines.add(fitLiteral(font, "…", maxW));
                return lines;
            } else {
                int space = rest.lastIndexOf(' ', head.length());
                int cut = space > 0 ? space : head.length();
                lines.add(rest.substring(0, cut));
                start += cut + (space > 0 ? 1 : 0);
            }
        }
    }

    /** Перенос по словам на maxLines строк; последняя строка обрезается с многоточием. */
    public static java.util.List<String> wrap(Font font, String text, int maxW, int maxLines) {
        java.util.List<String> lines = new java.util.ArrayList<>();
        text = tr(text);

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
