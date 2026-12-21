package net.developer.chromavisuals.client.mixin;

import net.developer.chromavisuals.module.pvp.FunTimeHelperModule;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemCooldowns;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** FunTime Helper: сервер прислал кулдаун предмета - запоминаем его длину для обратного отсчёта. */
@Mixin(ItemCooldowns.class)
public abstract class FunTimeCooldownMixin {

    private boolean chromavisuals$mine() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && (Object) mc.player.getCooldowns() == (Object) this;
    }

    @Inject(method = "addCooldown(Lnet/minecraft/resources/Identifier;I)V", at = @At("TAIL"), require = 0)
    private void chromavisuals$started(Identifier group, int ticks, CallbackInfo ci) {
        if (this.chromavisuals$mine()) {
            FunTimeHelperModule.onCooldownStarted(group, ticks);
        }
    }

    @Inject(method = "removeCooldown", at = @At("TAIL"), require = 0)
    private void chromavisuals$removed(Identifier group, CallbackInfo ci) {
        if (this.chromavisuals$mine()) {
            FunTimeHelperModule.onCooldownEnded(group);
        }
    }
}
