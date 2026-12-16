package net.developer.chromavisuals.client.mixin;

import net.developer.chromavisuals.module.visuals.WeatherChangerModule;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Level.class)
public abstract class WeatherMixin {

    @Inject(method = "getRainLevel", at = @At("HEAD"), cancellable = true)
    private void chromavisuals$rain(float a, CallbackInfoReturnable<Float> cir) {
        if ((Object) this instanceof ClientLevel) {
            float v = WeatherChangerModule.rain();
            if (v >= 0f) {
                cir.setReturnValue(v);
            }
        }
    }

    @Inject(method = "getThunderLevel", at = @At("HEAD"), cancellable = true)
    private void chromavisuals$thunder(float a, CallbackInfoReturnable<Float> cir) {
        if ((Object) this instanceof ClientLevel) {
            float v = WeatherChangerModule.thunder();
            if (v >= 0f) {
                cir.setReturnValue(v);
            }
        }
    }
}
