package net.developer.chromavisuals.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.developer.chromavisuals.module.visuals.HandShaderModule;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Hand Shader: предмет в руке от первого лица получает переливающийся блеск своего цвета. */
@Mixin(ItemInHandRenderer.class)
public abstract class HandShaderMixin {

    @Redirect(method = "renderItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/item/ItemStackRenderState;submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;III)V"),
            require = 0)
    private void chromavisuals$shine(ItemStackRenderState state, PoseStack pose, SubmitNodeCollector collector, int light, int overlay, int outline) {
        if (HandShaderModule.active()) {
            ItemStackRenderStateAccessor acc = (ItemStackRenderStateAccessor) state;
            ItemStackRenderState.LayerRenderState[] layers = acc.chromavisuals$layers();
            for (int i = 0; i < acc.chromavisuals$activeLayerCount() && i < layers.length; i++) {
                layers[i].setFoilType(ItemStackRenderState.FoilType.STANDARD);
            }
            HandShaderModule.updateGlint();
            float[] glow = HandShaderModule.glow();
            if (glow != null) {
                net.developer.chromavisuals.client.render.HandGlow.submit(state, pose, collector,
                        HandShaderModule.glowColor(), glow[0], (int) glow[1]);
            }
            if (HandShaderModule.solid()) {
                state.submit(pose, collector, light, overlay, outline);
            }
        }
        state.submit(pose, collector, light, overlay, outline);
    }
}
