package net.developer.chromavisuals.client.mixin;

import net.developer.chromavisuals.module.assist.InfoPackModules;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Сервер присылает время раз в секунду: по паузе между пакетами видно, что сервер завис. */
@Mixin(ClientPacketListener.class)
public abstract class PacketTimeMixin {

    @Inject(method = "handleSetTime", at = @At("HEAD"))
    private void chromavisuals$timePacket(ClientboundSetTimePacket packet, CallbackInfo ci) {
        InfoPackModules.ServerLagModule.lastTimePacket = System.nanoTime();
    }
}
