package net.developer.chromavisuals.client.mixin;

import net.developer.chromavisuals.client.render.WorldFx;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Shaders Lite / дымка: берём матрицу проекции мира и вставляем свой проход между миром и рукой. */
@Mixin(GameRenderer.class)
public class WorldFxMixin {

    @Inject(method = "renderLevel", at = @At("HEAD"), require = 0)
    private void chromavisuals$beginFxFrame(CallbackInfo ci) {
        WorldFx.beginFrame();
    }

    @ModifyArg(method = "renderLevel", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/ProjectionMatrixBuffer;getBuffer(Lorg/joml/Matrix4f;)Lcom/mojang/blaze3d/buffers/GpuBufferSlice;"))
    private Matrix4f chromavisuals$projection(Matrix4f matrix) {
        WorldFx.captureProjection(matrix);
        return matrix;
    }

    @Inject(method = "renderLevel", require = 0, at = @At(value = "INVOKE", ordinal = 0,
            target = "Lcom/mojang/blaze3d/systems/CommandEncoder;clearDepthTexture(Lcom/mojang/blaze3d/textures/GpuTexture;D)V"))
    private void chromavisuals$worldFx(CallbackInfo ci) {
        WorldFx.applyWorld();
    }
}
