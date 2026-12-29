package qa.map.mixin;
import qa.map.HiddenMap;
import net.developer.chromavisuals.module.world.MinimapModule;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(value=MinimapModule.class,remap=false) public abstract class MapProbe {
 @Inject(method="onTick",at=@At("HEAD")) private void ht(CallbackInfo ci){ HiddenMap.ticks++; }
 @Inject(method="scanRow",at=@At("HEAD")) private void hr(CallbackInfo ci){ HiddenMap.rows++; }
 @Inject(method="upload",at=@At("HEAD")) private void hu(CallbackInfo ci){ HiddenMap.uploadCalls++; }
 @Inject(method="renderHud",at=@At(value="INVOKE",target="Lnet/developer/chromavisuals/module/world/MinimapModule;left()I")) private void hd(CallbackInfo ci){ HiddenMap.drawn(); }
}