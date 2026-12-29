package qa.biome.mixin;
import net.developer.chromavisuals.client.ModFont;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import qa.biome.BiomeProof;
@Mixin(value=ModFont.class,remap=false) abstract class FontProbe{
 @Inject(method="sequence",at=@At("HEAD")) private static void draw(String s,boolean bold,CallbackInfoReturnable<FormattedCharSequence> cir){if(bold&&BiomeProof.inside())BiomeProof.titleDraw(s);}
}