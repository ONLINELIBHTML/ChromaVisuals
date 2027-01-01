package qa.budget.mixin;
import net.developer.chromavisuals.module.effects.ParticlePackModules.RainRipplesModule;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qa.budget.BudgetProof;
@Mixin(value=RainRipplesModule.class,remap=false)
abstract class RainTap {
    @Inject(method="onTick",at=@At(value="INVOKE",target="Lnet/minecraft/client/multiplayer/ClientLevel;getHeight(Lnet/minecraft/world/level/levelgen/Heightmap$Types;II)I"),require=1)
    private void height(CallbackInfo ci){BudgetProof.read("height");}
    @Inject(method="onTick",at=@At(value="INVOKE",target="Lnet/minecraft/client/multiplayer/ClientLevel;getFluidState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/material/FluidState;"),require=1)
    private void fluid(CallbackInfo ci){BudgetProof.read("fluid");}
    @Inject(method="onTick",at=@At(value="INVOKE",target="Lnet/minecraft/client/multiplayer/ClientLevel;getBiome(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/core/Holder;"),require=1)
    private void biome(CallbackInfo ci){BudgetProof.read("biome");}
}
