package net.developer.chromavisuals.qa.performance.mixin;
import net.developer.chromavisuals.qa.performance.PerfInputs;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
public class SyntheticFpsMixin {
    @Inject(method="getFps",at=@At("RETURN"),cancellable=true)
    private void injectFps(CallbackInfoReturnable<Integer> ci) {
        if (PerfInputs.FPS >= 0) ci.setReturnValue(PerfInputs.FPS);
    }
}
