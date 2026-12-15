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

    private boolean wasOnGround = true;
    private double lastY;

    public JumpEffectModule() {
        super("Jump Effect", "Particles under your feet when jumping", Category.EFFECTS, false);
    }

    @Override
    public void onTick() {
        var player = Minecraft.getInstance().player;
        var level = Minecraft.getInstance().level;

        if (player == null || level == null) {
            return;
        }

        boolean onGround = player.onGround();

        if (this.wasOnGround && !onGround && player.getY() > this.lastY) {
            ThreadLocalRandom random = ThreadLocalRandom.current();
            int n = Math.round(this.count.get());
            ParticleOptions type = switch (this.particleType.index()) {
                case 1 -> ParticleTypes.POOF;
                case 2 -> ParticleTypes.SMOKE;
                default -> ParticleTypes.CLOUD;
            };

            for (int i = 0; i < n; i++) {
                double ox = (random.nextDouble() - 0.5) * player.getBbWidth();
                double oz = (random.nextDouble() - 0.5) * player.getBbWidth();

                ModParticles.spawn(type,
                        player.getX() + ox, player.getY() + 0.05, player.getZ() + oz,
                        0.0, 0.0, 0.0);
            }
        }

        this.wasOnGround = onGround;
        this.lastY = player.getY();
    }
}