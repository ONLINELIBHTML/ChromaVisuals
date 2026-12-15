package net.developer.chromavisuals.client.mixin;

import net.developer.chromavisuals.module.visuals.CustomSkyModule;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.client.renderer.state.level.SkyRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Custom Sky: подменяет цвета неба и заката после того, как их посчитала игра. */
@Mixin(SkyRenderer.class)
public class SkyRenderMixin {

    @Inject(method = "extractRenderState", at = @At("TAIL"), require = 0)
    private void chromavisuals$sky(ClientLevel level, float partial, Camera camera, SkyRenderState state, CallbackInfo ci) {
        CustomSkyModule module = CustomSkyModule.INSTANCE;
        if (module != null) {
            module.adjust(state);
        }
    }
}
