package net.developer.chromavisuals.module.visuals;

import net.developer.chromavisuals.client.render.ModParticles;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.minecraft.client.Minecraft;
import net.developer.chromavisuals.api.module.ModeSetting;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.ParticleTypes;

import java.util.concurrent.ThreadLocalRandom;

public class LandingEffectModule extends Module {

    private final NumberSetting count = register(new NumberSetting("Particle Count", "How many particles when landing", 1, 30, 1, 10, ""));
    public final ModeSetting particleType = register(new ModeSetting("Particle Type", "Particle type for the landing effect", new String[]{"Dust", "Cloud", "Smoke"}, 0));
    private final NumberSetting minFallDistance = register(new NumberSetting("Min Fall Height", "From what fall height the effect appears", 0.5f, 10f, 0.5f, 1.5f, " bl."));

    private final LandingTracker tracker = new LandingTracker();
    private Object owner, world;
    private net.minecraft.world.phys.Vec3 lastPosition;

    public LandingEffectModule() {
        super("Landing Effect", "Particles when you land", Category.EFFECTS, false);
    }

    @Override
    public void onTick() {
        var player = Minecraft.getInstance().player;
        var level = Minecraft.getInstance().level;

        if (player == null || level == null) {
            reset();
            return;
        }

        var position = player.position();
        if (owner != player || world != level || lastPosition == null || position.distanceToSqr(lastPosition) > 64) {
            tracker.reset();
            owner = player; world = level;
        }
        lastPosition = position;
        double fallDist = tracker.sample(player.getY(), player.onGround(), player.isInWater() ||
                player.getAbilities().flying || player.isPassenger() || player.isSpectator() || player.isFallFlying());
        if (fallDist >= this.minFallDistance.get()) {
            double phase = ThreadLocalRandom.current().nextDouble(2 * Math.PI);
            double speed = Math.min(0.15, 0.04 + fallDist*0.015);
            int n = Math.round(this.count.get());
            ParticleOptions type = switch (this.particleType.index()) {
                case 1 -> ParticleTypes.CLOUD;
                case 2 -> ParticleTypes.SMOKE;
                default -> ParticleTypes.POOF;
            };

            for (int i = 0; i < n; i++) {
                double angle = phase + Math.PI * 2 * i / n;
                double dx = Math.cos(angle), dz = Math.sin(angle);
                ModParticles.spawn(type, player.getX() + dx*0.36, player.getY() + 0.04, player.getZ() + dz*0.36,
                        dx*speed, 0.025 + (i % 3)*0.012, dz*speed);
            }
        }
    }

    @Override
    protected void onDisable() { reset(); }

    private void reset() { tracker.reset(); owner = world = lastPosition = null; }
}
