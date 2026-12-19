package net.developer.chromavisuals.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.developer.chromavisuals.client.render.ChromaCapeLayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.CapeLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Пока включён плащ ChromaVisuals, обычный плащ на вас не рисуется (иначе их два). */
@Mixin(CapeLayer.class)
public abstract class ChromaCapeHideMixin {

    @Inject(method = "submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/client/renderer/entity/state/AvatarRenderState;FF)V",
            at = @At("HEAD"), cancellable = true, require = 0)
    private void chromavisuals$hideVanillaCape(PoseStack pose, SubmitNodeCollector collector, int light, AvatarRenderState state,
                                               float yRot, float xRot, CallbackInfo ci) {
        if (ChromaCapeLayer.drawsFor(state)) {
            ci.cancel();
        }
    }
}
