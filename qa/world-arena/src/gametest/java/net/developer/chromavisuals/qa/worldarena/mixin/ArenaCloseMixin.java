package net.developer.chromavisuals.qa.worldarena.mixin;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import net.developer.chromavisuals.qa.worldarena.WorldArenaFunctional;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ByteBufferBuilder.class)
public class ArenaCloseMixin {
    @Inject(method="close",at=@At("RETURN"))
    private void trackSuccessfulClose(CallbackInfo ci) {
        if ((Object)this == WorldArenaFunctional.watched) WorldArenaFunctional.closes++;
    }
}
