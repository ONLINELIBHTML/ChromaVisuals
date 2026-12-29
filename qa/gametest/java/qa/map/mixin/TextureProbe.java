package qa.map.mixin;
import qa.map.HiddenMap;
import net.minecraft.client.renderer.texture.DynamicTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(DynamicTexture.class) public abstract class TextureProbe {
 @Inject(method="upload",at=@At("RETURN")) private void up(CallbackInfo ci){ if(HiddenMap.owns(this))HiddenMap.submissions++; }
}