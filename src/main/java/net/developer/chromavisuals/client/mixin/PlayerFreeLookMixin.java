package net.developer.chromavisuals.client.mixin;

import net.developer.chromavisuals.module.overview.FreeLookModule;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Перехватывает поворот мышью (Entity.turn): при включённом Free Look дельты
 * уходят в камеру, а тело локального игрока не поворачивается.
 */
@Mixin(Entity.class)
public abstract class PlayerFreeLookMixin {

    @Inject(method = "turn(DD)V", at = @At("HEAD"), cancellable = true)
    private void chromavisuals$freeLookTurn(double yRot, double xRot, CallbackInfo ci) {
        FreeLookModule module = FreeLookModule.INSTANCE;

        if (module == null || !(module.isEnabled() || FreeLookModule.externalHold)) {
            return;
        }

        Minecraft mc = Minecraft.getInstance();

        // (Object) this - настоящий Entity во время выполнения; сравниваем по ссылке с локальным игроком
        if (mc.player != (Object) this || mc.screen != null) {
            return;
        }

        module.addMouse(yRot, xRot);
        ci.cancel();
    }
}
