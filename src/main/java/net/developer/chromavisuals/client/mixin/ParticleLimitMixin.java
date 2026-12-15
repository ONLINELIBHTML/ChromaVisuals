package net.developer.chromavisuals.client.mixin;

import net.developer.chromavisuals.client.render.ModParticles;
import net.developer.chromavisuals.module.effects.OptimizationModule;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.core.particles.ParticleOptions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Optimization: часть частиц и все далёкие частицы не создаются (частицы функций мода не трогаем). */
@Mixin(ParticleEngine.class)
public abstract class ParticleLimitMixin {

    @Inject(method = "createParticle", at = @At("HEAD"), cancellable = true, require = 0)
    private void chromavisuals$limit(ParticleOptions options, double x, double y, double z,
                                     double xd, double yd, double zd, CallbackInfoReturnable<Particle> cir) {
        if (!ModParticles.spawning() && OptimizationModule.cullParticle(x, y, z)) {
            cir.setReturnValue(null);
        }
    }
}
