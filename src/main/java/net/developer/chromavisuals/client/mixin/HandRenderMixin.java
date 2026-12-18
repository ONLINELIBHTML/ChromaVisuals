package net.developer.chromavisuals.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.developer.chromavisuals.module.overview.ZoomModule;
import net.developer.chromavisuals.module.visuals.CustomHandModule;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Custom Hand: сдвиг/масштаб руки от первого лица. */
@Mixin(ItemInHandRenderer.class)
public class HandRenderMixin {

    @Inject(method = "renderArmWithItem", at = @At("HEAD"), cancellable = true, require = 0)
    private void chromavisuals$handHead(AbstractClientPlayer player, float partial, float pitch, InteractionHand hand,
                                        float swing, ItemStack stack, float equip, PoseStack pose,
                                        SubmitNodeCollector collector, int light, CallbackInfo ci) {
        // во время зума рука и предмет не мешают смотреть
        if (ZoomModule.hidesHand()) {
            ci.cancel();
            return;
        }
        pose.pushPose();
        CustomHandModule module = CustomHandModule.INSTANCE;
        if (module != null && module.isEnabled() && !holdsMap(player)) {
            module.transform(pose, hand, stack, player, partial);
        }
    }

    /** Свой стиль взмаха: обычную анимацию гасим, вместо неё рисуем свою в transform. */
    @ModifyVariable(method = "renderArmWithItem", at = @At("HEAD"), argsOnly = true, ordinal = 2, require = 0)
    private float chromavisuals$swing(float swing) {
        CustomHandModule module = CustomHandModule.INSTANCE;
        var player = net.minecraft.client.Minecraft.getInstance().player;
        return module != null && module.isEnabled() && module.replacesSwing() && !holdsMap(player) ? 0f : swing;
    }

    /**
     * Карту игра рисует сама вместе с обеими руками и своими поворотами. Наши сдвиги и
     * взмахи её ломают (руки разъезжаются, карта крутится), поэтому с картой руку не трогаем.
     */
    private static boolean holdsMap(net.minecraft.world.entity.player.Player player) {
        return player != null && (player.getMainHandItem().has(net.minecraft.core.component.DataComponents.MAP_ID)
                || player.getOffhandItem().has(net.minecraft.core.component.DataComponents.MAP_ID));
    }

    /** No Cooldown Dip: предмет не опускается после удара (смена предмета анимируется как обычно). */
    @ModifyVariable(method = "renderArmWithItem", at = @At("HEAD"), argsOnly = true, ordinal = 3, require = 0)
    private float chromavisuals$equip(float equip) {
        CustomHandModule module = CustomHandModule.INSTANCE;
        var player = net.minecraft.client.Minecraft.getInstance().player;
        if (module != null && module.isEnabled() && module.noCooldownDip() && player != null && player.getAttackStrengthScale(0f) < 1f
                && !holdsMap(player)) {
            return 0f;
        }
        return equip;
    }

    @Inject(method = "renderArmWithItem", at = @At("RETURN"), require = 0)
    private void chromavisuals$handReturn(AbstractClientPlayer player, float partial, float pitch, InteractionHand hand,
                                          float swing, ItemStack stack, float equip, PoseStack pose,
                                          SubmitNodeCollector collector, int light, CallbackInfo ci) {
        pose.popPose();
    }
}
