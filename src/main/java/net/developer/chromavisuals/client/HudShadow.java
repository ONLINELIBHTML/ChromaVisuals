package net.developer.chromavisuals.client;

import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/** Exterior-only, eight-slice ambient/contact shadow. The mask is baked once,
 * not allocated, blurred, or uploaded per panel. Centre/body is never drawn. */
final class HudShadow {
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(
            "chromavisuals", "textures/hud/soft_shadow.png");
    // Matches tools/gen_hud_shadow.py: 11 radius tiles per row, at 3x resolution.
    private static final int MAX_RADIUS = 10, SCALE = 3;
    private static final int PANEL_PAD = 12, ISLAND_PAD = 8;
    private static final int PANEL_ROW = 2 * (PANEL_PAD + MAX_RADIUS) + 1;
    private static final int ATLAS_W = (MAX_RADIUS + 1) * (2 * PANEL_PAD + MAX_RADIUS + 1) * SCALE;
    private static final int ATLAS_H = (PANEL_ROW + 2 * (ISLAND_PAD + MAX_RADIUS) + 1) * SCALE;

    private HudShadow() {}

    static void draw(GuiGraphicsExtractor g, int x, int y, int w, int h, int radius, boolean island) {
        if (w <= 0 || h <= 0) return;
        float opacity = UiTheme.clamp01(UiTheme.fade) * UiTheme.clamp01(ModConfig.hudOpacity);
        if (!(opacity > 0f)) return;

        int r = Math.min(Math.max(0, Math.min(MAX_RADIUS, radius)), Math.min(w, h) / 2);
        int pad = island ? ISLAND_PAD : PANEL_PAD;
        int cap = pad + r, midW = w - 2 * r, midH = h - 2 * r;
        int u = r * (2 * pad + r), v = island ? PANEL_ROW : 0;
        // Ink remains low-luminance even with a very bright accent. A single
        // vertex tint is shared by all eight pieces, including rainbow themes.
        int ink = UiTheme.withAlpha(UiTheme.lerpColor(0xff0b101c, UiTheme.hudAccent(), 0.085f), opacity);
        if ((ink >>> 24) == 0) return;

        int left = x - pad, right = x + w - r, top = y - pad, bottom = y + h - r;
        int uc = u + cap, vc = v + cap;
        piece(g, left, top, cap, cap, u, v, cap, cap, ink);
        piece(g, right, top, cap, cap, uc + 1, v, cap, cap, ink);
        piece(g, left, bottom, cap, cap, u, vc + 1, cap, cap, ink);
        piece(g, right, bottom, cap, cap, uc + 1, vc + 1, cap, cap, ink);
        if (midW > 0) {
            piece(g, x + r, top, midW, cap, uc, v, 1, cap, ink);
            piece(g, x + r, bottom, midW, cap, uc, vc + 1, 1, cap, ink);
        }
        if (midH > 0) {
            piece(g, left, y + r, cap, midH, u, vc, cap, 1, ink);
            piece(g, right, y + r, cap, midH, uc + 1, vc, cap, 1, ink);
        }
    }

    private static void piece(GuiGraphicsExtractor g, int x, int y, int w, int h,
                              int u, int v, int sw, int sh, int argb) {
        g.blit(RenderPipelines.GUI_TEXTURED, TEXTURE, x, y,
                (float) (u * SCALE), (float) (v * SCALE), w, h, sw * SCALE, sh * SCALE,
                ATLAS_W, ATLAS_H, argb);
    }
}
