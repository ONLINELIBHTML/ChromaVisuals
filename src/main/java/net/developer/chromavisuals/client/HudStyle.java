package net.developer.chromavisuals.client;

import net.developer.chromavisuals.module.visuals.NeonStudioModule;
import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.HashMap;
import java.util.Map;

/**
 * Единый внешний вид HUD-элементов мода. Стиль выбирается в меню (Settings → HUD style):
 * - Glass - скруглённые полупрозрачные панели с мягкой тенью, тонкой светлой рамкой
 *   и коротким акцентным "пилюлей"-маркером со стороны ближайшего края экрана (как в современных PvP-клиентах);
 * - Minimal - без фона, только текст с лёгкой тенью;
 * - Classic - прежние плоские панели с полоской.
 *
 * Строки вида "Метка: значение" рисуются в два цвета: метка приглушённая, значение яркое.
 * Элементы плавно появляются и исчезают ({@link #appear}).
 */
public final class HudStyle {

    public static final int GLASS = 0;
    public static final int MINIMAL = 1;
    public static final int CLASSIC = 2;

    public static final int RADIUS = 5;
    public static final int LABEL = 0xFFAEB3C7;

    private static final Map<String, float[]> APPEAR = new HashMap<>();
    private static long lastNanos;
    private static float frameDt = 0.016f;

    private HudStyle() {
    }

    public static int style() {
        return ModConfig.hudStyle;
    }

    /** Вызывается один раз за кадр HUD: обновляет время кадра и масштаб для сглаженных форм. */
    public static void beginFrame(Minecraft mc) {
        long now = System.nanoTime();
        frameDt = lastNanos == 0 ? 0.016f : Math.min(0.1f, (now - lastNanos) / 1e9f);
        lastNanos = now;
        UiTheme.deviceScale = mc.getWindow().getGuiScale();
        UiTheme.fade = 1f;
    }

    /**
     * Плавность появления элемента [0..1]: растёт, пока visible, и падает после. Возвращает текущее
     * значение - его можно использовать как прозрачность. Ключ - любой уникальный id элемента.
     */
    public static float appear(String key, boolean visible) {
        float[] v = APPEAR.computeIfAbsent(key, k -> new float[]{0f});
        v[0] = UiTheme.approach(v[0], visible ? 1f : 0f, frameDt, visible ? 10f : 14f);
        if (Math.abs(v[0] - (visible ? 1f : 0f)) < 0.01f) {
            v[0] = visible ? 1f : 0f;
        }
        return v[0];
    }

    private static int opacityAlpha(float base) {
        return Math.round(255 * base * Math.max(0.1f, Math.min(1f, ModConfig.hudOpacity)));
    }

    /** Фон панели в текущем стиле. alpha - дополнительная прозрачность (анимация появления). */
    public static void panel(GuiGraphicsExtractor g, int x, int y, int w, int h, float alpha) {
        float old = UiTheme.fade;
        UiTheme.fade = old * alpha;

        try {
            switch (style()) {
                case MINIMAL -> {
                    // без фона
                }
                case CLASSIC -> {
                    g.fill(x, y, x + w, y + h, UiTheme.withAlpha(UiTheme.hudPanel(opacityAlpha(0.69f)), alpha));
                    if (ModConfig.hudAccentStrip) {
                        UiTheme.hudAccentBar(g, x, y, w, h, UiTheme.withAlpha(UiTheme.hudAccent(), alpha));
                    }
                }
                default -> {
                    int fillA = opacityAlpha(0.62f);
                    int tint = tint();
                    int r = radius();

                    boolean neon = NeonStudioModule.themed() && ModConfig.hudSyncAccent && !ModConfig.hudRainbow;
                    if (ModConfig.hudShadow) {
                        UiTheme.shadow(g, x, y, w, h, r, 6, Math.round(60 * ModConfig.hudOpacity));
                    }
                    UiTheme.rrect(g, x, y, w, h, r, (fillA << 24) | (tint & 0xFFFFFF));
                    if (ModConfig.hudBorder) {
                        UiTheme.rrectBorder(g, x, y, w, h, r, neon ? UiTheme.withAlpha(UiTheme.hudAccent(), 0.38f * ModConfig.hudOpacity) : 0x1CFFFFFF);
                    }
                    // лёгкий блик сверху - эффект стекла
                    if (ModConfig.hudShine && neon) {
                        NeonStudioModule.shine(g, x + r, y + 1, w - r * 2, 0.68f * ModConfig.hudOpacity);
                    } else if (ModConfig.hudShine) {
                        UiTheme.fill(g, x + r, y + 1, x + w - r, y + 2, 0x10FFFFFF);
                    }
                    if (ModConfig.hudAccentStrip) {
                        accentPill(g, x, y, w, h);
                    }
                }
            }
        } finally {
            UiTheme.fade = old;
        }
    }

    /**
     * Тёмный "островок" под короткое значение (20/20, CPS и т.п.): как панель, но без акцентной метки.
     * Показывается во всех стилях (в Classic - плоский).
     */
    public static void island(GuiGraphicsExtractor g, int x, int y, int w, int h, float alpha) {
        float old = UiTheme.fade;
        UiTheme.fade = old * alpha;

        try {
            if (style() == CLASSIC) {
                g.fill(x, y, x + w, y + h, UiTheme.withAlpha(UiTheme.hudPanel(opacityAlpha(0.69f)), alpha));
                return;
            }

            int tint = tint();
            int r = radius();
            if (style() == GLASS && ModConfig.hudShadow) {
                UiTheme.shadow(g, x, y, w, h, r, 4, Math.round(50 * ModConfig.hudOpacity));
            }
            UiTheme.rrect(g, x, y, w, h, r, (opacityAlpha(0.62f) << 24) | (tint & 0xFFFFFF));
            if (ModConfig.hudBorder) {
                UiTheme.rrectBorder(g, x, y, w, h, r, 0x1CFFFFFF);
            }
        } finally {
            UiTheme.fade = old;
        }
    }

    /** Скругление углов панелей из настроек. */
    public static int radius() {
        return Math.max(0, Math.min(10, ModConfig.hudRadius));
    }

    /** Цвет фона панелей: свой из настроек, с лёгким оттенком цвета меню. */
    private static int tint() {
        int base = 0xFF000000 | (ModConfig.hudPanelR & 0xFF) << 16 | (ModConfig.hudPanelG & 0xFF) << 8 | (ModConfig.hudPanelB & 0xFF);
        return ModConfig.hudSyncAccent ? UiTheme.lerpColor(base, UiTheme.hudAccent(), 0.08f) : base;
    }

    private static void accentPill(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        int screenW = Minecraft.getInstance().getWindow().getGuiScaledWidth();
        boolean right = x + w / 2 > screenW / 2;
        int ph = Math.max(4, Math.min(h - 8, 14));
        int py = y + (h - ph) / 2;
        int px = right ? x + w - 3 : x + 1;
        UiTheme.rrect(g, px, py, 2, ph, 1, UiTheme.hudAccent());
    }

    /** Внутренний отступ текста от края панели в текущем стиле. */
    public static int padX() {
        return style() == MINIMAL ? 2 : 7;
    }

    public static int padY() {
        return style() == MINIMAL ? 1 : 4;
    }

    private static int withA(int color, float alpha) {
        return UiTheme.withAlpha(color, alpha);
    }

    /** Рисует текст: в Minimal - с тенью, в остальных стилях - без (на панели тень не нужна). */
    public static void text(GuiGraphicsExtractor g, Font font, String text, int x, int y, int color, float alpha) {
        ModFont.draw(g, font, text, x, y, withA(color, alpha), style() != GLASS);
    }

    /** Ширина строки с учётом разделения "метка: значение". */
    public static int lineWidth(Font font, String line) {
        return ModFont.width(font, line);
    }

    /**
     * Строка "Метка: значение" - метка приглушённым цветом, значение цветом функции.
     * Строки без двоеточия рисуются целиком цветом значения.
     */
    public static void labeledLine(GuiGraphicsExtractor g, Font font, String line, int x, int y, int valueColor, float alpha) {
        int split = line.indexOf(": ");

        if (split <= 0 || split > 24 || style() == CLASSIC) {
            text(g, font, line, x, y, valueColor, alpha);
            return;
        }

        String label = line.substring(0, split + 1);
        String value = line.substring(split + 1);
        text(g, font, label, x, y, LABEL, alpha);
        text(g, font, value, x + ModFont.width(font, label), y, valueColor, alpha);
    }

    /** Полоска-"пилюля" с треком и заливкой (для здоровья, голода, опыта и т.п.). */
    public static void bar(GuiGraphicsExtractor g, int x, int y, int w, int h, float fraction, int color, float alpha) {
        float old = UiTheme.fade;
        UiTheme.fade = old * alpha;

        try {
            int r = style() == CLASSIC ? 0 : h / 2;
            if (style() == CLASSIC) {
                g.fill(x - 1, y - 1, x + w + 1, y + h + 1, withA(0x90000000, alpha));
            } else {
                UiTheme.rrect(g, x - 1, y - 1, w + 2, h + 2, r + 1, opacityAlpha(0.55f) << 24);
                UiTheme.rrect(g, x, y, w, h, r, 0x22FFFFFF);
            }

            int fw = Math.round(w * Math.max(0f, Math.min(1f, fraction)));
            if (fw > 0) {
                UiTheme.rrect(g, x, y, Math.max(fw, Math.min(w, h)), h, r, color);
                if (style() != CLASSIC && h >= 4) {
                    // светлая полоска сверху - объём
                    UiTheme.rrect(g, x + 1, y, Math.max(1, Math.max(fw, h) - 2), Math.max(1, h / 3), r, 0x30FFFFFF);
                }
            }
        } finally {
            UiTheme.fade = old;
        }
    }
}
