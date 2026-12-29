package qa.font.mixin;
import qa.font.FontProof;
import net.developer.chromavisuals.client.ModFont;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;import org.spongepowered.asm.mixin.injection.*;import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(value=ModFont.class,remap=false) abstract class FontProbe{
@Inject(method="sequence",at=@At("RETURN")) private static void shape(String s,boolean b,CallbackInfoReturnable<FormattedCharSequence> cir){FontProof.saw(s,b,cir.getReturnValue());}
}