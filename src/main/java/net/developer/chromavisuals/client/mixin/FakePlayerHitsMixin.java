package net.developer.chromavisuals.client.mixin;

import net.developer.chromavisuals.module.pvp.FakePlayerModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundExplodePacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Fake Player на сервере: взрывы рядом (заряд ветра, кристалл) задевают и клиентский манекен. */
@Mixin(ClientPacketListener.class)
public abstract class FakePlayerHitsMixin {

    @Inject(method = "handleExplosion", at = @At("TAIL"), require = 0)
    private void chromavisuals$dummyExplosion(ClientboundExplodePacket packet, CallbackInfo ci) {
        if (Minecraft.getInstance().isSameThread()) {
            FakePlayerModule.onExplosion(packet.center(), packet.radius(), packet.explosionParticle());
        }
    }
}
