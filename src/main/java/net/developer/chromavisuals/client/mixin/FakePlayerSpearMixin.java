package net.developer.chromavisuals.client.mixin;

import net.developer.chromavisuals.module.pvp.FakePlayerModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.item.component.PiercingWeapon;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Fake Player на сервере: выпад копьём попадает и по клиентскому манекену. */
@Mixin(MultiPlayerGameMode.class)
public abstract class FakePlayerSpearMixin {

    @Inject(method = "piercingAttack", at = @At("HEAD"), require = 0)
    private void chromavisuals$dummySpear(PiercingWeapon weapon, CallbackInfo ci) {
        FakePlayerModule.onPiercingAttack(Minecraft.getInstance().player);
    }
}
