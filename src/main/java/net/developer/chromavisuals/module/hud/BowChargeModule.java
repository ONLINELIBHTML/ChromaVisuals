package net.developer.chromavisuals.module.hud;

import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.client.ModFont;
import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TridentItem;

/** Дуга заряда лука, арбалета и трезубца вокруг прицела и запас стрел. */
public class BowChargeModule extends Module {

    private final BooleanSetting arrows = register(new BooleanSetting("Arrow Count", "Show how many arrows you have while holding a bow", true));

    public BowChargeModule() {
        super("Bow Charge", "A charge arc around the crosshair for bows, crossbows and tridents", Category.HUD, false);
    }

    @Override
    public void renderHud(GuiGraphicsExtractor g, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || mc.options.hideGui || !ModConfig.hudEnabled) {
            return;
        }
        ItemStack main = p.getMainHandItem();
        boolean bow = main.getItem() instanceof BowItem || main.getItem() instanceof CrossbowItem;
        float cx = mc.getWindow().getGuiScaledWidth() / 2f;
        float cy = mc.getWindow().getGuiScaledHeight() / 2f;

        if (p.isUsingItem()) {
            ItemStack using = p.getUseItem();
            int ticks = p.getTicksUsingItem();
            float charge = -1;
            if (using.getItem() instanceof BowItem) {
                charge = BowItem.getPowerForTime(ticks);
            } else if (using.getItem() instanceof CrossbowItem) {
                charge = Math.min(1f, (float) ticks / CrossbowItem.getChargeDuration(using, p));
            } else if (using.getItem() instanceof TridentItem) {
                charge = Math.min(1f, ticks / 10f);
            }
            if (charge >= 0) {
                int color = charge >= 1f ? 0xFF5BDA6A : UiTheme.lerpColor(0xFFF2D14A, 0xFFFFFFFF, charge);
                int segments = 24;
                float r = 11f;
                for (int i = 0; i < segments; i++) {
                    double a0 = -Math.PI / 2 + i * Math.PI * 2 / segments;
                    double a1 = -Math.PI / 2 + (i + 1) * Math.PI * 2 / segments;
                    boolean filled = (float) i / segments < charge;
                    UiTheme.line(g, cx + (float) Math.cos(a0) * r, cy + (float) Math.sin(a0) * r,
                            cx + (float) Math.cos(a1) * r, cy + (float) Math.sin(a1) * r, 1.5f,
                            filled ? color : 0x50FFFFFF);
                }
            }
        }

        if (bow && this.arrows.get()) {
            int count = 0;
            for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
                ItemStack s = p.getInventory().getItem(i);
                if (s.is(ItemTags.ARROWS)) {
                    count += s.getCount();
                }
            }
            boolean infinite = p.getAbilities().instabuild;
            String t = infinite ? "∞" : Integer.toString(count);
            int color = count == 0 && !infinite ? 0xFFE5484D : 0xFFF4F5FA;
            g.item(new ItemStack(Items.ARROW), Math.round(cx) + 14, Math.round(cy) + 6);
            ModFont.draw(g, mc.font, t, Math.round(cx) + 31, Math.round(cy) + 10, color, true);
        }
    }
}
