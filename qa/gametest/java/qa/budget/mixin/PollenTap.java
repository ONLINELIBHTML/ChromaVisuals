package qa.budget.mixin;
import net.developer.chromavisuals.module.effects.ParticlePackModules.PollenModule;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qa.budget.BudgetProof;
@Mixin(value=PollenModule.class,remap=false)
abstract class PollenTap {
    @Inject(method="onTick",at=@At(value="INVOKE",target="Lnet/minecraft/client/multiplayer/ClientLevel;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"),require=1)
    private void block(CallbackInfo ci){BudgetProof.read("block");}
}
