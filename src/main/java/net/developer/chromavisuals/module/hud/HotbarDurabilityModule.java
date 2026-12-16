package net.developer.chromavisuals.module.hud;

import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.client.ModFont;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.ItemStack;

/** Процент прочности над инструментами и бронёй в хотбаре. */
public class HotbarDurabilityModule extends Module {

    public HotbarDurabilityModule() {
        super("Hotbar Durability", "Durability percent above tools in your hotbar", Category.HUD, false);
    }

    @Override
    public void renderHud(GuiGraphicsExtractor g, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || mc.options.hideGui || !ModConfig.hudEnabled || p.isSpectator()) {
            return;
        }
        int left = mc.getWindow().getGuiScaledWidth() / 2 - 91;
        int top = mc.getWindow().getGuiScaledHeight() - 22;
        var pose = g.pose();
        for (int i = 0; i < 9; i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (!s.isDamageableItem() || s.getMaxDamage() <= 0) {
                continue;
            }
            int pct = Math.round(100f * (s.getMaxDamage() - s.getDamageValue()) / s.getMaxDamage());
            String t = pct + "%";
            int color = pct > 50 ? 0xFF5BDA6A : pct > 20 ? 0xFFF2D14A : 0xFFE5484D;
            int cx = left + 3 + i * 20 + 8;
            pose.pushMatrix();
            pose.translate(cx, top - 5);
            pose.scale(0.6f, 0.6f);
            ModFont.drawBold(g, mc.font, t, -ModFont.widthBold(mc.font, t) / 2, 0, color, true);
            pose.popMatrix();
        }
    }
}
