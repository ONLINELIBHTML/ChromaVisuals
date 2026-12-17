package net.developer.chromavisuals.client.gui;

import com.mojang.blaze3d.platform.NativeImage;
import net.developer.chromavisuals.api.module.ModeSetting;
import net.developer.chromavisuals.client.gui.components.UiElement;
import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.developer.chromavisuals.client.gui.components.Widgets;
import net.developer.chromavisuals.module.visuals.CustomSwordsModule;
import net.developer.chromavisuals.module.visuals.SwordArt;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

/**
 * Выбор меча картинками: слева для каких мечей (все, алмазный, незеритовый)
 * и крупное превью, справа формы и цвета. Открывается со страницы Custom Swords.
 */
public class SwordPickerScreen extends MenuScreenBase {

    private static final int SIDE_W = 150;
    private static final String[] TARGETS = {"All swords", "Diamond sword", "Netherite sword"};
    private static final int[] TARGET_MAT = {2, 4, 5};

    private static final Identifier ATLAS_ID = Identifier.fromNamespaceAndPath("chromavisuals", "dynamic/sword_picker");
    private static final int SP = 32;
    private static final int ATLAS_COLS = 8;
    private static final int ATLAS_W = SP * ATLAS_COLS;
    private static final int ATLAS_H = SP * 4;
    // ячейки атласа: 0..8 формы (0 = Same), 9..21 палитры (9 = Same), 22 крупное превью
    private static final int SHAPE0 = 0;
    private static final int PAL0 = 9;
    private static final int BIG = 22;

    private static DynamicTexture atlas;
    private static int target;

    private final Screen parent;
    private final CustomSwordsModule module;
    private String atlasKey = "";

    public SwordPickerScreen(Screen parent, CustomSwordsModule module) {
        super("Sword Picker");
        this.parent = parent;
        this.module = module;
    }

    @Override
    protected int preferredWidth() {
        return 640;
    }

    @Override
    protected int preferredHeight() {
        return 380;
    }

    @Override
    protected void build() {
        if (this.parent != null) {
            this.addFixed(new Widgets.IconButton(Widgets.Icon.BACK, false, () -> Minecraft.getInstance().setScreen(this.parent)),
                    this.winX + 8, this.winY + 6, 20, 20);
        }
        this.addFixed(new Widgets.IconButton(Widgets.Icon.CLOSE, true, this::onClose), this.winX + this.winW - 30, this.winY + 6, 20, 20);

        int top = this.winY + HEADER_H + 8;
        for (int i = 0; i < TARGETS.length; i++) {
            this.addFixed(new TargetItem(i), this.winX + 8, top + i * 24, SIDE_W - 16, 22);
        }
        int bigTop = top + TARGETS.length * 24 + 8;
        int bigH = this.winY + this.winH - 44 - bigTop;
        this.addFixed(new BigPreview(), this.winX + 8, bigTop, SIDE_W - 16, bigH);
        Widgets.Button toggle = new Widgets.Button(this.module.isEnabled() ? "Turn off" : "Turn on Custom Swords",
                this.module.isEnabled() ? Widgets.Button.NEUTRAL : Widgets.Button.PRIMARY, () -> {
                    this.module.toggle();
                    this.rebuildWidgets();
                });
        this.addFixed(toggle, this.winX + 8, this.winY + this.winH - 32, SIDE_W - 16, 22)
                .tooltip("Swords change right after you close this screen (in a world)");

        int cx = this.winX + SIDE_W + 4;
        int cw = this.winW - SIDE_W - 16;
        boolean same = target != 0;
        int shapes = SwordArt.STYLES.length + (same ? 1 : 0);
        int gap = 6;
        int shapeW = Math.min(64, (cw - gap * (shapes - 1)) / shapes);
        int shapeH = shapeW + 14;
        int y = top + 14;
        for (int i = 0; i < shapes; i++) {
            int value = same ? i - 1 : i;
            this.addFixed(new Card(true, value), cx + i * (shapeW + gap), y, shapeW, shapeH);
        }
        y += shapeH + 24;
        int pals = SwordArt.PALETTES.length + (same ? 1 : 0);
        int palW = 54;
        int cols = Math.max(1, (cw + gap) / (palW + gap));
        palW = (cw - gap * (cols - 1)) / cols;
        int rows = (pals + cols - 1) / cols;
        int avail = this.winY + this.winH - 10 - y;
        int palH = Math.min(Math.min(palW, 52) + 14, (avail - gap * (rows - 1)) / rows);
        for (int i = 0; i < pals; i++) {
            int value = same ? i - 1 : i;
            int col = i % cols;
            int row = i / cols;
            this.addFixed(new Card(false, value), cx + col * (palW + gap), y + row * (palH + gap), palW, palH);
        }
        this.shapeLabelY = top;
        this.paletteLabelY = top + 14 + shapeH + 10;
        this.contentX = cx;
        this.scroll.setBounds(cx, this.winY + this.winH - 2, 1, 1);
    }

    private int shapeLabelY;
    private int paletteLabelY;
    private int contentX;

    @Override
    protected void drawChrome(GuiGraphicsExtractor g, int mouseX, int mouseY, float dt) {
        Font font = this.font;
        UiTheme.text(g, font, "Shape", this.contentX, this.shapeLabelY, UiTheme.TEXT_DIM);
        UiTheme.text(g, font, "Colors", this.contentX, this.paletteLabelY, UiTheme.TEXT_DIM);
    }

    private int selected(boolean shape) {
        ModeSetting s = shape ? this.module.styleSetting(target) : this.module.paletteSetting(target);
        return target == 0 ? s.index() : s.index() - 1;
    }

    private int effective(boolean shape) {
        int sel = this.selected(shape);
        if (sel >= 0) {
            return sel;
        }
        return shape ? this.module.styleSetting(0).index() : this.module.paletteSetting(0).index();
    }

    private void choose(boolean shape, int value) {
        ModeSetting s = shape ? this.module.styleSetting(target) : this.module.paletteSetting(target);
        s.setIndex(target == 0 ? value : value + 1);
        if (!this.module.isEnabled()) {
            this.module.setEnabled(true);
            this.rebuildWidgets();
        }
    }

    /** Перерисовать картинки, если поменялся выбор. */
    private void refreshAtlas() {
        int st = this.effective(true);
        int pal = this.effective(false);
        int baseSt = this.module.styleSetting(0).index();
        int basePal = this.module.paletteSetting(0).index();
        String key = target + ":" + st + ":" + pal + ":" + baseSt + ":" + basePal + ":" + this.module.tierColorPommel()
                + ":" + this.module.outlineOn() + ":" + this.module.ribbonOn();
        if (key.equals(this.atlasKey) && atlas != null) {
            return;
        }
        this.atlasKey = key;
        if (atlas == null) {
            atlas = new DynamicTexture(() -> "chromavisuals sword picker", ATLAS_W, ATLAS_H, true);
            Minecraft.getInstance().getTextureManager().register(ATLAS_ID, atlas);
        }
        NativeImage img = atlas.getPixels();
        if (img == null) {
            return;
        }
        img.fillRect(0, 0, ATLAS_W, ATLAS_H, 0);
        int mat = TARGET_MAT[target];
        put(img, SHAPE0, baseSt, pal, mat);
        for (int i = 0; i < SwordArt.STYLES.length; i++) {
            put(img, SHAPE0 + 1 + i, i, pal, mat);
        }
        put(img, PAL0, st, basePal, mat);
        for (int i = 0; i < SwordArt.PALETTES.length; i++) {
            put(img, PAL0 + 1 + i, st, i, mat);
        }
        put(img, BIG, st, pal, mat);
        atlas.upload();
    }

    private void put(NativeImage img, int cell, int styleIdx, int pal, int mat) {
        int[] px = SwordArt.render(SwordArt.styleId(styleIdx), pal, mat, this.module.tierColorPommel(),
                this.module.outlineOn(), this.module.ribbonOn(), SP);
        int ox = (cell % ATLAS_COLS) * SP;
        int oy = (cell / ATLAS_COLS) * SP;
        for (int y = 0; y < SP; y++) {
            for (int x = 0; x < SP; x++) {
                img.setPixel(ox + x, oy + y, px[y * SP + x]);
            }
        }
    }

    private static void sprite(GuiGraphicsExtractor g, int cell, int x, int y, int size) {
        int u = (cell % ATLAS_COLS) * SP;
        int v = (cell / ATLAS_COLS) * SP;
        g.blit(RenderPipelines.GUI_TEXTURED, ATLAS_ID, x, y, (float) u, (float) v, size, size, SP, SP, ATLAS_W, ATLAS_H,
                UiTheme.withAlpha(0xFFFFFFFF, UiTheme.fade));
    }

    @Override
    protected void frameUpdate() {
        this.refreshAtlas();
    }

    private final class TargetItem extends UiElement {
        private final int index;

        TargetItem(int index) {
            this.index = index;
            this.tooltip(index == 0 ? "Shape and colors for every sword"
                    : "Own look for this sword. \"Same\" keeps the look of the other swords");
        }

        @Override
        public void render(GuiGraphicsExtractor g, Font font, float dt) {
            boolean sel = target == this.index;
            if (sel) {
                UiTheme.rrect(g, this.x, this.y, this.w, this.h, 6, 0xFF1D1F30);
                UiTheme.rrectBorder(g, this.x, this.y, this.w, this.h, 6, UiTheme.BORDER);
                UiTheme.rrect(g, this.x, this.y + 3, 3, this.h - 6, 1, UiTheme.accent());
            } else if (this.hoverAnim > 0.01f) {
                UiTheme.rrect(g, this.x, this.y, this.w, this.h, 6, UiTheme.withAlpha(0xFFFFFFFF, 0.05f * this.hoverAnim));
            }
            int color = sel ? UiTheme.TEXT : UiTheme.lerpColor(UiTheme.TEXT_DIM, UiTheme.TEXT, this.hoverAnim);
            UiTheme.text(g, font, TARGETS[this.index], this.x + 12, this.y + (this.h - font.lineHeight) / 2 + 1, color);
        }

        @Override
        public boolean mouseClicked(double mx, double my, int button) {
            if (button != 0) {
                return false;
            }
            playClick();
            target = this.index;
            SwordPickerScreen.this.rebuildWidgets();
            return true;
        }
    }

    private final class BigPreview extends UiElement {
        @Override
        public void render(GuiGraphicsExtractor g, Font font, float dt) {
            UiTheme.rrect(g, this.x, this.y, this.w, this.h, 8, 0xC012141F);
            UiTheme.rrectBorder(g, this.x, this.y, this.w, this.h, 8, UiTheme.BORDER);
            int size = Math.min(this.w - 16, this.h - 40);
            size = Math.max(SP, size / SP * SP);
            sprite(g, BIG, this.x + (this.w - size) / 2, this.y + 8, size);
            int ty = this.y + 8 + size + 6;
            UiTheme.textCentered(g, font, SwordArt.STYLES[SwordPickerScreen.this.effective(true)], this.x + this.w / 2, ty, UiTheme.TEXT);
            UiTheme.textCentered(g, font, SwordArt.PALETTES[SwordPickerScreen.this.effective(false)], this.x + this.w / 2,
                    ty + font.lineHeight + 2, UiTheme.TEXT_DIM);
        }
    }

    private final class Card extends UiElement {
        private final boolean shape;
        private final int value;

        Card(boolean shape, int value) {
            this.shape = shape;
            this.value = value;
            if (value < 0) {
                this.tooltip("Same as for all swords");
            }
        }

        @Override
        public void render(GuiGraphicsExtractor g, Font font, float dt) {
            boolean sel = SwordPickerScreen.this.selected(this.shape) == this.value;
            int bg = sel ? UiTheme.withAlpha(UiTheme.accent(), 0.22f) : UiTheme.withAlpha(0xFFFFFFFF, 0.03f + 0.05f * this.hoverAnim);
            UiTheme.rrect(g, this.x, this.y, this.w, this.h, 6, bg);
            UiTheme.rrectBorder(g, this.x, this.y, this.w, this.h, 6, sel ? UiTheme.accent() : UiTheme.BORDER);
            int size = Math.max(16, Math.min(this.w - 8, this.h - 18));
            int cell = this.shape ? SHAPE0 + 1 + this.value : PAL0 + 1 + this.value;
            sprite(g, cell, this.x + (this.w - size) / 2, this.y + 3, size);
            String name = this.value < 0 ? "Same" : this.shape ? SwordArt.STYLES[this.value] : SwordArt.PALETTES[this.value];
            int color = sel ? UiTheme.TEXT : UiTheme.lerpColor(UiTheme.TEXT_DIM, UiTheme.TEXT, this.hoverAnim);
            String shown = font.plainSubstrByWidth(name, this.w - 4);
            UiTheme.textCentered(g, font, shown, this.x + this.w / 2, this.y + this.h - 12, color);
        }

        @Override
        public boolean mouseClicked(double mx, double my, int button) {
            if (button != 0) {
                return false;
            }
            playClick();
            SwordPickerScreen.this.choose(this.shape, this.value);
            return true;
        }
    }
}
