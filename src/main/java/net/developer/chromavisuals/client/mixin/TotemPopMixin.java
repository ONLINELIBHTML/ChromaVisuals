package net.developer.chromavisuals.client.mixin;

import net.developer.chromavisuals.module.pvp.TotemCounterModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundEntityEventPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
public abstract class TotemPopMixin {

    @Inject(method = "handleEntityEvent", at = @At("TAIL"))
    private void chromavisuals$totem(ClientboundEntityEventPacket packet, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (packet.getEventId() == 35 && mc.level != null) {
            TotemCounterModule.onPop(packet.getEntity(mc.level));
        }
    }
}
