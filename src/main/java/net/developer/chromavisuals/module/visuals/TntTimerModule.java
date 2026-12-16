package net.developer.chromavisuals.module.visuals;

import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.client.ModFont;
import net.developer.chromavisuals.client.WorldProjector;
import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.PrimedTnt;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Сколько секунд до взрыва над подожжённым динамитом. */
public class TntTimerModule extends Module {

    private final NumberSetting range = register(new NumberSetting("Range", "Show timers only this close", 4, 48, 1, 24, " bl."));

    private final List<PrimedTnt> visible = new ArrayList<>();
    private final double[] proj = new double[3];

    public TntTimerModule() {
        super("TNT Timer", "Seconds until explosion above lit TNT", Category.VISUALS, false);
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
            if (e instanceof PrimedTnt tnt && e.distanceToSqr(mc.player) <= r * r && mc.player.hasLineOfSight(e)) {
                this.visible.add(tnt);
                if (this.visible.size() >= 32) {
                    break;
                }
            }
        }
    }

    @Override
    public void renderHud(GuiGraphicsExtractor g, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        if (this.visible.isEmpty() || mc.options.hideGui || !ModConfig.hudEnabled || !WorldProjector.begin(mc)) {
            return;
        }
        float partial = deltaTracker.getGameTimeDeltaPartialTick(false);
        for (PrimedTnt e : this.visible) {
            if (e.isRemoved()) {
                continue;
            }
            double x = e.xo + (e.getX() - e.xo) * partial;
            double y = e.yo + (e.getY() - e.yo) * partial + 1.4;
            double z = e.zo + (e.getZ() - e.zo) * partial;
            if (!WorldProjector.project(x, y, z, this.proj)) {
                continue;
            }
            float seconds = Math.max(0, e.getFuse() - partial) / 20f;
            String text = String.format(Locale.ROOT, "%.1fs", seconds);
            float k = Math.min(1f, seconds / 4f);
            int color = UiTheme.lerpColor(0xFFFF4040, 0xFF60E070, k);
            int w = ModFont.width(mc.font, text);
            int px = (int) Math.round(this.proj[0]) - w / 2;
            int py = (int) Math.round(this.proj[1]) - 4;
            UiTheme.rrect(g, px - 3, py - 2, w + 6, 12, 3, 0x90101018);
            ModFont.draw(g, mc.font, text, px, py, color, false);
        }
    }
}
