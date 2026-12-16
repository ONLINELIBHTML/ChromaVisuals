package net.developer.chromavisuals.client.mixin;

import net.developer.chromavisuals.module.visuals.NightVisionFixModule;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GameRenderer.class)
public abstract class NightVisionMixin {

    @Inject(method = "getNightVisionScale", at = @At("HEAD"), cancellable = true)
    private static void chromavisuals$smooth(LivingEntity entity, float partial, CallbackInfoReturnable<Float> cir) {
        if (!NightVisionFixModule.active()) {
            return;
        }
        MobEffectInstance effect = entity.getEffect(MobEffects.NIGHT_VISION);
        if (effect != null && !effect.isInfiniteDuration()) {
            cir.setReturnValue(NightVisionFixModule.scale(effect.getDuration()));
        }
    }
}
