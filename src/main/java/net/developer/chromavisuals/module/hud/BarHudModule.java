package net.developer.chromavisuals.module.hud;

import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ColorSetting;
import net.developer.chromavisuals.api.module.HudDraggable;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.client.HudStyle;
import net.developer.chromavisuals.client.ModFont;
import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/**
 * Полоска-показатель (здоровье, броня, голод, воздух, опыт...).
 * Вид: [иконка в островке] [полоска] [значение в островке], например  [♥] ━━━━━━━━━━ [20/20].
 * Оба островка одной высоты. Позиция (X/Y) - это начало полоски.
 */
public abstract class BarHudModule extends Module implements HudDraggable {

    private static int nextSlot = 0;

    protected static final int BAR_H = 6;
    protected static final int ICON = 10;
    private static final int ICON_GAP = 4;
    private static final int LABEL_GAP = 4;
    private static final int ISLAND_PAD_X = 6;

    protected final NumberSetting x;
    protected final NumberSetting y;
    protected final NumberSetting width;
    protected final ColorSetting color;
    protected final ColorSetting iconColor;
    protected final BooleanSetting iconBackground;
    private float shown = Float.NaN;
    private long lastNanos;

    /**
     * defaultX/defaultY оставлены для совместимости с наследниками, позиция
     * по умолчанию считается автоматически. Дальше элемент двигается мышью
     * (откройте чат), поэтому X/Y скрыты из окна настроек.
     */
    protected BarHudModule(String name, String description, boolean defaultEnabled, int defaultX, int defaultY,
                           int defaultR, int defaultG, int defaultB) {
        super(name, description, Category.HUD, defaultEnabled);

        int autoY = 12 + 17 * nextSlot++;

        this.x = register(new NumberSetting("X", "Horizontal position", 0, 4000, 1, 250, " px"));
        this.y = register(new NumberSetting("Y", "Vertical position", 0, 4000, 1, autoY, " px"));
        this.x.setVisible(false);
        this.y.setVisible(false);

        this.width = register(new NumberSetting("Width", "Bar width", 20, 300, 1, 80, " px"));
        this.color = register(new ColorSetting("Color", "Color of the filled part", defaultR, defaultG, defaultB, 255).hud());

        int ic = this.defaultIconColor();
        this.iconColor = register(new ColorSetting("Icon color", "Color of the icon to the left of the bar",
                (ic >> 16) & 0xFF, (ic >> 8) & 0xFF, ic & 0xFF, 255));
        this.iconBackground = register(new BooleanSetting("Icon background", "Dark island behind the icon, like the value has", true));
    }

    /** Цвет иконки по умолчанию (0xRRGGBB). Вызывается из конструктора - только константы. */
    protected int defaultIconColor() {
        return 0xFFFFFF;
    }

    /** Текущее значение 0..1. */
    protected abstract float fraction(Minecraft client);

    /** Текст справа от полосы, например "18/20". Может вернуть null. */
    protected abstract String label(Minecraft client);

    /** Имя своей иконки из textures/hud/icons (health, armor, hunger, saturation, air, xp). null - без иконки. */
    protected String iconName() {
        return null;
    }

    private static final int[] ICON_SIZES = {10, 20, 30, 40};

    /**
     * Рисует иконку ICON×ICON в точке (x, y). Берётся вариант текстуры, у которого
     * один пиксель совпадает с пикселем экрана, - поэтому края остаются гладкими при любом GUI scale.
     * Текстура - три кадра в ряд: обводка, серая форма (перекрашивается в "Icon color"), блики.
     */
    protected void drawIcon(GuiGraphicsExtractor g, int x, int y) {
        String name = this.iconName();
        if (name == null) {
            return;
        }
        int want = ICON * Math.max(1, UiTheme.deviceScale);
        int size = ICON_SIZES[ICON_SIZES.length - 1];
        for (int s : ICON_SIZES) {
            if (s >= want) {
                size = s;
                break;
            }
        }
        Identifier tex = Identifier.fromNamespaceAndPath("chromavisuals", "textures/hud/icons/" + name + "_" + size + ".png");
        int texW = size * 3;
        g.blit(RenderPipelines.GUI_TEXTURED, tex, x, y, 0f, 0f, ICON, ICON, size, size, texW, size, 0xFFFFFFFF);
        g.blit(RenderPipelines.GUI_TEXTURED, tex, x, y, (float) size, 0f, ICON, ICON, size, size, texW, size, this.iconColor.argb());
        g.blit(RenderPipelines.GUI_TEXTURED, tex, x, y, (float) (size * 2), 0f, ICON, ICON, size, size, texW, size, 0xFFFFFFFF);
    }

    private static int islandHeight(Font font) {
        return Math.max(ICON + 2, font.lineHeight + 3);
    }

    private static int iconBox(Font font) {
        return islandHeight(font);
    }

    @Override
    public void renderHud(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
        Minecraft client = Minecraft.getInstance();

        if (client.player == null || client.options.hideGui || !ModConfig.hudEnabled) {
            return;
        }

        Font font = client.font;
        String label = this.label(client);
        BarHudGeometry.Plan layout = this.geometry(font, label);
        int ih = islandHeight(font);
        if (!layout.visible() || this.hudHeight() == 0) return;
        // Draw around the same clamped origin as ModuleManager's scaling transform and the HUD editor.
        // Keep persisted X/Y and Width untouched when resolution or scale changes.
        int px = HudViewport.clampPosition(this.hudX(), graphics.guiWidth(), layout.totalWidth(), this.hudScale()) + this.leftInset(font);
        int py = HudViewport.clampPosition(this.hudY(), graphics.guiHeight(), ih, this.hudScale()) + ih / 2 - BAR_H / 2;
        int w = layout.barWidth();
        int cy = py + BAR_H / 2; // общая средняя линия иконки, полоски и островка

        float frac = Math.max(0f, Math.min(1f, this.fraction(client)));

        // Плавное изменение заполнения (урон/лечение "перетекают")
        long now = System.nanoTime();
        float dt = this.lastNanos == 0L ? 0.016f : Math.min(0.1f, (now - this.lastNanos) / 1e9f);
        this.lastNanos = now;
        this.shown = Float.isNaN(this.shown) ? frac : this.shown + (frac - this.shown) * Math.min(1f, dt * 10f);

        int iy = cy - ih / 2;

        // Иконка слева от полоски - в таком же тёмном островке, как значение
        if (this.iconName() != null) {
            int box = iconBox(font);
            int bx = px - ICON_GAP - box;
            if (this.iconBackground.get()) {
                HudStyle.island(graphics, bx, iy, box, ih, 1f);
            }
            this.drawIcon(graphics, bx + (box - ICON) / 2, iy + (ih - ICON) / 2);
        }

        if (this instanceof HealthHudModule health && health.hearts.get()) {
            float max = client.player.getMaxHealth(), absorption = client.player.getAbsorptionAmount();
            float scale = Math.min(1.3f, w/(float)Math.max(1,net.developer.chromavisuals.client.HeartRow.width(max,absorption)));
            net.developer.chromavisuals.client.HeartRow.draw(graphics,px,py-1,shown*max,max,absorption,scale,1f);
        } else {
            HudStyle.bar(graphics, px, py, w, BAR_H, this.shown, this.color.argb(), 1f);
        }

        // Значение в тёмном островке (как у CPS)
        if (layout.showLabel() && label != null) {
            int iw = ModFont.width(font, label) + ISLAND_PAD_X * 2;
            int ix = px + w + LABEL_GAP;
            HudStyle.island(graphics, ix, iy, iw, ih, 1f);
            HudStyle.text(graphics, font, label, ix + ISLAND_PAD_X, iy + (ih - font.lineHeight) / 2 + 1,
                    UiTheme.lerpColor(this.color.argb(), 0xFFFFFFFF, 0.6f), 1f);
        }
    }

    private int leftInset(Font font) {
        return this.iconName() == null ? 1 : ICON_GAP + iconBox(font);
    }

    private BarHudGeometry.Plan geometry(Font font, String label) {
        int logicalWidth = HudViewport.logical(Minecraft.getInstance().getWindow().getGuiScaledWidth(), this.hudScale());
        int labelSpace = label == null ? 0 : LABEL_GAP + ModFont.width(font, label) + ISLAND_PAD_X * 2;
        return BarHudGeometry.plan(logicalWidth, Math.round(this.width.get()), this.leftInset(font), labelSpace);
    }

    // ---- HudDraggable ----

    @Override
    public String hudLabel() {
        return this.name();
    }

    @Override
    public int hudX() {
        return Math.round(this.x.get()) - this.leftInset(Minecraft.getInstance().font);
    }

    @Override
    public int hudY() {
        Font font = Minecraft.getInstance().font;
        return Math.round(this.y.get()) + BAR_H / 2 - islandHeight(font) / 2;
    }

    @Override
    public int hudDrawX() {
        return HudViewport.clampPosition(this.hudX(), Minecraft.getInstance().getWindow().getGuiScaledWidth(), this.hudWidth(), this.hudScale());
    }

    @Override
    public int hudDrawY() {
        return HudViewport.clampPosition(this.hudY(), Minecraft.getInstance().getWindow().getGuiScaledHeight(), this.hudHeight(), this.hudScale());
    }

    @Override
    public int hudWidth() {
        Minecraft mc = Minecraft.getInstance();
        return this.geometry(mc.font, mc.player == null ? null : this.label(mc)).totalWidth();
    }

    @Override
    public int hudHeight() {
        Minecraft mc = Minecraft.getInstance();
        int height = islandHeight(mc.font);
        return height <= HudViewport.logical(mc.getWindow().getGuiScaledHeight(), this.hudScale()) ? height : 0;
    }

    @Override
    public void setHudPosition(int newX, int newY) {
        Font font = Minecraft.getInstance().font;
        this.x.set(newX + this.leftInset(font));
        this.y.set(newY - BAR_H / 2 + islandHeight(font) / 2);
    }
}
