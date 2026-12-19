package net.developer.chromavisuals.client.mixin;

import net.developer.chromavisuals.module.pvp.dummy.DummyServerPlayer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.SleepStatus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import java.util.ArrayList;
import java.util.List;

/** Манекен не спит, но и не мешает пропустить ночь. */
@Mixin(SleepStatus.class)
public abstract class DummySleepMixin {

    @ModifyVariable(method = "update", at = @At("HEAD"), argsOnly = true, require = 0)
    private List<ServerPlayer> chromavisuals$ignoreDummy(List<ServerPlayer> players) {
        boolean any = false;
        for (ServerPlayer p : players) {
            if (p instanceof DummyServerPlayer) {
                any = true;
                break;
            }
        }
        if (!any) {
            return players;
        }
        List<ServerPlayer> out = new ArrayList<>(players.size());
        for (ServerPlayer p : players) {
            if (!(p instanceof DummyServerPlayer)) {
                out.add(p);
            }
        }
        return out;
    }
}
