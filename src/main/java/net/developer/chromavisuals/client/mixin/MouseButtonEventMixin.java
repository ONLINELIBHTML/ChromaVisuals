package net.developer.chromavisuals.client.mixin;

import net.developer.chromavisuals.client.KeybindManager;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** То же для кнопок мыши (коды 1000 + номер кнопки). */
@Mixin(MouseHandler.class)
public abstract class MouseButtonEventMixin {

    @Inject(method = "onButton", at = @At("HEAD"))
    private void chromavisuals$remember(long window, MouseButtonInfo info, int action, CallbackInfo ci) {
        if (action == 1) {
            KeybindManager.pressed(1000 + info.button());
        }
    }
}
