package qa.font.mixin;
import qa.font.FontProof;import net.developer.chromavisuals.client.gui.components.TextField;
import net.minecraft.client.gui.*;
import org.spongepowered.asm.mixin.Mixin;import org.spongepowered.asm.mixin.injection.*;import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(value=TextField.class,remap=false) abstract class TextProbe{
 @Inject(method="render",at=@At("HEAD")) private void begin(GuiGraphicsExtractor g,Font f,float dt,CallbackInfo c){FontProof.begin(this);}
 @Inject(method="render",at=@At("RETURN")) private void end(GuiGraphicsExtractor g,Font f,float dt,CallbackInfo c){FontProof.end(this);}
}
