package net.developer.chromavisuals.module.hud;

import net.developer.chromavisuals.client.HudStyle;

import net.developer.chromavisuals.client.ModFont;
import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ColorSetting;
import net.developer.chromavisuals.api.module.HudDraggable;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.developer.chromavisuals.module.pvp.ClickTracker;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * W/A/S/D, SPACE, SHIFT, CTRL(бег), ЛКМ, ПКМ + CPS. Состояние берётся из
 * KeyMapping'ов игры (options.key*), поэтому учитывает переназначенные клавиши.
 */
public class KeystrokesHudModule extends Module implements HudDraggable {

    private static final int W = 0, A = 1, S = 2, D = 3, SPACE = 4, SHIFT = 5, CTRL = 6, LMB = 7, RMB = 8;

    private final NumberSetting x = register(new NumberSetting("X", "Horizontal position", 0, 4000, 1, 250, " px"));
    private final NumberSetting y = register(new NumberSetting("Y", "Vertical position", 0, 4000, 1, 130, " px"));
    private final NumberSetting scale = register(new NumberSetting("Size", "Key size", 0.5f, 2.0f, 0.05f, 1.0f, "x"));
    private final NumberSetting bgAlpha = register(new NumberSetting("Background Opacity", "Key background opacity", 0.0f, 1.0f, 0.05f, 0.5f, ""));
    private final ColorSetting activeColor = register(new ColorSetting("Pressed Key Color", "Highlight color when pressed", 119, 0, 238, 255).hud());

    private final boolean[] down = new boolean[9];
    private final float[] anim = new float[9];
    private long lastNanos = 0L;

    public KeystrokesHudModule() {
        super("Keystrokes", "Pressed keys and CPS", Category.HUD, false);
    }

    @Override
    public void renderHud(GuiGraphicsExtractor g, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();

        if (mc.player == null || mc.options.hideGui || !ModConfig.hudEnabled) {
            return;
        }

        var o = mc.options;
        this.down[W] = o.keyUp.isDown();
        this.down[A] = o.keyLeft.isDown();
        this.down[S] = o.keyDown.isDown();
        this.down[D] = o.keyRight.isDown();
        this.down[SPACE] = o.keyJump.isDown();
        this.down[SHIFT] = o.keyShift.isDown();
        this.down[CTRL] = o.keySprint.isDown();
        this.down[LMB] = o.keyAttack.isDown();
        this.down[RMB] = o.keyUse.isDown();

        long now = System.nanoTime();
        float dt = this.lastNanos == 0L ? 0f : Math.min((now - this.lastNanos) / 1.0e9f, 0.1f);
        this.lastNanos = now;

        float k = Math.min(1.0f, dt * 18.0f);
        for (int i = 0; i < this.anim.length; i++) {
            this.anim[i] += ((this.down[i] ? 1.0f : 0.0f) - this.anim[i]) * k;
        }

        float s = this.scale.get();
        int key = Math.round(18 * s);
        int gap = Math.max(1, Math.round(2 * s));
        int bx = Math.round(this.x.get());
        int by = Math.round(this.y.get());

        this.drawKey(g, mc, W, "W", bx + key + gap, by, key, key);
        this.drawKey(g, mc, A, "A", bx, by + key + gap, key, key);
        this.drawKey(g, mc, S, "S", bx + key + gap, by + key + gap, key, key);
        this.drawKey(g, mc, D, "D", bx + (key + gap) * 2, by + key + gap, key, key);

        int wide = key * 3 + gap * 2;
        int half = (wide - gap) / 2;
        int row = by + (key + gap) * 2;

        this.drawKey(g, mc, SPACE, "SPACE", bx, row, wide, key);
        row += key + gap;

        this.drawKey(g, mc, SHIFT, "SHIFT", bx, row, half, key);
        this.drawKey(g, mc, CTRL, "CTRL", bx + half + gap, row, half, key);
        row += key + gap;

        this.drawKey(g, mc, LMB, "LMB " + ClickTracker.leftCps(), bx, row, half, key);
        this.drawKey(g, mc, RMB, "RMB " + ClickTracker.rightCps(), bx + half + gap, row, half, key);
    }

    private void drawKey(GuiGraphicsExtractor g, Minecraft mc, int index, String label, int x, int y, int w, int h) {
        float a = this.anim[index];

        int base = (Math.round(this.bgAlpha.get() * 255.0f) << 24) | 0x00101018;
        int fill = UiTheme.lerpColor(base, this.activeColor.argb(), a);

        if (HudStyle.style() == HudStyle.CLASSIC) {
            g.fill(x, y, x + w, y + h, fill);
        } else {
            int r = Math.min(4, h / 3);
            UiTheme.rrect(g, x, y, w, h, r, fill);
            UiTheme.rrectBorder(g, x, y, w, h, r, UiTheme.lerpColor(0x1CFFFFFF, 0x60FFFFFF, a));
        }

        if (a > 0.02f) {
            int span = Math.round((w-4)*a);
            UiTheme.fill(g,x+(w-span)/2,y+h-2,x+(w+span)/2,y+h-1,UiTheme.withAlpha(0xFFFFFFFF,a*0.8f));
        }
        int textColor = UiTheme.lerpColor(0xFFB0B0C8, 0xFFFFFFFF, a);
        int tw = ModFont.width(mc.font, label);

        ModFont.draw(g, mc.font, label, x + Math.max(1, (w - tw) / 2), y + (h - mc.font.lineHeight) / 2, textColor, true);
    }

    // ---- HudDraggable ----
    @Override
    public String hudLabel() {
        return this.name();
    }

    @Override
    public int hudX() {
        return Math.round(this.x.get());
    }

    @Override
    public int hudY() {
        return Math.round(this.y.get());
    }

    @Override
    public int hudWidth() {
        Minecraft mc = Minecraft.getInstance();
        float s = this.scale.get();
        int key = Math.round(18 * s);
        int gap = Math.max(1, Math.round(2 * s));
        return 3 * key + 2 * gap;
    }

    @Override
    public int hudHeight() {
        Minecraft mc = Minecraft.getInstance();
        float s = this.scale.get();
        int key = Math.round(18 * s);
        int gap = Math.max(1, Math.round(2 * s));
        return 4 * (key + gap);
    }

    @Override
    public void setHudPosition(int newX, int newY) {
        this.x.set(newX);
        this.y.set(newY);
    }
}