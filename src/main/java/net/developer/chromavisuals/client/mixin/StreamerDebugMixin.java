package net.developer.chromavisuals.client.mixin;

import net.developer.chromavisuals.module.overview.StreamerModeModule;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.DebugScreenOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Streamer Mode: экран F3 не рисуется, чтобы на стриме не было видно координат. */
@Mixin(DebugScreenOverlay.class)
public abstract class StreamerDebugMixin {

    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true, require = 0)
    private void chromavisuals$hideDebug(GuiGraphicsExtractor g, CallbackInfo ci) {
        if (StreamerModeModule.blockDebug()) {
            ci.cancel();
        }
    }
}
