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
        if (module != null && module.isEnabled()) {
            module.transform(pose, hand, stack, player, partial);
        }
    }

    /** Свой стиль взмаха: обычную анимацию гасим, вместо неё рисуем свою в transform. */
    @ModifyVariable(method = "renderArmWithItem", at = @At("HEAD"), argsOnly = true, ordinal = 2, require = 0)
    private float chromavisuals$swing(float swing) {
        CustomHandModule module = CustomHandModule.INSTANCE;
        return module != null && module.isEnabled() && module.replacesSwing() ? 0f : swing;
    }

    @Inject(method = "renderArmWithItem", at = @At("RETURN"), require = 0)
    private void chromavisuals$handReturn(AbstractClientPlayer player, float partial, float pitch, InteractionHand hand,
                                          float swing, ItemStack stack, float equip, PoseStack pose,
                                          SubmitNodeCollector collector, int light, CallbackInfo ci) {
        pose.popPose();
    }
}
