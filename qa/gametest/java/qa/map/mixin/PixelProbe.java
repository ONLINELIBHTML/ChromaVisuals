package qa.map.mixin;
import qa.map.HiddenMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(targets="net.developer.chromavisuals.module.world.MinimapPixels",remap=false) public abstract class PixelProbe {
 @Inject(method="set",at=@At("HEAD")) private void hs(CallbackInfo ci){ HiddenMap.samples++; }
}