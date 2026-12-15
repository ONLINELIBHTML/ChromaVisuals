package net.developer.chromavisuals.client.mixin;

import net.developer.chromavisuals.module.hud.DamageDirectionModule;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Damage Direction: сервер сообщает клиенту об уроне вместе с источником - запоминаем, откуда прилетело. */
@Mixin(LivingEntity.class)
public abstract class DamageDirectionMixin {

    @Inject(method = "handleDamageEvent", at = @At("TAIL"), require = 0)
    private void chromavisuals$damage(DamageSource source, CallbackInfo ci) {
        DamageDirectionModule.onDamage((LivingEntity) (Object) this, source);
    }
}
