package net.developer.chromavisuals.client.mixin;

import net.developer.chromavisuals.client.HudEditor;
import net.minecraft.client.gui.screens.ChatScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** В режиме редактирования HUD колёсико над элементом меняет его размер, а не листает чат. */
@Mixin(ChatScreen.class)
public class HudScaleScrollMixin {

    @Inject(method = "mouseScrolled", at = @At("HEAD"), cancellable = true, require = 0)
    private void chromavisuals$scale(double x, double y, double h, double v, CallbackInfoReturnable<Boolean> cir) {
        if (HudEditor.scroll(v)) {
            cir.setReturnValue(true);
        }
    }
}
