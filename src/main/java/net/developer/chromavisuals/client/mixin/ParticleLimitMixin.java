package net.developer.chromavisuals.client.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.developer.chromavisuals.client.render.ModParticles;
import net.developer.chromavisuals.module.effects.OptimizationModule;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.core.particles.ParticleOptions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ParticleEngine.class)
public abstract class ParticleLimitMixin {

    // FireworkParticles.Starter настраивает искру после createParticle, даже если она не попадёт в очередь.
    @WrapWithCondition(method = "createParticle", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/particle/ParticleEngine;add(Lnet/minecraft/client/particle/Particle;)V"),
            require = 0)
    private boolean chromavisuals$enqueue(ParticleEngine engine, Particle particle, ParticleOptions options,
                                          double x, double y, double z, double xd, double yd, double zd) {
        return ModParticles.spawning() || !OptimizationModule.cullParticle(x, y, z);
    }
}
