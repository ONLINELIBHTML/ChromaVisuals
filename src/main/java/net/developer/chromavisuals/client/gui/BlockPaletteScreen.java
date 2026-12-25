package net.developer.chromavisuals.client.gui;

import net.developer.chromavisuals.Translations;
import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.developer.chromavisuals.client.gui.components.Widgets;
import net.developer.chromavisuals.module.build.BlockPalette;
import net.developer.chromavisuals.module.build.BlockPalette.Entry;
import net.developer.chromavisuals.module.build.BlockPaletteModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Block Palette: блоки, похожие по цвету на блок в руке, и градиент от одного блока к другому.
 * ЛКМ - взять блок в хотбар (творческий режим), Shift+ЛКМ - сделать основой, ПКМ - конец градиента.
 */
public class BlockPaletteScreen extends MenuScreenBase {

    private static final int CELL = 26;

    private final BlockPaletteModule module;
    private Entry base;
    private Entry target;
    private boolean gradientMode;
    private boolean onlyFull;
    private List<Entry> results = List.of();
    private boolean dirty = true;
    private float scrollY;
    private Entry hovered;
    private String status = "";
    private float statusTime;

    private Widgets.Button similarBtn;
    private Widgets.Button gradientBtn;
    private Widgets.Button fullBtn;

    private boolean compact;
    private int gridX;
    private int gridY;
    private int gridW;
    private int gridH;

    public BlockPaletteScreen(BlockPaletteModule module) {
        super("Block Palette");
        this.module = module;
        this.onlyFull = module.onlyFullDefault();
        BlockPalette.ensureLoaded();
    }

    private static String tr(String s) {
        return Translations.description(s);
    }

    @Override
    protected int preferredWidth() {
        return 470;
    }

    @Override
    protected int preferredHeight() {
        return 360;
    }

    @Override
    protected void build() {
        this.addFixed(new Widgets.IconButton(Widgets.Icon.CLOSE, true, this::onClose),
                this.winX + this.winW - 34, this.winY + 8, 24, 24);

        int x = this.winX + 16;
        int y = this.winY + HEADER_H + 8;
        int inner = this.winW - 32;
        this.compact = this.winW < 370 || this.winH < 250;
        int buttonW = (inner - 8) / 3;
        this.similarBtn = this.addFixed(new Widgets.Button(tr("Similar"), Widgets.Button.PRIMARY, () -> {
            this.gradientMode = false;
            this.gradientPick = false;
            this.dirty = true;
        }), x, y, buttonW, 22);
        this.gradientBtn = this.addFixed(new Widgets.Button(tr("Gradient"), Widgets.Button.NEUTRAL, () -> {
            this.gradientMode = true;
            this.gradientPick = false;
            this.dirty = true;
        }), x + buttonW + 4, y, buttonW, 22);
        this.fullBtn = this.addFixed(new Widgets.Button("", Widgets.Button.NEUTRAL, () -> {
            this.onlyFull = !this.onlyFull;
            this.dirty = true;
        }), x + (buttonW + 4) * 2, y, buttonW, 22);
        this.fullBtn.tooltip(tr("Hide stairs, slabs, plants, glass and other blocks that are not solid cubes"));

        this.gridX = this.winX + 16 + (this.compact ? 0 : 132);
        this.gridY = y + (this.compact ? 46 : 32);
        this.gridW = this.winX + this.winW - 16 - this.gridX;
        this.gridH = this.winY + this.winH - 30 - this.gridY;
    }

    private void pickBaseFromHands() {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null) {
            return;
        }
        if (this.base == null && p.getMainHandItem().getItem() instanceof BlockItem bi) {
            this.base = BlockPalette.find(bi.getBlock());
        }
        if (this.target == null && p.getOffhandItem().getItem() instanceof BlockItem bi) {
            this.target = BlockPalette.find(bi.getBlock());
        }
    }

    @Override
    protected void frameUpdate() {
        this.similarBtn.setStyle(this.gradientMode ? Widgets.Button.NEUTRAL : Widgets.Button.PRIMARY);
        this.gradientBtn.setStyle(this.gradientMode ? Widgets.Button.PRIMARY : Widgets.Button.NEUTRAL);
        this.fullBtn.setLabel(tr(this.onlyFull ? "Only full blocks: on" : "Only full blocks: off"));
        if (!BlockPalette.ready()) {
            return;
        }
        if (this.dirty) {
            this.pickBaseFromHands();
            this.dirty = false;
            this.scrollY = 0;
            if (this.base == null) {
                this.results = BlockPalette.similar(new Entry(null, null, 0, 50, 0, 0, true, 1), 2000, this.onlyFull);
                List<Entry> sorted = new ArrayList<>(this.results);
                sorted.sort(Comparator.comparingDouble(BlockPaletteScreen::hueKey));
                this.results = sorted;
            } else if (this.gradientMode) {
                this.results = this.target == null ? List.of()
                        : BlockPalette.gradient(this.base, this.target, this.module.gradientSteps(), this.onlyFull);
            } else {
                this.results = BlockPalette.similar(this.base, this.module.resultCount(), this.onlyFull);
            }
        }
    }

    private static double hueKey(Entry e) {
        double chroma = Math.sqrt(e.a() * e.a() + e.b() * e.b());
        if (chroma < 8) {
            return -100 + e.l() / 100.0;
        }
        double hue = Math.atan2(e.b(), e.a());
        return hue + e.l() / 1000.0;
    }

    @Override
    protected void drawChrome(GuiGraphicsExtractor g, int mouseX, int mouseY, float dt) {
        Font font = this.font;
        UiTheme.textBold(g, font, tr("Block Palette"), this.winX + 16, this.winY + 16, UiTheme.TEXT);
        UiTheme.fill(g, this.winX + 1, this.winY + HEADER_H, this.winX + this.winW - 1, this.winY + HEADER_H + 1, 0x1AFFFFFF);

        int cardX = this.winX + 16;
        if (this.compact) {
            String baseName = this.base == null ? "-" : this.base.block().getName().getString();
            String summary = tr("Base block") + ": " + baseName;
            if (this.gradientMode) summary += "  →  " + (this.target == null ? "-" : this.target.block().getName().getString());
            UiTheme.textFit(g,font,summary,cardX,this.gridY-15,this.gridW,UiTheme.TEXT);
        } else {
            int cardY = this.gridY;
            this.drawCard(g, cardX, cardY, tr(this.gradientMode ? "From" : "Base block"), this.base);
            if (this.gradientMode) this.drawCard(g, cardX, cardY + 70, tr("To"), this.target);
        }

        if (this.statusTime > 0f) {
            this.statusTime -= dt;
            UiTheme.textFit(g, font, this.status, this.winX + 16, this.winY + this.winH - 22, this.winW - 32, UiTheme.SUCCESS);
        } else {
            String hint = this.base == null
                    ? "Hold a block in your hand or click one here to start"
                    : (this.gradientMode
                    ? "Right click a block (or hold one in the offhand) to set the gradient end"
                    : "Click: take the block · Shift+click: make it the base · Right click: gradient end");
            UiTheme.textFit(g, font, tr(hint), this.winX + 16, this.winY + this.winH - 22, this.winW - 32, UiTheme.TEXT_FAINT);
        }
    }

    private void drawCard(GuiGraphicsExtractor g, int x, int y, String label, Entry e) {
        int w = 120;
        int h = 62;
        UiTheme.rrect(g, x, y, w, h, 6, UiTheme.CARD);
        UiTheme.rrectBorder(g, x, y, w, h, 6, UiTheme.BORDER);
        UiTheme.text(g, this.font, label, x + 8, y + 6, UiTheme.TEXT_DIM);
        if (e == null) {
            UiTheme.text(g, this.font, "-", x + 8, y + 26, UiTheme.TEXT_FAINT);
            return;
        }
        g.item(new ItemStack(e.item()), x + 8, y + 20);
        UiTheme.rrectExact(g, x + 30, y + 22, 12, 12, 3, 0xFF000000 | e.rgb());
        UiTheme.text(g, this.font, String.format(Locale.ROOT, "#%06X", e.rgb()), x + 48, y + 24, UiTheme.TEXT_DIM);
        UiTheme.textFit(g, this.font, e.block().getName().getString(), x + 8, y + 44, w - 16, UiTheme.TEXT);
    }

    @Override
    protected void drawOverlay(GuiGraphicsExtractor g, int mouseX, int mouseY, float dt) {
        this.hovered = null;
        if (!BlockPalette.ready()) {
            String text = tr("Reading block colors…") + " " + Math.round(BlockPalette.progress() * 100) + "%";
            UiTheme.textCentered(g, this.font, text, this.gridX + this.gridW / 2, this.gridY + this.gridH / 2, UiTheme.TEXT_DIM);
            return;
        }
        if (this.results.isEmpty()) {
            String text = this.gradientMode && this.target == null
                    ? tr("Choose the end block: right click a block or hold it in the offhand")
                    : tr("Nothing found");
            UiTheme.textFit(g, this.font, text, this.gridX, this.gridY + 8, this.gridW, UiTheme.TEXT_DIM);
            if (this.gradientMode && this.base != null && this.target == null) {
                // в режиме градиента без конца показываем похожие, чтобы было из чего выбрать
                this.results = BlockPalette.similar(this.base, this.module.resultCount(), this.onlyFull);
                this.gradientPick = true;
            }
            return;
        }

        int cols = Math.max(1, this.gridW / CELL);
        int rows = (this.results.size() + cols - 1) / cols;
        int top = this.gradientMode && !this.gradientPick ? 18 : 0;
        float maxScroll = Math.max(0, rows * CELL + top - this.gridH);
        this.scrollY = Math.max(0, Math.min(maxScroll, this.scrollY));
        if (top > 0) {
            this.drawGradientBar(g);
        }

        g.enableScissor(this.gridX, this.gridY + top, this.gridX + this.gridW, this.gridY + this.gridH);
        try {
        for (int i = 0; i < this.results.size(); i++) {
            Entry e = this.results.get(i);
            int cx = this.gridX + (i % cols) * CELL;
            int cy = this.gridY + top + (i / cols) * CELL - Math.round(this.scrollY);
            if (cy + CELL < this.gridY || cy > this.gridY + this.gridH) {
                continue;
            }
            boolean over = mouseX >= cx && mouseX < cx + CELL - 2 && mouseY >= cy && mouseY < cy + CELL - 2
                    && mouseY >= this.gridY + top && mouseY < this.gridY + this.gridH;
            if (over) {
                this.hovered = e;
            }
            UiTheme.rrect(g, cx, cy, CELL - 2, CELL - 2, 4, over ? UiTheme.CARD_HOVER : UiTheme.CARD);
            UiTheme.fill(g, cx + 3, cy + CELL - 6, cx + CELL - 5, cy + CELL - 4, 0xFF000000 | e.rgb());
            g.item(new ItemStack(e.item()), cx + 4, cy + 3);
            if (e == this.target || e == this.base) {
                UiTheme.rrectBorder(g, cx, cy, CELL - 2, CELL - 2, 4, UiTheme.accent());
            }
        }
        } finally {
            g.disableScissor();
        }

        if (this.hovered != null) {
            String name = this.hovered.block().getName().getString()
                    + String.format(Locale.ROOT, "  #%06X", this.hovered.rgb());
            int tw = UiTheme.width(this.font, name) + 12;
            int bx = Math.min(mouseX + 10, this.width - tw - 4);
            int by = mouseY - 18;
            g.nextStratum();
            UiTheme.rrect(g, bx, by, tw, 14, 5, 0xF2101320);
            UiTheme.text(g, this.font, name, bx + 6, by + 3, UiTheme.TEXT);
        }
    }

    private boolean gradientPick;

    private void drawGradientBar(GuiGraphicsExtractor g) {
        int n = this.results.size();
        if (n < 2) {
            return;
        }
        int w = Math.min(this.gridW, n * CELL) - 2;
        for (int x = 0; x < w; x++) {
            float t = x / (float) (w - 1) * (n - 1);
            int i = Math.min(n - 2, (int) t);
            int c = UiTheme.lerpColor(0xFF000000 | this.results.get(i).rgb(), 0xFF000000 | this.results.get(i + 1).rgb(), t - i);
            UiTheme.fill(g, this.gridX + x, this.gridY + 4, this.gridX + x + 1, this.gridY + 12, c);
        }
    }

    private Entry entryAt(double mx, double my) {
        if (!BlockPalette.ready() || this.results.isEmpty() || mx < this.gridX || mx >= this.gridX + this.gridW
                || my < this.gridY || my >= this.gridY + this.gridH) {
            return null;
        }
        int cols = Math.max(1, this.gridW / CELL);
        int top = this.gradientMode && !this.gradientPick ? 18 : 0;
        if (my < this.gridY + top) return null;
        double ly = my - this.gridY - top + Math.round(this.scrollY);
        double lx = mx - this.gridX;
        if (ly < 0 || lx < 0) {
            return null;
        }
        int col = (int) (lx / CELL);
        int row = (int) (ly / CELL);
        if (col >= cols || lx - col * CELL >= CELL - 2 || ly - row * CELL >= CELL - 2) {
            return null;
        }
        int i = row * cols + col;
        return i < this.results.size() ? this.results.get(i) : null;
    }

    @Override
    protected boolean onBackgroundClick(double mx, double my, int button) {
        Entry e = this.entryAt(mx, my);
        if (e == null) {
            return true;
        }
        boolean shift = hasShiftDown();
        if (button == 1) {
            this.target = e;
            this.gradientMode = true;
            this.gradientPick = false;
            this.dirty = true;
        } else if (button == 0 && (shift || this.base == null)) {
            this.base = e;
            this.gradientPick = false;
            this.dirty = true;
        } else if (button == 0 && this.gradientMode && this.gradientPick) {
            this.target = e;
            this.gradientPick = false;
            this.dirty = true;
        } else if (button == 0) {
            this.give(e);
        }
        return true;
    }

    private static boolean hasShiftDown() {
        Minecraft mc = Minecraft.getInstance();
        return net.developer.chromavisuals.client.ActionKey.isDown(mc, org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT_SHIFT)
                || net.developer.chromavisuals.client.ActionKey.isDown(mc, org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT_SHIFT);
    }

    private void give(Entry e) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || mc.gameMode == null) {
            return;
        }
        if (!p.getAbilities().instabuild) {
            this.say(tr("Taking blocks works only in creative mode"));
            return;
        }
        var inv = p.getInventory();
        int slot = -1;
        for (int i = 0; i < 9; i++) {
            if (inv.getItem(i).is(e.item())) {
                slot = i;
                break;
            }
        }
        if (slot < 0) {
            for (int i = 0; i < 9; i++) {
                if (inv.getItem(i).isEmpty()) {
                    slot = i;
                    break;
                }
            }
        }
        if (slot < 0) {
            slot = inv.getSelectedSlot();
        }
        ItemStack stack = new ItemStack(e.item(), e.item().getDefaultMaxStackSize());
        inv.setItem(slot, stack);
        mc.gameMode.handleCreativeModeItemAdd(stack, 36 + slot);
        this.say(tr("Added to the hotbar:") + " " + e.block().getName().getString());
    }

    private void say(String text) {
        this.status = text;
        this.statusTime = 2.5f;
    }

    @Override
    public boolean mouseScrolled(double realX, double realY, double scrollX, double scrollY) {
        this.scrollY -= (float) scrollY * CELL;
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
