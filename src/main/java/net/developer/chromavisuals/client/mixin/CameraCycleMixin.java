package net.developer.chromavisuals.client.mixin;

import net.developer.chromavisuals.module.qol.QolPackModules;
import net.minecraft.client.CameraType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Skip Front View: F5 не переключает на вид спереди. */
@Mixin(CameraType.class)
public abstract class CameraCycleMixin {

    @Inject(method = "cycle", at = @At("RETURN"), cancellable = true, require = 0)
    private void chromavisuals$skipFront(CallbackInfoReturnable<CameraType> cir) {
        if (cir.getReturnValue() == CameraType.THIRD_PERSON_FRONT && QolPackModules.SkipFrontViewModule.active()) {
            cir.setReturnValue(CameraType.FIRST_PERSON);
        }
    }
}
