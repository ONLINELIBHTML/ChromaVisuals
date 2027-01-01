package qa.budget.mixin;
import net.developer.chromavisuals.module.effects.OptimizationModule;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import qa.budget.BudgetProof;
@Mixin(value=OptimizationModule.class,remap=false)
abstract class AdmissionTap {
    @Inject(method="allowModParticle",at=@At("RETURN"))
    private static void recorded(CallbackInfoReturnable<Boolean> ci){BudgetProof.admit(Boolean.TRUE.equals(ci.getReturnValue()));}
}
