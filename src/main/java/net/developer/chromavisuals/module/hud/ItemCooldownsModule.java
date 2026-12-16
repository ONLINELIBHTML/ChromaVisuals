package net.developer.chromavisuals.module.hud;

import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.HudDraggable;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.client.HudStyle;
import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Перезарядка предметов из инвентаря: жемчуг, щит после топора, хорус, заряд ветра... */
public class ItemCooldownsModule extends Module implements HudDraggable {

    private final NumberSetting x = register(new NumberSetting("X", "Horizontal position", 0, 4000, 1, 6, " px"));
    private final NumberSetting y = register(new NumberSetting("Y", "Vertical position", 0, 4000, 1, 250, " px"));

    private int shown = 1;

    public ItemCooldownsModule() {
        super("Item Cooldowns", "Cooldown bars for ender pearls, shields, chorus fruit, wind charges and more", Category.HUD, false);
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
        float partial = deltaTracker.getGameTimeDeltaPartialTick(false);
        List<ItemStack> items = new ArrayList<>();
        Set<Identifier> groups = new HashSet<>();
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (!s.isEmpty() && p.getCooldowns().isOnCooldown(s) && groups.add(p.getCooldowns().getCooldownGroup(s))) {
                items.add(s);
            }
        }
        this.shown = Math.max(1, items.size());
        if (items.isEmpty()) {
            return;
        }
        int px = Math.round(this.x.get());
        int py = Math.round(this.y.get());
        HudStyle.panel(g, px, py, 80, items.size() * 20 + 4, 1f);
        for (int i = 0; i < items.size(); i++) {
            ItemStack s = items.get(i);
            float left = p.getCooldowns().getCooldownPercent(s, partial);
            int ry = py + 2 + i * 20;
            g.item(s, px + 3, ry + 1);
            UiTheme.fill(g, px + 23, ry + 8, px + 76, ry + 11, 0x60FFFFFF);
            UiTheme.fill(g, px + 23, ry + 8, px + 23 + Math.round(53 * left), ry + 11, UiTheme.hudAccent());
        }
    }

    @Override
    public String hudLabel() {
        return "Item Cooldowns";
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
        return 80;
    }

    @Override
    public int hudHeight() {
        return this.shown * 20 + 4;
    }

    @Override
    public void setHudPosition(int hx, int hy) {
        this.x.set(hx);
        this.y.set(hy);
    }
}
