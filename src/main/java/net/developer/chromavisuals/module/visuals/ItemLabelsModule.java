package net.developer.chromavisuals.module.visuals;

import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.client.ModFont;
import net.developer.chromavisuals.client.WorldProjector;
import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.minecraft.ChatFormatting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;

import java.util.ArrayList;
import java.util.List;

/** Название и количество над выпавшими предметами - удобно искать лут после смерти или боя. */
public class ItemLabelsModule extends Module {

    private final NumberSetting range = register(new NumberSetting("Range", "Show labels only this close", 3, 32, 1, 12, " bl."));
    private final BooleanSetting rarityColor = register(new BooleanSetting("Rarity Color", "Color the name by item rarity", true));
    private final BooleanSetting despawn = register(new BooleanSetting("Despawn Timer", "Time left before the item disappears (5 minutes after it dropped)", false));
    private final BooleanSetting background = register(new BooleanSetting("Background", "Dark plate behind the text", true));

    private final List<ItemEntity> visible = new ArrayList<>();
    private final double[] proj = new double[3];

    public ItemLabelsModule() {
        super("Item Labels", "Names above dropped items", Category.VISUALS, false);
    }

    @Override
    protected void onDisable() {
        this.visible.clear();
    }

    @Override
    public void onTick() {
        this.visible.clear();
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            return;
        }
        double r = this.range.get();
        for (Entity e : mc.level.entitiesForRendering()) {
            if (e instanceof ItemEntity item && e.distanceToSqr(mc.player) <= r * r && net.developer.chromavisuals.client.LegitVisibility.canSee(e)) {
                this.visible.add(item);
                if (this.visible.size() >= 40) {
                    break;
                }
            }
        }
    }

    @Override
    public void renderHud(GuiGraphicsExtractor g, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        if (this.visible.isEmpty() || mc.player == null || mc.level == null || mc.options.hideGui || !ModConfig.hudEnabled || !WorldProjector.begin(mc)) {
            return;
        }
        float partial = deltaTracker.getGameTimeDeltaPartialTick(false);
        for (ItemEntity e : this.visible) {
            if (e.isRemoved() || e.level() != mc.level) {
                continue;
            }
            double x = e.xo + (e.getX() - e.xo) * partial;
            double y = e.yo + (e.getY() - e.yo) * partial + 0.75;
            double z = e.zo + (e.getZ() - e.zo) * partial;
            if (!WorldProjector.project(x, y, z, this.proj) || !Double.isFinite(this.proj[0])
                    || !Double.isFinite(this.proj[1]) || this.proj[0] < -8
                    || this.proj[0] > mc.getWindow().getGuiScaledWidth() + 8
                    || this.proj[1] < -8 || this.proj[1] > mc.getWindow().getGuiScaledHeight() + 8) {
                continue;
            }
            ItemStack stack = e.getItem();
            if (stack.isEmpty()) continue;
            String text = stack.getHoverName().getString() + (stack.getCount() > 1 ? " x" + stack.getCount() : "");
            if (this.despawn.get() && e.getAge() >= 0) {
                int left = Math.max(0, (6000 - e.getAge()) / 20);
                text += "  " + left / 60 + ":" + (left % 60 < 10 ? "0" : "") + left % 60;
            }
            int color = 0xFFF4F5FA;
            if (this.rarityColor.get()) {
                Rarity rarity = stack.getRarity();
                ChatFormatting f = rarity.color();
                if (f != null && f.getColor() != null && rarity != Rarity.COMMON) {
                    color = 0xFF000000 | f.getColor();
                }
            }
            int w = ModFont.width(mc.font, text);
            int px = (int) Math.round(this.proj[0]) - w / 2;
            int py = (int) Math.round(this.proj[1]) - 4;
            if (this.background.get()) {
                UiTheme.rrect(g, px - 3, py - 2, w + 6, 12, 3, 0x90101018);
            }
            ModFont.draw(g, mc.font, text, px, py, color, !this.background.get());
        }
    }
}
