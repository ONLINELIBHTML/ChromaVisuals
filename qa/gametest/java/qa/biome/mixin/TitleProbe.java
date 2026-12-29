package qa.biome.mixin;
import net.developer.chromavisuals.module.hud.BiomeTitleModule;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qa.biome.BiomeProof;
@Mixin(value=BiomeTitleModule.class,remap=false) abstract class TitleProbe{
 @Inject(method="renderHud",at=@At("HEAD"))private void start(CallbackInfo ci){BiomeProof.entering(true);}
 @Inject(method="renderHud",at=@At("RETURN"))private void done(CallbackInfo ci){BiomeProof.entering(false);}
 @Inject(method="onTick",at=@At("RETURN"))private void tick(CallbackInfo ci){BiomeProof.tickDone();}
}