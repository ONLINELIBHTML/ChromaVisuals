package net.developer.chromavisuals.client.mixin;

import net.developer.chromavisuals.module.overview.ThirdPersonModule;
import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(Camera.class)
public abstract class CameraDistanceMixin {

    @ModifyVariable(method = "getMaxZoom", at = @At("HEAD"), argsOnly = true)
    private float chromavisuals$distance(float cameraDist) {
        return ThirdPersonModule.adjust(cameraDist);
    }
}
