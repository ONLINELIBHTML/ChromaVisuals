package net.developer.chromavisuals.client.mixin;

import com.mojang.blaze3d.platform.FramerateLimitTracker;
import net.developer.chromavisuals.module.effects.OptimizationModule;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Optimization: ограничение FPS, пока окно игры не в фокусе (игра в фоне не грузит ПК). */
@Mixin(FramerateLimitTracker.class)
public abstract class BackgroundFpsMixin {

    @Inject(method = "getFramerateLimit", at = @At("RETURN"), cancellable = true, require = 0)
    private void chromavisuals$backgroundLimit(CallbackInfoReturnable<Integer> cir) {
        int limit = OptimizationModule.backgroundFpsLimit();
        if (net.developer.chromavisuals.ModConfig.battery) {
            int cap=net.minecraft.client.Minecraft.getInstance().isWindowActive()?30:8;
            limit=limit<=0?cap:Math.min(cap,limit);
        }
        int afk = net.developer.chromavisuals.module.qol.QolPackModules.AfkFpsModule.limit();

        if (afk > 0 && (limit <= 0 || afk < limit)) {
            limit = afk;
        }

        if (limit > 0 && limit < cir.getReturnValueI()) {
            cir.setReturnValue(limit);
        }
    }
}
