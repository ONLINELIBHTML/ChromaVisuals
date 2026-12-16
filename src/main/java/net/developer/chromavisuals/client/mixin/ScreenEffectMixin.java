package net.developer.chromavisuals.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.developer.chromavisuals.module.visuals.OverlayTweaksModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ScreenEffectRenderer.class)
public abstract class ScreenEffectMixin {

    @Inject(method = "renderFire", at = @At("HEAD"), cancellable = true)
    private static void chromavisuals$fireHead(PoseStack poseStack, MultiBufferSource bufferSource, TextureAtlasSprite sprite, CallbackInfo ci) {
        if (OverlayTweaksModule.hideFire()) {
            ci.cancel();
            return;
        }
        poseStack.pushPose();
        poseStack.translate(0f, -OverlayTweaksModule.fireOffset(), 0f);
    }

    @Inject(method = "renderFire", at = @At("TAIL"))
    private static void chromavisuals$fireTail(PoseStack poseStack, MultiBufferSource bufferSource, TextureAtlasSprite sprite, CallbackInfo ci) {
        poseStack.popPose();
    }

    @Inject(method = "renderWater", at = @At("HEAD"), cancellable = true)
    private static void chromavisuals$water(Minecraft minecraft, PoseStack poseStack, MultiBufferSource bufferSource, CallbackInfo ci) {
        if (OverlayTweaksModule.hideWater()) {
            ci.cancel();
        }
    }

    @Inject(method = "renderItemActivationAnimation", at = @At("HEAD"), cancellable = true)
    private void chromavisuals$totemHead(PoseStack poseStack, float partialTicks, SubmitNodeCollector collector, CallbackInfo ci) {
        float s = OverlayTweaksModule.totemScale();
        if (s <= 0.01f) {
            ci.cancel();
            return;
        }
        poseStack.pushPose();
        poseStack.scale(s, s, 1f);
    }

    @Inject(method = "renderItemActivationAnimation", at = @At("TAIL"))
    private void chromavisuals$totemTail(PoseStack poseStack, float partialTicks, SubmitNodeCollector collector, CallbackInfo ci) {
        poseStack.popPose();
    }
}
