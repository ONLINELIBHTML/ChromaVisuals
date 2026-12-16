package net.developer.chromavisuals.client;

import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/** Ряд сердец как в обычном HUD игры: целые, половинки, пустые и золотые (поглощение). */
public final class HeartRow {

    private static final Identifier CONTAINER = Identifier.withDefaultNamespace("hud/heart/container");
    private static final Identifier FULL = Identifier.withDefaultNamespace("hud/heart/full");
    private static final Identifier HALF = Identifier.withDefaultNamespace("hud/heart/half");
    private static final Identifier GOLD_FULL = Identifier.withDefaultNamespace("hud/heart/absorbing_full");
    private static final Identifier GOLD_HALF = Identifier.withDefaultNamespace("hud/heart/absorbing_half");

    /** Больше 10 сердец в ряд не рисуем: у мобов с большим здоровьем одно сердце = max/10. */
    public static final int MAX_HEARTS = 10;

    private HeartRow() {
    }

    /** Сколько сердец будет в ряду. */
    public static int count(float max, float absorption) {
        int hearts = (int) Math.ceil(max / 2f);
        int gold = (int) Math.ceil(absorption / 2f);
        if (hearts > MAX_HEARTS) {
            return MAX_HEARTS + Math.min(gold > 0 ? 2 : 0, gold);
        }
        return Math.min(MAX_HEARTS + 4, hearts + Math.min(4, gold));
    }

    /** Ширина ряда в пикселях при масштабе 1. */
    public static int width(float max, float absorption) {
        return count(max, absorption) * 8 + 1;
    }

    public static void draw(GuiGraphicsExtractor g, int x, int y, float health, float max, float absorption, float scale, float alpha) {
        int color = UiTheme.withAlpha(0xFFFFFFFF, alpha);
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(scale, scale);
        int hearts = (int) Math.ceil(max / 2f);
        float perHeart = 2f;
        if (hearts > MAX_HEARTS) {
            // много здоровья: 10 сердец, каждое - десятая часть
            perHeart = max / MAX_HEARTS;
            hearts = MAX_HEARTS;
        }
        for (int i = 0; i < hearts; i++) {
            int hx = i * 8;
            g.blitSprite(RenderPipelines.GUI_TEXTURED, CONTAINER, hx, 0, 9, 9, color);
            float left = health - i * perHeart;
            if (left >= perHeart * 0.75f) {
                g.blitSprite(RenderPipelines.GUI_TEXTURED, FULL, hx, 0, 9, 9, color);
            } else if (left > perHeart * 0.2f) {
                g.blitSprite(RenderPipelines.GUI_TEXTURED, HALF, hx, 0, 9, 9, color);
            }
        }
        int extra = count(max, absorption) - hearts;
        float goldLeft = absorption;
        for (int i = 0; i < extra; i++) {
            int hx = (hearts + i) * 8;
            g.blitSprite(RenderPipelines.GUI_TEXTURED, CONTAINER, hx, 0, 9, 9, color);
            float per = hearts >= MAX_HEARTS ? Math.max(2f, absorption / extra) : 2f;
            g.blitSprite(RenderPipelines.GUI_TEXTURED, goldLeft >= per * 0.75f ? GOLD_FULL : GOLD_HALF, hx, 0, 9, 9, color);
            goldLeft -= per;
        }
        g.pose().popMatrix();
    }
}
