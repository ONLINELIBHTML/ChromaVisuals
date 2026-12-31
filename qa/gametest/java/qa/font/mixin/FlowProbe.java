package qa.font.mixin;
import qa.font.FontProof; import net.developer.chromavisuals.module.visuals.NeonStudioModule;
import org.spongepowered.asm.mixin.Mixin;import org.spongepowered.asm.mixin.injection.*;
@Mixin(value=NeonStudioModule.class,remap=false) abstract class FlowProbe{
 @Redirect(method="phase", at=@At(value="INVOKE",target="Ljava/lang/System;nanoTime()J")) private static long clock(){return FontProof.sampleTime();}
}
