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

public class JumpEffectModule extends Module {

    private final NumberSetting count = register(new NumberSetting("Particle Count", "How many particles per jump", 1, 20, 1, 6, ""));
    public final ModeSetting particleType = register(new ModeSetting("Particle Type", "Particle type for the jump effect", new String[]{"Cloud", "Dust", "Smoke"}, 0));

    private boolean wasOnGround;
    private Object owner, world;
    private double lastY;

    public JumpEffectModule() {
        super("Jump Effect", "Particles when you jump", Category.EFFECTS, false);
    }

    @Override
    protected void onDisable() { reset(); }

    private void reset() { wasOnGround = false; owner = world = null; }

    @Override
    public void onTick() {
        var player = Minecraft.getInstance().player;
        var level = Minecraft.getInstance().level;

        if (player == null || level == null) {
            reset();
            return;
        }

        boolean onGround = player.onGround();
        if (owner != player || world != level) {
            reset();
            owner = player; world = level;
            wasOnGround = onGround;
            lastY = player.getY();
            return;
        }

        if (this.wasOnGround && !onGround && player.getY() - lastY > 0.12 && player.getY() - lastY < 1.5
                && !player.isPassenger() && !player.isInWater() && !player.getAbilities().flying && !player.isSpectator()) {
            double phase = ThreadLocalRandom.current().nextDouble(Math.PI * 2);
            int n = Math.round(this.count.get());
            ParticleOptions type = switch (this.particleType.index()) {
                case 1 -> ParticleTypes.POOF;
                case 2 -> ParticleTypes.SMOKE;
                default -> ParticleTypes.CLOUD;
            };

            for (int i = 0; i < n; i++) {
                double angle = phase + 2 * Math.PI * i / n;
                double dx = Math.cos(angle), dz = Math.sin(angle);
                ModParticles.spawn(type, player.getX() + dx*0.28, lastY + 0.04, player.getZ() + dz*0.28,
                        dx*0.05, 0.025, dz*0.05);
            }
        }

        this.wasOnGround = onGround;
        this.lastY = player.getY();
    }
}