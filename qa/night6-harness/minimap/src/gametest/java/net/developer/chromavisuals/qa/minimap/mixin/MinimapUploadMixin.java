package net.developer.chromavisuals.qa.minimap.mixin;

import net.developer.chromavisuals.module.world.MinimapFunctional;

import net.minecraft.client.renderer.texture.DynamicTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(DynamicTexture.class)
public class MinimapUploadMixin {
    @Inject(method = "upload", at = @At("HEAD"))
    private void captureMinimapUpload(CallbackInfo ci) {
        if ((Object)this == MinimapFunctional.target) MinimapFunctional.uploads++;
    }
}
