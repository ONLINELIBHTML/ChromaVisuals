package qa.literal.mixin;

import net.developer.chromavisuals.client.ModFont;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import qa.literal.LiteralProof;

/** Read-only tap at the return of the production font shaper. */
@Mixin(value = ModFont.class, remap = false)
abstract class GlyphProbe {
    @Inject(method = "sequence", at = @At("RETURN"))
    private static void record(String text, boolean bold, CallbackInfoReturnable<FormattedCharSequence> ci) {
        LiteralProof.glyphs(ci.getReturnValue());
    }
}
