package net.developer.chromavisuals.client.mixin;

import net.developer.chromavisuals.module.pvp.dummy.DummyServerPlayer;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.server.PlayerAdvancements;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Манекен Fake Player не получает достижений (и не пишет о них в чат) и ничего не сохраняет. */
@Mixin(PlayerAdvancements.class)
public abstract class DummyAdvancementsMixin {

    @Shadow
    private ServerPlayer player;

    @Inject(method = "award", at = @At("HEAD"), cancellable = true, require = 0)
    private void chromavisuals$noDummyAdvancements(AdvancementHolder advancement, String criterion,
                                                    CallbackInfoReturnable<Boolean> cir) {
        if (this.player instanceof DummyServerPlayer) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "save", at = @At("HEAD"), cancellable = true, require = 0)
    private void chromavisuals$noDummySave(CallbackInfo ci) {
        if (this.player instanceof DummyServerPlayer) {
            ci.cancel();
        }
    }
}
