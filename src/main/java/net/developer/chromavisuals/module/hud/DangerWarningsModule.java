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
import net.minecraft.core.BlockPos;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Items;

/**
 * Крупные предупреждения под прицелом: падение насмерть, кончается воздух, горите,
 * мало здоровья без тотема в левой руке.
 */
public class DangerWarningsModule extends Module {

    private final BooleanSetting fall = register(new BooleanSetting("Deadly Fall", "Warn when the fall will kill you (or almost)", true));
    private final BooleanSetting air = register(new BooleanSetting("Low Air", "Warn when you are about to drown", true));
    private final BooleanSetting fire = register(new BooleanSetting("Burning", "Warn while you burn without fire resistance", true));
    private final BooleanSetting totem = register(new BooleanSetting("No Totem", "Warn at low health when there is no totem in your off hand but you carry one", true));

    public DangerWarningsModule() {
        super("Danger Warnings", "Big warnings for a deadly fall, drowning, burning and a missing totem", Category.HUD, false);
    }

    private String warning(LocalPlayer p) {
        if (this.fall.get() && !p.onGround() && !p.isFallFlying() && !p.getAbilities().flying && p.getDeltaMovement().y < -0.5
                && !p.hasEffect(MobEffects.SLOW_FALLING) && !p.isInWater()) {
            // Сколько ещё лететь до земли под ногами
            int ground = p.getBlockY();
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(p.getBlockX(), ground, p.getBlockZ());
            while (ground > p.level().getMinY() && p.level().getBlockState(pos).getCollisionShape(p.level(), pos).isEmpty()
                    && p.level().getFluidState(pos).isEmpty()) {
                pos.setY(--ground);
            }
            boolean water = !p.level().getFluidState(pos).isEmpty();
            double total = p.fallDistance + (p.getY() - (ground + 1));
            float damage = (float) Math.max(0, total - 3 - p.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.SAFE_FALL_DISTANCE) + 3);
            if (!water && damage >= p.getHealth() + p.getAbsorptionAmount() - 1) {
                return "DEADLY FALL!";
            }
        }
        if (this.air.get() && p.isUnderWater() && p.getAirSupply() < p.getMaxAirSupply() * 0.25f
                && !p.hasEffect(MobEffects.WATER_BREATHING)) {
            return "LOW AIR!";
        }
        if (this.fire.get() && p.isOnFire() && !p.hasEffect(MobEffects.FIRE_RESISTANCE)) {
            return "YOU ARE BURNING!";
        }
        if (this.totem.get() && p.getHealth() <= 6 && !p.getItemBySlot(EquipmentSlot.OFFHAND).is(Items.TOTEM_OF_UNDYING)
                && p.getInventory().contains(new net.minecraft.world.item.ItemStack(Items.TOTEM_OF_UNDYING))) {
            return "TOTEM NOT IN HAND!";
        }
        return null;
    }

    @Override
    public void renderHud(GuiGraphicsExtractor g, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || p.isCreative() || p.isSpectator() || mc.options.hideGui || !ModConfig.hudEnabled) {
            return;
        }
        String text = this.warning(p);
        if (text == null) {
            return;
        }
        float pulse = 0.65f + 0.35f * (float) Math.sin(System.currentTimeMillis() / 120.0);
        int cx = mc.getWindow().getGuiScaledWidth() / 2;
        int cy = mc.getWindow().getGuiScaledHeight() / 2;
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate(cx, cy - 34);
        pose.scale(1.6f, 1.6f);
        int w = ModFont.widthBold(mc.font, text);
        ModFont.drawBold(g, mc.font, text, -w / 2 + 1, 1, UiTheme.withAlpha(0xFF000000, 0.7f), false);
        ModFont.drawBold(g, mc.font, text, -w / 2, 0, UiTheme.withAlpha(0xFFFF4A4A, pulse), false);
        pose.popMatrix();
    }
}
