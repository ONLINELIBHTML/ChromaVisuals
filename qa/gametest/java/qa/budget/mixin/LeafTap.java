package qa.budget.mixin;
import net.developer.chromavisuals.module.effects.NatureAmbienceModules.FallingLeavesModule;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qa.budget.BudgetProof;
@Mixin(value=FallingLeavesModule.class,remap=false)
abstract class LeafTap {
    @Inject(method="onTick",at=@At("HEAD")) private void start(CallbackInfo ci){BudgetProof.beginManagerSample();}
    @Inject(method="onTick",at=@At(value="INVOKE",target="Lnet/minecraft/client/multiplayer/ClientLevel;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"),require=2)
    private void beforeTerrainRead(CallbackInfo ci){BudgetProof.terrain();}
    @Inject(method="onTick",at=@At("RETURN")) private void finish(CallbackInfo ci){BudgetProof.endManagerSample();}
}
