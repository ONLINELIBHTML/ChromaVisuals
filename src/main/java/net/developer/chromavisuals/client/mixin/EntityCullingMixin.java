package net.developer.chromavisuals.client.mixin;

import net.developer.chromavisuals.module.effects.OptimizationModule;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Optimization: сущности дальше заданной дистанции не рисуются (в настройках игры такого нет). */
@Mixin(EntityRenderDispatcher.class)
public abstract class EntityCullingMixin {

    @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true, require = 0)
    private <E extends Entity> void chromavisuals$cullFar(E entity, Frustum frustum, double camX, double camY, double camZ,
                                                          CallbackInfoReturnable<Boolean> cir) {
        if (OptimizationModule.cullEntity(entity, camX, camY, camZ)) {
            cir.setReturnValue(false);
        }
    }
}
