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
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Custom Hand: сдвиг/масштаб руки от первого лица. */
@Mixin(ItemInHandRenderer.class)
public class HandRenderMixin {
    @Unique private boolean chromavisuals$posePushed;

    @Inject(method = "renderArmWithItem", at = @At("HEAD"), cancellable = true, require = 0)
    private void chromavisuals$handHead(AbstractClientPlayer player, float partial, float pitch, InteractionHand hand,
                                        float swing, ItemStack stack, float equip, PoseStack pose,
                                        SubmitNodeCollector collector, int light, CallbackInfo ci) {
        chromavisuals$posePushed = false;
        // во время зума рука и предмет не мешают смотреть
        if (ZoomModule.hidesHand()) {
            ci.cancel();
            return;
        }
        CustomHandModule module = CustomHandModule.INSTANCE;
        if (module != null && module.isEnabled() && module.appliesToHand(hand) && !holdsMap(player)) {
            pose.pushPose();
            try {
                module.transform(pose, hand, stack, player, partial);
                chromavisuals$posePushed = true;
            } catch (RuntimeException ex) {
                pose.popPose();
                throw ex;
            }
        }
    }

    /** Свой стиль взмаха: обычную анимацию гасим, вместо неё рисуем свою в transform. */
    @ModifyVariable(method = "renderArmWithItem", at = @At("HEAD"), argsOnly = true, ordinal = 2, require = 0)
    private float chromavisuals$swing(float value, AbstractClientPlayer player, float partial, float pitch,
                                       InteractionHand hand, float swing, ItemStack stack, float equip, PoseStack pose,
                                       SubmitNodeCollector collector, int light) {
        CustomHandModule module = CustomHandModule.INSTANCE;
        return module != null && module.isEnabled() && module.appliesToHand(hand) && module.replacesSwing()
                && !holdsMap(player) ? 0f : value;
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
    private float chromavisuals$equip(float value, AbstractClientPlayer player, float partial, float pitch,
                                       InteractionHand hand, float swing, ItemStack stack, float equip, PoseStack pose,
                                       SubmitNodeCollector collector, int light) {
        CustomHandModule module = CustomHandModule.INSTANCE;
        if (module != null && module.isEnabled() && module.appliesToHand(hand) && module.noCooldownDip()
                && hand == InteractionHand.MAIN_HAND && !stack.isEmpty() && player.getAttackStrengthScale(0f) < 1f
                && !holdsMap(player) && ItemStack.isSameItemSameComponents(stack, player.getMainHandItem())) {
            return 0f;
        }
        return value;
    }

    @Inject(method = "renderArmWithItem", at = @At("RETURN"), require = 0)
    private void chromavisuals$handReturn(AbstractClientPlayer player, float partial, float pitch, InteractionHand hand,
                                          float swing, ItemStack stack, float equip, PoseStack pose,
                                          SubmitNodeCollector collector, int light, CallbackInfo ci) {
        if (chromavisuals$posePushed) {
            chromavisuals$posePushed = false;
            pose.popPose();
        }
    }
}
