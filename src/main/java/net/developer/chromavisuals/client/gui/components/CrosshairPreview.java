package net.developer.chromavisuals.client.gui.components;

import java.util.Locale;
import net.developer.chromavisuals.module.visuals.CustomCrosshairModule;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Живое превью прицела прямо в его настройках. Панель "прилипает" к верху
 * области прокрутки, поэтому видна, пока крутишь ползунки ниже.
 * Слева прицел в реальном размере, справа увеличенный, фон меняется сам
 * (небо, трава, камень, снег), чтобы сразу было видно контраст.
 */
public final class CrosshairPreview extends UiElement {
    public static final int BOX_H = 196;

    private static final int[][] BACKGROUNDS = {
            {0xFF7FB2F0, 0xFFB9D6F7},   // небо
            {0xFF4E8A34, 0xFF3A6B26},   // трава
            {0xFF6E6E6E, 0xFF555555},   // камень
            {0xFFEDF3F7, 0xFFD5DEE6},   // снег
            {0xFF2B0F12, 0xFF5A1A14},   // незер
    };
    private static final String[] BG_NAMES = {"sky", "grass", "stone", "snow", "nether"};

    private final CustomCrosshairModule module;
    private final ScrollView scroll;
    private float time;

    public CrosshairPreview(CustomCrosshairModule module, ScrollView scroll, int width) {
        this.module = module;
        this.scroll = scroll;
        this.size(width, BOX_H);
    }

    /** Высота колонки, в пределах которой панель может прилипать. */
    public void column(int height) {
        this.size(this.w, Math.max(BOX_H, height));
    }

    @Override
    public void render(GuiGraphicsExtractor g, Font font, float dt) {
        this.time += dt;
        int by = Math.max(this.y, Math.min(this.scroll.y + 4, this.y + this.h - BOX_H));
        int bx = this.x;
        int w = this.w;

        UiTheme.rrect(g, bx, by, w, BOX_H, 8, 0xC012141F);
        UiTheme.rrectBorder(g, bx, by, w, BOX_H, 8, UiTheme.BORDER);
        UiTheme.textBold(g, font, "PREVIEW", bx + 12, by + 10, UiTheme.TEXT_DIM);
        UiTheme.fill(g, bx + 12, by + 23, bx + w - 12, by + 24, 0x1AFFFFFF);

        // фон переключается раз в 2.5 секунды
        int bg = (int) (this.time / 2.5f) % BACKGROUNDS.length;
        String hint = net.developer.chromavisuals.Translations.ui("bg") + ": " + net.developer.chromavisuals.Translations.ui(BG_NAMES[bg]);
        UiTheme.text(g, font, hint, bx + w - 12 - font.width(hint), by + 10, UiTheme.TEXT_FAINT);

        // в динамическом режиме изображаем удары: после удара прицел раскрывается и сходится к перезарядке
        float charge = 1f;
        if (this.module.dynamic.get()) {
            charge = Math.min(1f, (this.time % 1.6f) / 0.9f);
        }
        int gp = this.module.gapFor(charge);

        int top = by + 30;
        int areaH = BOX_H - 30 - 22;
        int half = (w - 24 - 6) / 2;

        // реальный размер
        int ax = bx + 12;
        UiTheme.gradientV(g, ax, top, ax + half, top + areaH, BACKGROUNDS[bg][0], BACKGROUNDS[bg][1]);
        g.enableScissor(ax, top, ax + half, top + areaH);
        this.module.draw(g, ax + half / 2, top + areaH / 2, gp, charge);
        g.disableScissor();

        // увеличенный: масштаб подбирается, чтобы прицел целиком влез (до x4)
        int reach = this.module.gapFor(0f) + 2 + Math.max(Math.max(Math.round(this.module.lenLeft.get()), Math.round(this.module.lenRight.get())),
                Math.max(Math.round(this.module.lenUp.get()), Math.round(this.module.lenDown.get())));
        float zoom = Math.max(1f, Math.min(4f, (Math.min(half, areaH) / 2f - 6f) / Math.max(1, reach)));
        zoom = Math.max(1f, (float) Math.floor(zoom * 2f) / 2f);
        int zx = ax + half + 6;
        UiTheme.gradientV(g, zx, top, zx + half, top + areaH, BACKGROUNDS[bg][0], BACKGROUNDS[bg][1]);
        g.enableScissor(zx, top, zx + half, top + areaH);
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate(zx + half / 2f, top + areaH / 2f);
        pose.scale(zoom, zoom);
        this.module.draw(g, 0, 0, gp, charge);
        pose.popMatrix();
        g.disableScissor();

        int ly = top + areaH + 6;
        UiTheme.text(g, font, "1:1", ax, ly, UiTheme.TEXT_FAINT);
        UiTheme.text(g, font, "x" + (zoom == Math.round(zoom) ? String.valueOf(Math.round(zoom)) : String.valueOf(zoom)), zx, ly, UiTheme.TEXT_FAINT);
        String info = String.format(Locale.ROOT, "%s %d  ·  %s", net.developer.chromavisuals.Translations.ui("gap"), gp,
                net.developer.chromavisuals.Translations.ui(this.module.dynamic.get() ? (charge >= 1f ? "ready" : "charging") : "static"));
        UiTheme.text(g, font, info, bx + w - 12 - font.width(info), ly, UiTheme.TEXT_FAINT);
    }
}
