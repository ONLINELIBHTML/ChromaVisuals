package net.developer.chromavisuals.client.mixin;

import net.developer.chromavisuals.module.overview.ZoomModule;
import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Zoom: делим угол обзора камеры на множитель зума. */
@Mixin(Camera.class)
public abstract class ZoomFovMixin {

    @Inject(method = "calculateFov", at = @At("RETURN"), cancellable = true, require = 0)
    private void chromavisuals$zoom(float partial, CallbackInfoReturnable<Float> cir) {
        cir.setReturnValue(net.developer.chromavisuals.module.visuals.DirectorModule.lens(ZoomModule.modifyFov(cir.getReturnValueF())));
    }
}
