package net.developer.chromavisuals.module.hud;

import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.HudDraggable;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.client.HudStyle;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.ItemStack;

/** Основной инвентарь (27 слотов) прямо на экране, без открытия инвентаря. */
public class InventoryHudModule extends Module implements HudDraggable {

    private static final int SLOT = 18;

    private final NumberSetting x = register(new NumberSetting("X", "Horizontal position", -1, 4000, 1, -1, " px"));
    private final NumberSetting y = register(new NumberSetting("Y", "Vertical position", -1, 4000, 1, -1, " px"));

    public InventoryHudModule() {
        super("Inventory HUD", "Your main inventory shown on screen", Category.HUD, false);
        this.x.setVisible(false);
        this.y.setVisible(false);
    }

    @Override
    public void renderHud(GuiGraphicsExtractor g, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || mc.options.hideGui || !ModConfig.hudEnabled) {
            return;
        }
        int px = this.hudX();
        int py = this.hudY();
        HudStyle.panel(g, px, py, 9 * SLOT + 4, 3 * SLOT + 4, 1f);
        for (int i = 0; i < 27; i++) {
            ItemStack s = p.getInventory().getItem(9 + i);
            int sx = px + 2 + (i % 9) * SLOT + 1;
            int sy = py + 2 + (i / 9) * SLOT + 1;
            g.fill(sx, sy, sx + 16, sy + 16, 0x30FFFFFF);
            if (!s.isEmpty()) {
                g.item(s, sx, sy);
                g.itemDecorations(mc.font, s, sx, sy);
            }
        }
    }

    @Override
    public String hudLabel() {
        return "Inventory HUD";
    }

    @Override
    public int hudX() {
        int sw = Minecraft.getInstance().getWindow().getGuiScaledWidth();
        int v = Math.round(this.x.get());
        // -1 = у правого края
        return v < 0 ? sw - this.hudWidth() - 4 : Math.min(v, Math.max(0, sw - this.hudWidth()));
    }

    @Override
    public int hudY() {
        int sh = Minecraft.getInstance().getWindow().getGuiScaledHeight();
        int v = Math.round(this.y.get());
        // -1 = над хотбаром
        return v < 0 ? sh - this.hudHeight() - 42 : Math.min(v, Math.max(0, sh - this.hudHeight()));
    }

    @Override
    public int hudWidth() {
        return 9 * SLOT + 4;
    }

    @Override
    public int hudHeight() {
        return 3 * SLOT + 4;
    }

    @Override
    public void setHudPosition(int hx, int hy) {
        this.x.set(hx);
        this.y.set(hy);
    }
}
