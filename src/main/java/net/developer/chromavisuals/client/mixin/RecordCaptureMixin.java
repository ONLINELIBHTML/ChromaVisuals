package net.developer.chromavisuals.client.mixin;

import net.developer.chromavisuals.media.record.VideoRecorder;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Запись видео: забираем готовый кадр (с интерфейсом) прямо перед выводом на экран. */
@Mixin(Minecraft.class)
public class RecordCaptureMixin {

    @Inject(method = "renderFrame", require = 0,
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/pipeline/RenderTarget;blitToScreen()V"))
    private void chromavisuals$captureFrame(boolean advanceGameTime, CallbackInfo ci) {
        VideoRecorder.onFrame(((Minecraft) (Object) this).getMainRenderTarget());
    }
}
