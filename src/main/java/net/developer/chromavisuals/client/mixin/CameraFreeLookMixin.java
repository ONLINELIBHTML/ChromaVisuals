package net.developer.chromavisuals.client.mixin;

import net.developer.chromavisuals.module.overview.FreeLookModule;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Добавляет смещение Free Look к направлению камеры. Подмена происходит до
 * расчёта позиции камеры, поэтому вид от третьего лица и "зеркальный" режим
 * работают корректно. Поворот самого игрока и сущностей не меняется.
 */
@Mixin(Camera.class)
public abstract class CameraFreeLookMixin {

    @Redirect(method = "alignWithEntity",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getViewYRot(F)F"))
    private float chromavisuals$viewYaw(Entity entity, float partialTick) {
        return entity.getViewYRot(partialTick) + FreeLookModule.cameraYawOffset(entity);
    }

    @Redirect(method = "alignWithEntity",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getViewXRot(F)F"))
    private float chromavisuals$viewPitch(Entity entity, float partialTick) {
        float base = entity.getViewXRot(partialTick);
        return base + FreeLookModule.cameraPitchOffset(entity, base);
    }
}
