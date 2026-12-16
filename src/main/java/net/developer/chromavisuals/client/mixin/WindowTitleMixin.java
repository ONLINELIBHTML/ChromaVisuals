package net.developer.chromavisuals.client.mixin;

import net.developer.chromavisuals.module.overview.WindowTitleModule;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
public abstract class WindowTitleMixin {

    @Inject(method = "createTitle", at = @At("RETURN"), cancellable = true)
    private void chromavisuals$title(CallbackInfoReturnable<String> cir) {
        String custom = WindowTitleModule.title();
        if (custom != null && !custom.isBlank()) {
            cir.setReturnValue(custom);
        }
    }
}
