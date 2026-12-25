package net.developer.chromavisuals.module.visuals;

import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.api.module.BooleanSetting;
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
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Полоска здоровья над мобами. Только для тех, кого вы и так видите:
 * за стенами и невидимые существа полоску не получают.
 */
public class MobHealthBarsModule extends Module {

    private final NumberSetting range = register(new NumberSetting("Range", "Show bars only this close", 4, 48, 1, 16, " bl."));
    private final BooleanSetting players = register(new BooleanSetting("Players", "Also show bars over players", false));
    private final BooleanSetting onlyDamaged = register(new BooleanSetting("Only Damaged", "Hide the bar while the mob has full health", true));
    private final BooleanSetting numbers = register(new BooleanSetting("Numbers", "Show health as a number next to the bar", true));
    private final net.developer.chromavisuals.api.module.ModeSetting style = register(new net.developer.chromavisuals.api.module.ModeSetting(
            "Style", "Bar, hearts like in vanilla, or both", new String[]{"Bar", "Hearts", "Both"}, 2));
    private final NumberSetting size = register(new NumberSetting("Size", "Bar size", 0.5f, 2f, 0.1f, 1f, "x"));
    private final NumberSetting heartSize = register(new NumberSetting("Heart Size", "Size of the hearts row", 0.5f, 3f, 0.1f, 1.3f, "x"));

    private final List<LivingEntity> visible = new ArrayList<>();
    private final double[] proj = new double[3];

    public MobHealthBarsModule() {
        super("Mob Health Bars", "Health bars above mobs", Category.VISUALS, false);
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
            if (!(e instanceof LivingEntity living) || e == mc.player || e instanceof ArmorStand || e.isInvisible()
                    || !living.isAlive() || (e instanceof Player && !this.players.get())
                    || e.distanceToSqr(mc.player) > r * r) {
                continue;
            }
            if (this.onlyDamaged.get() && living.getHealth() >= living.getMaxHealth()) {
                continue;
            }
            if (!net.developer.chromavisuals.client.LegitVisibility.canSee(e)) {
                continue;
            }
            this.visible.add(living);
        }
    }

    @Override
    public void renderHud(GuiGraphicsExtractor g, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || this.visible.isEmpty() || mc.options.hideGui || !ModConfig.hudEnabled || !WorldProjector.begin(mc)) {
            return;
        }
        float partial = deltaTracker.getGameTimeDeltaPartialTick(false);
        for (LivingEntity e : this.visible) {
            if (e.isRemoved() || e.level() != mc.level || !e.isAlive() || e.isInvisibleTo(mc.player)) {
                continue;
            }
            double x = e.xo + (e.getX() - e.xo) * partial;
            double y = e.yo + (e.getY() - e.yo) * partial + e.getBbHeight() + 0.35;
            double z = e.zo + (e.getZ() - e.zo) * partial;
            if (!WorldProjector.project(x, y, z, this.proj)) {
                continue;
            }
            float scale = (float) Math.max(0.5, Math.min(1.4, WorldProjector.pixelsPerBlock(this.proj[2]) / 45.0)) * this.size.get();
            int w = Math.round(30 * scale);
            int h = Math.max(2, Math.round(3 * scale));
            int px = (int) Math.round(this.proj[0]) - w / 2;
            int py = (int) Math.round(this.proj[1]);
            float max = Math.max(1f, e.getMaxHealth());
            float frac = Math.max(0f, Math.min(1f, e.getHealth() / max));
            int color = frac > 0.5f ? UiTheme.lerpColor(0xFFF2D14A, 0xFF5BDA6A, (frac - 0.5f) * 2f)
                    : UiTheme.lerpColor(0xFFE5484D, 0xFFF2D14A, frac * 2f);
            float absorb = e.getAbsorptionAmount();
            if (this.style.index() != 0) {
                float hs = scale * 0.8f * this.heartSize.get();
                int hw = Math.round(net.developer.chromavisuals.client.HeartRow.width(max, absorb) * hs);
                int hy = this.style.index() == 2 ? py - Math.round(10 * hs) : py;
                net.developer.chromavisuals.client.HeartRow.draw(g, px + w / 2 - hw / 2, hy, e.getHealth(), max, absorb, hs, 1f);
                if (this.style.index() == 1) {
                    if (this.numbers.get()) {
                        String text = String.format(Locale.ROOT, e.getHealth() % 1 == 0 ? "%.0f" : "%.1f", e.getHealth());
                        ModFont.draw(g, mc.font, text, px + w / 2 + hw / 2 + 3, py, 0xFFF4F5FA, true);
                    }
                    continue;
                }
            }
            UiTheme.fill(g, px - 1, py - 1, px + w + 1, py + h + 1, 0xB0101018);
            UiTheme.fill(g, px, py, px + Math.round(w * frac), py + h, color);
            if (absorb > 0) {
                int aw = Math.round(w * Math.min(1f, absorb / max));
                UiTheme.fill(g, px, py, px + aw, py + Math.max(1, h / 2), 0xFFF5C542);
            }
            if (this.numbers.get()) {
                String text = String.format(Locale.ROOT, e.getHealth() % 1 == 0 ? "%.0f" : "%.1f", e.getHealth());
                ModFont.draw(g, mc.font, text, px + w + 3, py + h / 2 - 4, 0xFFF4F5FA, true);
            }
        }
    }
}
