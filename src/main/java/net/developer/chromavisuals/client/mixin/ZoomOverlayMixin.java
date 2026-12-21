package net.developer.chromavisuals.client.mixin;

import net.developer.chromavisuals.module.overview.ZoomModule;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Рамка зума рисуется первой, под прицелом и хотбаром, и даже когда интерфейс скрыт (F1, "Hide HUD"). */
@Mixin(Gui.class)
public abstract class ZoomOverlayMixin {

    @Inject(method = "extractRenderState", at = @At("HEAD"), require = 0)
    private void chromavisuals$zoomOverlay(GuiGraphicsExtractor g, DeltaTracker delta, CallbackInfo ci) {
        ZoomModule.renderOverlay(g, Minecraft.getInstance());
    }
}
