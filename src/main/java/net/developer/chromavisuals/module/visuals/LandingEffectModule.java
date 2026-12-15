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

    private boolean wasOnGround = true;
    private double fallStartY = -1;

    public LandingEffectModule() {
        super("Landing Effect", "Particles under your feet when landing", Category.EFFECTS, false);
    }

    @Override
    public void onTick() {
        var player = Minecraft.getInstance().player;
        var level = Minecraft.getInstance().level;

        if (player == null || level == null) {
            return;
        }

        boolean onGround = player.onGround();

        if (this.wasOnGround && !onGround) {
            this.fallStartY = player.getY();
        } else if (!onGround) {
            if (player.isInWater() || player.getAbilities().flying) {
                // Плавание и полёт - не падение: начинаем отсчёт заново
                this.fallStartY = player.getY();
            } else {
                // Запоминаем высшую точку, иначе прыжок вверх "обнулял" бы высоту падения
                this.fallStartY = Math.max(this.fallStartY, player.getY());
            }
        }

        if (!this.wasOnGround && onGround) {
            double fallDist = this.fallStartY >= 0 ? this.fallStartY - player.getY() : 0;

            if (fallDist >= this.minFallDistance.get()) {
                ThreadLocalRandom random = ThreadLocalRandom.current();
                int n = Math.round(this.count.get());
                ParticleOptions type = switch (this.particleType.index()) {
                    case 1 -> ParticleTypes.CLOUD;
                    case 2 -> ParticleTypes.SMOKE;
                    default -> ParticleTypes.POOF;
                };

                for (int i = 0; i < n; i++) {
                    double angle = random.nextDouble() * Math.PI * 2;
                    double r = random.nextDouble() * player.getBbWidth() * 0.6;

                    ModParticles.spawn(type,
                            player.getX() + Math.cos(angle) * r, player.getY() + 0.05, player.getZ() + Math.sin(angle) * r,
                            0.0, 0.02, 0.0);
                }
            }

            this.fallStartY = -1;
        }

        this.wasOnGround = onGround;
    }
}