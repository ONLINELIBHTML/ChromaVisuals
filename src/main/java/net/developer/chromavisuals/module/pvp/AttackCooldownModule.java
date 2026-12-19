package net.developer.chromavisuals.module.pvp;

import net.developer.chromavisuals.client.HudStyle;

import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ColorSetting;
import net.developer.chromavisuals.api.module.HudDraggable;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Полоса восстановления силы атаки - та же информация, что показывает
 * ванильный индикатор атаки. Данных о противнике не даёт.
 */
public class AttackCooldownModule extends Module implements HudDraggable {

    private static final int BAR_HEIGHT = 5;

    private final NumberSetting x = register(new NumberSetting("X", "Horizontal position", 0, 4000, 1, 250, " px"));
    private final NumberSetting y = register(new NumberSetting("Y", "Vertical position", 0, 4000, 1, 114, " px"));
    private final NumberSetting width = register(new NumberSetting("Width", "Bar width", 20, 200, 1, 60, " px"));
    private final ColorSetting color = register(new ColorSetting("Color", "Color of the filled part", 216, 180, 254, 255).hud());
    private final ColorSetting charging = register(new ColorSetting("Charging Color", "Color of the bar while the hit is still charging", 154, 160, 184, 255));
    private final net.developer.chromavisuals.api.module.BooleanSetting fadeColor = register(new net.developer.chromavisuals.api.module.BooleanSetting(
            "Smooth Color", "Blend from the charging color to the ready color as the hit charges", false));

    public AttackCooldownModule() {
        super("Attack Cooldown", "Attack recharge bar", Category.PVP, false);
        this.x.setVisible(false);
        this.y.setVisible(false);
    }

    @Override
    public void renderHud(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
        Minecraft client = Minecraft.getInstance();

        if (client.player == null || client.options.hideGui || !ModConfig.hudEnabled) {
            return;
        }

        float scale = Math.max(0f, Math.min(1f, client.player.getAttackStrengthScale(0.0f)));

        int px = Math.round(this.x.get());
        int py = Math.round(this.y.get());
        int w = Math.round(this.width.get());

        // Полоска плавно исчезает, когда удар заряжен (как в современных клиентах), и видна при перезарядке
        float alpha = Math.max(0.35f, HudStyle.appear("attack_cooldown", scale < 1.0f));
        HudStyle.bar(graphics, px, py, w, BAR_HEIGHT, scale, barColor(scale), alpha);
    }

    private int barColor(float scale) {
        if (scale >= 1.0f) {
            return this.color.argb();
        }
        if (this.fadeColor.get()) {
            return net.developer.chromavisuals.client.gui.components.UiTheme.lerpColor(this.charging.argb(), this.color.argb(), scale);
        }
        return this.charging.argb();
    }

    @Override
    public String hudLabel() {
        return "Attack Cooldown";
    }

    @Override
    public int hudX() {
        return Math.round(this.x.get()) - 1;
    }

    @Override
    public int hudY() {
        return Math.round(this.y.get()) - 1;
    }

    @Override
    public int hudWidth() {
        return Math.round(this.width.get()) + 2;
    }

    @Override
    public int hudHeight() {
        return BAR_HEIGHT + 2;
    }

    @Override
    public void setHudPosition(int hx, int hy) {
        this.x.set(hx + 1);
        this.y.set(hy + 1);
    }
}
