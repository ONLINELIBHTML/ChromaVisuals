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

    private final NumberSetting size = register(new NumberSetting("Size", "Size of the timer text", 1, 4, 0.1f, 2, "x"));
    private final net.developer.chromavisuals.api.module.BooleanSetting grow = register(new net.developer.chromavisuals.api.module.BooleanSetting(
            "Bigger Up Close", "The timer grows when you stand near the TNT", true));

    private final List<PrimedTnt> visible = new ArrayList<>();
    private final double[] proj = new double[3];

    public TntTimerModule() {
        super("TNT Timer", "Countdown above lit TNT", Category.VISUALS, false);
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
            if (e instanceof PrimedTnt tnt && e.distanceToSqr(mc.player) <= r * r && net.developer.chromavisuals.client.LegitVisibility.canSee(e)) {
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
        if (mc.player == null || mc.level == null || this.visible.isEmpty() || mc.options.hideGui || !ModConfig.hudEnabled || !WorldProjector.begin(mc)) {
            return;
        }
        float partial = deltaTracker.getGameTimeDeltaPartialTick(false);
        for (PrimedTnt e : this.visible) {
            if (e.isRemoved() || e.level() != mc.level) {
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
            float scale = this.size.get();
            if (this.grow.get()) {
                double dist = Math.sqrt(e.distanceToSqr(mc.player));
                scale *= (float) Math.max(1.0, Math.min(1.6, 6.0 / Math.max(1.0, dist)));
            }
            int w = ModFont.width(mc.font, text);
            var pose = g.pose();
            pose.pushMatrix();
            try {
                pose.translate((float) this.proj[0], (float) this.proj[1]);
                pose.scale(scale, scale);
                UiTheme.rrect(g, -w / 2 - 3, -6, w + 6, 12, 3, 0x90101018);
                ModFont.draw(g, mc.font, text, -w / 2, -4, color, false);
            } finally {
                pose.popMatrix();
            }
        }
    }
}
