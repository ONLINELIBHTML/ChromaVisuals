package net.developer.chromavisuals.qa.mixin;

import net.minecraft.client.Minecraft;
import net.developer.chromavisuals.qa.SmoothCapture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public class SmoothCaptureMixin {
    @Inject(method="renderFrame",at=@At("HEAD"))
    private void chromaQaPrepare(boolean advanceGameTime,CallbackInfo ci){
        SmoothCapture.before((Minecraft)(Object)this);
    }
    @Inject(method="renderFrame",at=@At("RETURN"))
    private void chromaQaCapture(boolean advanceGameTime,CallbackInfo ci){
        SmoothCapture.after((Minecraft)(Object)this);
    }
}
