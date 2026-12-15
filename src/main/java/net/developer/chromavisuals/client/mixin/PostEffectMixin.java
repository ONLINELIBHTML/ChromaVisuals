package net.developer.chromavisuals.client.mixin;

import net.developer.chromavisuals.client.render.PostEffects;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Motion Blur / Bloom: свои пост-эффекты сразу после мира, до интерфейса. */
@Mixin(GameRenderer.class)
public class PostEffectMixin {

    @Inject(method = "render", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/fog/FogRenderer;endFrame()V"))
    private void chromavisuals$post(DeltaTracker deltaTracker, boolean renderLevel, CallbackInfo ci) {
        if (renderLevel) {
            PostEffects.apply((GameRenderer) (Object) this);
        }
    }
}
