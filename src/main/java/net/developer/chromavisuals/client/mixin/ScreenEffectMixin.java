package net.developer.chromavisuals.client.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.developer.chromavisuals.module.visuals.OverlayTweaksModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(ScreenEffectRenderer.class)
public abstract class ScreenEffectMixin {

    @WrapMethod(method = "renderFire")
    private static void chromavisuals$fire(PoseStack pose, MultiBufferSource buffers, TextureAtlasSprite sprite, Operation<Void> original) {
        if (OverlayTweaksModule.hideFire()) return;
        float offset=OverlayTweaksModule.fireOffset();
        if (offset==0f) { original.call(pose,buffers,sprite); return; }
        pose.pushPose();
        try {
            pose.translate(0f,-offset,0f);
            original.call(pose,buffers,sprite);
        } finally {
            pose.popPose();
        }
    }

    @WrapMethod(method = "renderWater")
    private static void chromavisuals$water(Minecraft minecraft, PoseStack pose, MultiBufferSource buffers, Operation<Void> original) {
        if (!OverlayTweaksModule.hideWater()) original.call(minecraft,pose,buffers);
    }

    @WrapMethod(method = "renderItemActivationAnimation")
    private void chromavisuals$totem(PoseStack pose, float partialTicks, SubmitNodeCollector collector, Operation<Void> original) {
        float scale=OverlayTweaksModule.totemScale();
        if (scale<=0.01f) return;
        if (scale==1f) { original.call(pose,partialTicks,collector); return; }
        pose.pushPose();
        try {
            pose.scale(scale,scale,1f);
            original.call(pose,partialTicks,collector);
        } finally {
            pose.popPose();
        }
    }
}
