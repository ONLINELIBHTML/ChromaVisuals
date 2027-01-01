package qa.budget.mixin;
import net.developer.chromavisuals.client.render.ModParticles;
import net.minecraft.core.particles.ParticleOptions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qa.budget.BudgetProof;
@Mixin(value=ModParticles.class,remap=false)
abstract class SpawnTap {
    @Inject(method="spawn",at=@At("HEAD"))
    private static void entering(ParticleOptions o,double x,double y,double z,double dx,double dy,double dz,CallbackInfo ci){
        BudgetProof.attempt(o,x,y,z,dx,dy,dz);
    }
}
