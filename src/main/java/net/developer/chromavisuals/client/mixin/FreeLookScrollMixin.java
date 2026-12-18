package net.developer.chromavisuals.client.mixin;

import net.developer.chromavisuals.module.overview.FreeLookModule;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Free Look: колёсико мыши приближает и отдаляет камеру вместо смены слота. */
@Mixin(MouseHandler.class)
public abstract class FreeLookScrollMixin {

    @Inject(method = "onScroll", at = @At("HEAD"), cancellable = true, require = 0)
    private void chromavisuals$freeLookZoom(long window, double x, double y, CallbackInfo ci) {
        if (net.developer.chromavisuals.module.overview.ZoomModule.onScroll(y) || FreeLookModule.onScroll(y)) {
            ci.cancel();
        }
    }
}
