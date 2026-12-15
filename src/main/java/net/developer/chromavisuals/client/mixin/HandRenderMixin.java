package net.developer.chromavisuals.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.developer.chromavisuals.module.visuals.CustomHandModule;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Custom Hand: сдвиг/масштаб руки от первого лица. */
@Mixin(ItemInHandRenderer.class)
public class HandRenderMixin {

    @Inject(method = "renderArmWithItem", at = @At("HEAD"), require = 0)
    private void chromavisuals$handHead(AbstractClientPlayer player, float partial, float pitch, InteractionHand hand,
                                        float swing, ItemStack stack, float equip, PoseStack pose,
                                        SubmitNodeCollector collector, int light, CallbackInfo ci) {
        pose.pushPose();
        CustomHandModule module = CustomHandModule.INSTANCE;
        if (module != null && module.isEnabled()) {
            module.transform(pose, hand, stack);
        }
    }

    @Inject(method = "renderArmWithItem", at = @At("RETURN"), require = 0)
    private void chromavisuals$handReturn(AbstractClientPlayer player, float partial, float pitch, InteractionHand hand,
                                          float swing, ItemStack stack, float equip, PoseStack pose,
                                          SubmitNodeCollector collector, int light, CallbackInfo ci) {
        pose.popPose();
    }
}
