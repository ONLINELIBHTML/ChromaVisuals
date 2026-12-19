package net.developer.chromavisuals.client.mixin;

import net.developer.chromavisuals.module.pvp.dummy.DummyServerPlayer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Манекен Fake Player не сохраняется в мир: никаких файлов игрока, статистики и достижений. */
@Mixin(PlayerList.class)
public abstract class DummyServerMixin {

    @Inject(method = "save", at = @At("HEAD"), cancellable = true, require = 0)
    private void chromavisuals$skipDummy(ServerPlayer player, CallbackInfo ci) {
        if (player instanceof DummyServerPlayer) {
            ci.cancel();
        }
    }
}
