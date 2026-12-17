package net.developer.chromavisuals.client.mixin;

import net.developer.chromavisuals.module.pvp.FakePlayerModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.player.PlayerSkin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Манекен из Fake Player носит ваш скин. */
@Mixin(AbstractClientPlayer.class)
public abstract class FakePlayerSkinMixin {

    @Inject(method = "getSkin", at = @At("HEAD"), cancellable = true)
    private void chromavisuals$dummySkin(CallbackInfoReturnable<PlayerSkin> cir) {
        if (FakePlayerModule.isFake(this) && FakePlayerModule.copiesSkin()) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null) {
                cir.setReturnValue(mc.player.getSkin());
            }
        }
    }
}
