package net.developer.chromavisuals.client.mixin;

import net.developer.chromavisuals.module.effects.ParticleThemeModule;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.core.particles.ParticleOptions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Particle Theme: красит частицы ударов и критов в цвет темы. */
@Mixin(ParticleEngine.class)
public abstract class ParticleTintMixin {

    @Inject(method = "createParticle", at = @At("RETURN"), require = 0)
    private void chromavisuals$tint(ParticleOptions options, double x, double y, double z,
                                    double xd, double yd, double zd, CallbackInfoReturnable<Particle> cir) {
        Particle p = cir.getReturnValue();
        if (p != null) {
            ParticleThemeModule.tint(options, p);
        }
    }
}
