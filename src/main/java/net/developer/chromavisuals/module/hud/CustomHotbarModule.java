package net.developer.chromavisuals.module.hud;

import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ColorSetting;
import net.developer.chromavisuals.api.module.ModeSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

/**
 * Свой вид хотбара: вместо текстуры игры рисуем панель, слоты и рамку выбранного слота
 * своими цветами. Есть готовые пресеты и режим Custom со своими цветами.
 * Подмена спрайтов делается в GuiHotbarMixin.
 */
public class CustomHotbarModule extends Module {

    public static CustomHotbarModule INSTANCE;

    private static final String[] PRESETS = {"Pure Black", "Pure White", "Glass", "Rainbow", "Neon", "Accent", "Custom"};

    private final ModeSetting preset = register(new ModeSetting("Preset",
            "Ready looks: Pure Black, Pure White, Glass (see-through), Rainbow (colors flow), Neon (glowing outline), "
                    + "Accent (menu color). Custom: your own colors below", PRESETS, 0, i -> this.updateVisibility()));
    private final ColorSetting background = register(new ColorSetting("Background", "Color of the hotbar panel", 10, 10, 14, 200));
    private final ColorSetting slot = register(new ColorSetting("Slot", "Color of each slot", 255, 255, 255, 18));
    private final ColorSetting selection = register(new ColorSetting("Selection", "Color of the selected slot frame", 255, 255, 255, 255));
    private final ColorSetting outline = register(new ColorSetting("Outline", "Color of the outline around the hotbar", 255, 255, 255, 40));
    private final NumberSetting radius = register(new NumberSetting("Corner Radius", "How round the corners are", 0, 8, 1, 4, " px"));
    private final BooleanSetting slots = register(new BooleanSetting("Show Slots", "Draw a box for every slot", true));
    private final BooleanSetting fillSelected = register(new BooleanSetting("Fill Selected", "Light up the selected slot, not only its frame", true));
    private final NumberSetting speed = register(new NumberSetting("Rainbow Speed", "How fast the rainbow moves", 0.2f, 3f, 0.1f, 1f, "x"));

    public CustomHotbarModule() {
        super("Custom Hotbar", "Your own hotbar look: black, white, rainbow and more", Category.HUD, false);
        INSTANCE = this;
        this.updateVisibility();
    }

    private void updateVisibility() {
        if (this.speed == null) {
            return;
        }
        boolean custom = this.preset.index() == 6;
        this.background.setVisible(custom);
        this.slot.setVisible(custom);
        this.selection.setVisible(custom);
        this.outline.setVisible(custom);
        this.speed.setVisible(this.preset.index() == 3 || this.preset.index() == 4);
    }

    public static boolean active() {
        CustomHotbarModule m = INSTANCE;
        return m != null && m.isEnabled();
    }

    private int rainbow(float offset) {
        float t = (System.currentTimeMillis() % 100000L) / 1000f * 0.25f * this.speed.get();
        return 0xFF000000 | (java.awt.Color.HSBtoRGB((t + offset) % 1f, 0.75f, 1f) & 0xFFFFFF);
    }

    /** Цвета: фон, слот, выбор, обводка. */
    private int[] colors(float pos) {
        return switch (this.preset.index()) {
            case 1 -> new int[]{0xE6F4F5F8, 0x16000000, 0xFF14161E, 0x40000000};
            case 2 -> new int[]{0x55101018, 0x14FFFFFF, 0xEEFFFFFF, 0x30FFFFFF};
            case 3 -> {
                int c = this.rainbow(pos);
                yield new int[]{0xC80A0A10, 0x14FFFFFF, c, UiTheme.withAlpha(c, 0.8f)};
            }
            case 4 -> {
                int c = this.rainbow(0.55f + pos * 0.1f);
                yield new int[]{0xD8050508, 0x10FFFFFF, c, UiTheme.withAlpha(c, 0.9f)};
            }
            case 5 -> new int[]{UiTheme.hudPanel(210), 0x14FFFFFF, UiTheme.accentLight(), UiTheme.withAlpha(UiTheme.accent(), 0.6f)};
            case 6 -> new int[]{this.background.argb(), this.slot.argb(), this.selection.argb(), this.outline.argb()};
            default -> new int[]{0xF0000000, 0x12FFFFFF, 0xFFFFFFFF, 0x30FFFFFF};
        };
    }

    /** Рисует свой вариант спрайта хотбара. true, если нарисовали (игровой спрайт пропускаем). */
    private float cursor;
    private long cursorTime;

    public boolean draw(GuiGraphicsExtractor g, Identifier sprite, int x, int y, int w, int h) {
        String path = sprite.getPath();
        int r = Math.round(this.radius.get());
        int screenW = g.guiWidth();
        float pos = screenW <= 0 ? 0f : (float) x / screenW;
        int[] c = this.colors(pos);
        if (path.equals("hud/hotbar")) {
            UiTheme.rrect(g, x, y, w, h, r, c[0]);
            if (this.slots.get()) {
                for (int i = 0; i < 9; i++) {
                    UiTheme.rrect(g, x + 3 + i * 20, y + 3, 16, 16, Math.max(0, r - 2), c[1]);
                }
            }
            if ((c[3] >>> 24) > 0) {
                if (this.preset.index() == 3) {
                    // радужная обводка: цвет идёт вдоль хотбара
                    for (int i = 0; i < w; i += 2) {
                        int col = this.rainbow(pos + i / 182f * 0.5f);
                        g.fill(x + i, y, x + Math.min(w, i + 2), y + 1, col);
                        g.fill(x + i, y + h - 1, x + Math.min(w, i + 2), y + h, col);
                    }
                } else {
                    UiTheme.rrectBorder(g, x, y, w, h, r, c[3]);
                }
            }
            return true;
        }
        if (path.equals("hud/hotbar_selection")) {
            long now = System.nanoTime();
            if (cursorTime == 0 || now-cursorTime>350_000_000L || Math.abs(cursor-x)>162) cursor=x;
            cursor = UiTheme.approach(cursor,x,(now-cursorTime)/1e9f,25);
            cursorTime=now;
            x=Math.round(cursor);
            int sel = this.preset.index() == 3 ? this.rainbow(pos + 0.3f) : c[2];
            if (this.fillSelected.get()) {
                UiTheme.rrect(g, x + 1, y + 1, w - 2, h - 2, Math.max(0, r - 1), UiTheme.withAlpha(sel, 0.22f));
            }
            UiTheme.rrectBorder(g, x + 1, y + 1, w - 2, h - 2, Math.max(0, r - 1), sel);
            if (this.preset.index() == 4) {
                // неоновое свечение
                UiTheme.rrectBorder(g, x, y, w, h, r, UiTheme.withAlpha(sel, 0.45f));
                UiTheme.rrectBorder(g, x - 1, y - 1, w + 2, h + 2, r + 1, UiTheme.withAlpha(sel, 0.2f));
            }
            return true;
        }
        if (path.startsWith("hud/hotbar_offhand")) {
            UiTheme.rrect(g, x + 1, y + 1, w - 2, h - 2, r, c[0]);
            if ((c[3] >>> 24) > 0) {
                UiTheme.rrectBorder(g, x + 1, y + 1, w - 2, h - 2, r, c[3]);
            }
            return true;
        }
        return false;
    }
}
