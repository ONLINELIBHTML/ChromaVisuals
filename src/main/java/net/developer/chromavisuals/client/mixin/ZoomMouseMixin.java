package net.developer.chromavisuals.client.mixin;

import net.developer.chromavisuals.module.overview.ZoomModule;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Zoom: при приближении мышь поворачивает камеру медленнее (настраивается в функции). */
@Mixin(MouseHandler.class)
public abstract class ZoomMouseMixin {

    @ModifyArg(method = "turnPlayer", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;turn(DD)V"), index = 0, require = 0)
    private double chromavisuals$zoomYaw(double dx) {
        return dx * ZoomModule.mouseFactor();
    }

    @ModifyArg(method = "turnPlayer", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;turn(DD)V"), index = 1, require = 0)
    private double chromavisuals$zoomPitch(double dy) {
        return dy * ZoomModule.mouseFactor();
    }
}
