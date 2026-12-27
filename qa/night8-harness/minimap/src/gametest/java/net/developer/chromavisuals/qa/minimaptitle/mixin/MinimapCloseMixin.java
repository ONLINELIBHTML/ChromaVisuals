package net.developer.chromavisuals.qa.minimaptitle.mixin;
import net.developer.chromavisuals.qa.minimaptitle.MinimapTitleFunctional;
import net.minecraft.client.renderer.texture.DynamicTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(DynamicTexture.class)
public class MinimapCloseMixin {
    @Inject(method="close",at=@At("RETURN"))
    private void recordClose(CallbackInfo ci) {
        if ((Object)this == MinimapTitleFunctional.watched) MinimapTitleFunctional.closes++;
    }
}
