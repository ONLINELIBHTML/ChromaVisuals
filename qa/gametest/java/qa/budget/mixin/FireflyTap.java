package qa.budget.mixin;
import net.developer.chromavisuals.module.effects.NatureAmbienceModules.FirefliesModule;
import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import qa.budget.BudgetProof;
@Mixin(value=FirefliesModule.class,remap=false)
abstract class FireflyTap {
    @Inject(method="habitat",at=@At(value="INVOKE",target="Lnet/minecraft/client/multiplayer/ClientLevel;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"),require=2)
    private void beforeTerrainRead(ClientLevel l,int x,int y,int z,CallbackInfoReturnable<Boolean> ci){BudgetProof.terrain();}
}
