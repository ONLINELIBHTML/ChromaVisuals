package net.developer.chromavisuals.client.mixin;

import net.developer.chromavisuals.module.overview.StreamerModeModule;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.CommandSuggestions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Streamer Mode: подсказки команд (имена домов, координаты) не показываются. */
@Mixin(CommandSuggestions.class)
public abstract class StreamerSuggestionsMixin {

    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true, require = 0)
    private void chromavisuals$hide(GuiGraphicsExtractor g, int mouseX, int mouseY, CallbackInfo ci) {
        if (StreamerModeModule.hideCommands()) {
            ci.cancel();
        }
    }
}
