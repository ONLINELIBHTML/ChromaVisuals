package qa.budget.mixin;
import net.developer.chromavisuals.module.effects.ParticlePack2Modules.LavaEmbersModule;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qa.budget.BudgetProof;
@Mixin(value=LavaEmbersModule.class,remap=false)
abstract class LavaTap {
    @Inject(method="onTick",at=@At(value="INVOKE",target="Lnet/minecraft/client/multiplayer/ClientLevel;getFluidState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/material/FluidState;"),require=1)
    private void fluid(CallbackInfo ci){BudgetProof.read("fluid");}
    @Inject(method="onTick",at=@At(value="INVOKE",target="Lnet/minecraft/client/multiplayer/ClientLevel;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"),require=1)
    private void block(CallbackInfo ci){BudgetProof.read("block");}
}
