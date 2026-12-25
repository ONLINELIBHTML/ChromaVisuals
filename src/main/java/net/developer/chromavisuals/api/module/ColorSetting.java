package net.developer.chromavisuals.api.module;

import net.developer.chromavisuals.ModConfig;

import java.util.function.Consumer;

/**
 * Цвет в формате RGBA (0..255 на канал). ARGB-int для отрисовки собирается
 * через {@link #argb()}. Используется во всех визуальных модулях, чтобы
 * не плодить свои цветовые представления в каждом из них.
 */
public class ColorSetting extends Setting {

    private int r, g, b, a;
    private final Consumer<ColorSetting> listener;
    private boolean hud;
    /** Пользователь сам выбрал цвет - акцент меню его больше не подменяет. */
    private boolean custom;

    public ColorSetting(String name, String description, int r, int g, int b, int a) {
        this(name, description, r, g, b, a, null);
    }

    public ColorSetting(String name, String description, int r, int g, int b, int a, Consumer<ColorSetting> listener) {
        super(name, description);
        this.r = clamp(r);
        this.g = clamp(g);
        this.b = clamp(b);
        this.a = clamp(a);
        this.listener = listener;
    }

    private static int clamp(int v) {
        return Math.max(0, Math.min(255, v));
    }

    /**
     * Помечает цвет как цвет HUD: пока включена синхронизация с палитрой меню,
     * его оттенок берётся из акцентного цвета (яркость и прозрачность остаются своими;
     * нейтральные белые и серые не меняются).
     */
    public ColorSetting hud() {
        this.hud = true;
        return this;
    }

    /** true, если сейчас цвет подменяется акцентом меню (редактировать его нет смысла). */
    public boolean isThemed() {
        return this.hud && !this.custom && (ModConfig.hudSyncAccent || ModConfig.hudRainbow) && !this.neutral();
    }

    private boolean neutral() {
        return hsl(this.r, this.g, this.b)[1] < 0.15f;
    }

    private int[] effective() {
        if (!this.isThemed()) {
            return new int[]{this.r, this.g, this.b};
        }

        float[] own = hsl(this.r, this.g, this.b);
        int ac = ModConfig.hudRainbow ? net.developer.chromavisuals.client.gui.components.UiTheme.hudAccent()
                : net.developer.chromavisuals.client.gui.components.UiTheme.argb(ModConfig.menuAccentR, ModConfig.menuAccentG, ModConfig.menuAccentB);
        float[] accent = hsl((ac >> 16) & 0xFF, (ac >> 8) & 0xFF, ac & 0xFF);
        return fromHsl(accent[0], accent[1], own[2]);
    }

    public int r() {
        return this.effective()[0];
    }

    public int g() {
        return this.effective()[1];
    }

    public int b() {
        return this.effective()[2];
    }

    /** Собственные (настроенные пользователем) значения, без подстановки акцента. */
    public int rawR() {
        return this.r;
    }

    public int rawG() {
        return this.g;
    }

    public int rawB() {
        return this.b;
    }

    private static float[] hsl(int r, int g, int b) {
        float rf = r / 255f;
        float gf = g / 255f;
        float bf = b / 255f;
        float max = Math.max(rf, Math.max(gf, bf));
        float min = Math.min(rf, Math.min(gf, bf));
        float l = (max + min) / 2f;
        float d = max - min;
        float h = 0f;
        float sat = 0f;

        if (d > 1.0E-6f) {
            sat = l > 0.5f ? d / (2f - max - min) : d / (max + min);

            if (max == rf) {
                h = ((gf - bf) / d + (gf < bf ? 6f : 0f)) / 6f;
            } else if (max == gf) {
                h = ((bf - rf) / d + 2f) / 6f;
            } else {
                h = ((rf - gf) / d + 4f) / 6f;
            }
        }

        return new float[]{h, sat, l};
    }

    private static float channel(float p, float q, float t) {
        if (t < 0f) {
            t += 1f;
        }
        if (t > 1f) {
            t -= 1f;
        }
        if (t < 1f / 6f) {
            return p + (q - p) * 6f * t;
        }
        if (t < 0.5f) {
            return q;
        }
        if (t < 2f / 3f) {
            return p + (q - p) * (2f / 3f - t) * 6f;
        }
        return p;
    }

    private static int[] fromHsl(float h, float sat, float l) {
        if (sat < 1.0E-6f) {
            int v = Math.round(l * 255f);
            return new int[]{v, v, v};
        }

        float q = l < 0.5f ? l * (1f + sat) : l + sat - l * sat;
        float p = 2f * l - q;
        return new int[]{
                clamp(Math.round(channel(p, q, h + 1f / 3f) * 255f)),
                clamp(Math.round(channel(p, q, h) * 255f)),
                clamp(Math.round(channel(p, q, h - 1f / 3f) * 255f))
        };
    }

    public int a() {
        return this.a;
    }

    public void setR(int r) {
        this.r = clamp(r);
        fire();
    }

    public void setG(int g) {
        this.g = clamp(g);
        fire();
    }

    public void setB(int b) {
        this.b = clamp(b);
        fire();
    }

    public void setA(int a) {
        this.a = clamp(a);
        fire();
    }

    public void setRgb(int rgbHex) {
        this.r = (rgbHex >> 16) & 0xFF;
        this.g = (rgbHex >> 8) & 0xFF;
        this.b = rgbHex & 0xFF;
        fire();
    }

    /** Цвет выбран вручную: больше не следует за акцентом меню. Текущий оттенок сохраняется. */
    public void makeCustom() {
        if (!this.custom) {
            int[] c = this.effective();
            this.r = c[0];
            this.g = c[1];
            this.b = c[2];
            this.custom = true;
        }
    }

    /** Вернуть цвет под управление акцента меню. */
    public void resetCustom() {
        this.custom = false;
    }

    public boolean isCustom() {
        return this.custom;
    }

    private void fire() {
        this.custom = true;
        if (this.listener != null) {
            this.listener.accept(this);
        }
    }

    /** Полный ARGB-цвет для GuiGraphicsExtractor.fill(...) и подобных вызовов. */
    public int argb() {
        int[] c = this.effective();
        return (this.a << 24) | (c[0] << 16) | (c[1] << 8) | c[2];
    }

    /** ARGB, но с переопределённой альфой (0..1) поверх собственной - для fade-анимаций виджетов. */
    public int argbWithAlpha01(float alpha01) {
        int newA = Math.round(this.a * Math.max(0f, Math.min(1f, alpha01)));
        int[] c = this.effective();
        return (newA << 24) | (c[0] << 16) | (c[1] << 8) | c[2];
    }

    public int rgbHex() {
        int[] c = this.effective();
        return (c[0] << 16) | (c[1] << 8) | c[2];
    }

    @Override
    public String serialize() {
        return this.r + "," + this.g + "," + this.b + "," + this.a + (this.custom ? ",c" : "");
    }

    @Override
    public void deserialize(String raw) {
        if (raw == null) return;
        String[] parts = raw.split(",", -1);
        if (parts.length != 4 && (parts.length != 5 || !"c".equals(parts[4].trim()))) return;
        try {
            int nr = clamp(Integer.parseInt(parts[0].trim()));
            int ng = clamp(Integer.parseInt(parts[1].trim()));
            int nb = clamp(Integer.parseInt(parts[2].trim()));
            int na = clamp(Integer.parseInt(parts[3].trim()));
            // Commit all channels and the explicit-custom bit together.
            this.r = nr;
            this.g = ng;
            this.b = nb;
            this.a = na;
            this.custom = parts.length == 5;
        } catch (NumberFormatException ignored) {
            // Leave the entire previous color unchanged.
        }
    }
}
