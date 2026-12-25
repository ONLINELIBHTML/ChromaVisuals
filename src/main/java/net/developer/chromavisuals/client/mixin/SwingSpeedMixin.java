package net.developer.chromavisuals.client.mixin;

import net.developer.chromavisuals.module.visuals.CustomHandModule;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Custom Hand: скорость анимации взмаха своего игрока (только внешний вид). */
@Mixin(LivingEntity.class)
public class SwingSpeedMixin {

    @Inject(method = "getCurrentSwingDuration", at = @At("RETURN"), cancellable = true, require = 0)
    private void chromavisuals$swing(CallbackInfoReturnable<Integer> cir) {
        CustomHandModule module = CustomHandModule.INSTANCE;
        LivingEntity entity = (LivingEntity)(Object)this;
        if (module != null && module.isEnabled() && entity == Minecraft.getInstance().player
                && module.appliesToHand(entity.swingingArm)) {
            cir.setReturnValue(Math.max(1, Math.round(cir.getReturnValue() * module.swingDurationFactor())));
        }
    }
}
