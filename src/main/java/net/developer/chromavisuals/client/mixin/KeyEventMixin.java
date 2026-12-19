package net.developer.chromavisuals.client.mixin;

import net.developer.chromavisuals.client.KeybindManager;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.input.KeyEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Запоминает нажатия клавиш, чтобы короткое нажатие между тиками не терялось. */
@Mixin(KeyboardHandler.class)
public abstract class KeyEventMixin {

    @Inject(method = "keyPress", at = @At("HEAD"))
    private void chromavisuals$remember(long window, int action, KeyEvent event, CallbackInfo ci) {
        if (action == 1) {
            KeybindManager.pressed(event.key());
        }
    }
}
