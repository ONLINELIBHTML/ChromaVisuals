package net.developer.chromavisuals.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.developer.chromavisuals.client.render.HandGlow;
import net.developer.chromavisuals.module.visuals.HandShaderModule;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Hand Shader: transient foil on the submitted held item, never a persistent mutation of its render state. */
@Mixin(ItemInHandRenderer.class)
public abstract class HandShaderMixin {
    @Unique private static final Logger chromavisuals$shaderLog=LoggerFactory.getLogger("ChromaVisuals/HandGlow");
    @Unique private int[] chromavisuals$changedFoil=new int[8];
    @Unique private long chromavisuals$lastWarning;

    @WrapOperation(method = "renderItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/item/ItemStackRenderState;submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;III)V"),
            require = 0)
    private void chromavisuals$shine(ItemStackRenderState state, PoseStack pose, SubmitNodeCollector collector, int light, int overlay, int outline, Operation<Void> original) {
        if (!HandShaderModule.active()) {
            original.call(state,pose,collector,light,overlay,outline);
            return;
        }
        HandShaderModule.updateGlint();

        float[] glow=HandShaderModule.glow();
        if (glow!=null) {
            try {
                HandGlow.submit(state,pose,collector,HandShaderModule.glowColor(),glow[0],(int)glow[1]);
            } catch (RuntimeException e) {
                // A custom sprite/model should not prevent its normal held-item submission.
                long now=System.nanoTime();
                if (chromavisuals$lastWarning==0 || now-chromavisuals$lastWarning>10_000_000_000L) {
                    chromavisuals$lastWarning=now;
                    chromavisuals$shaderLog.warn("Hand Glow skipped unsupported geometry",e);
                }
            }
        }

        ItemStackRenderStateAccessor acc=(ItemStackRenderStateAccessor)state;
        ItemStackRenderState.LayerRenderState[] layers=acc.chromavisuals$layers();
        int n=Math.min(acc.chromavisuals$activeLayerCount(),layers.length);
        if (chromavisuals$changedFoil.length<n) chromavisuals$changedFoil=new int[n];
        int changed=0;
        try {
            for (int i=0;i<n;i++) {
                if (layers[i]!=null && ((LayerRenderStateAccessor)layers[i]).chromavisuals$foilType()==ItemStackRenderState.FoilType.NONE) {
                    chromavisuals$changedFoil[changed++]=i;
                    layers[i].setFoilType(ItemStackRenderState.FoilType.STANDARD);
                }
            }
            // Solid and Shine both submit the original model exactly once. Solid intensity comes from the texture.
            original.call(state,pose,collector,light,overlay,outline);
        } finally {
            for (int i=0;i<changed;i++) layers[chromavisuals$changedFoil[i]].setFoilType(ItemStackRenderState.FoilType.NONE);
        }
    }
}
