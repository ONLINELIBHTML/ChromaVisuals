package net.developer.chromavisuals.module.effects;

import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ModeSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.client.render.ModParticles;
import net.fabricmc.fabric.api.event.client.player.ClientPlayerBlockBreakEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;

import java.util.Random;

/** Красивая вспышка частиц, когда вы ломаете блок. Видите только вы. */
public class BreakEffectsModule extends Module {
    private static final String[] STYLES = {"Sparkles", "Rainbow", "Hearts", "Souls", "Cloud", "Totem"};

    private final ModeSetting style = register(new ModeSetting("Style", "Look of the effect", STYLES, 0));
    private final NumberSetting amount = register(new NumberSetting("Amount", "How many particles", 3, 30, 1, 10, ""));
    private final Random random = new Random();

    public BreakEffectsModule() {
        super("Break Effects", "A small burst of particles when you break a block", Category.EFFECTS, false);
        ClientPlayerBlockBreakEvents.AFTER.register((level, player, pos, state) -> {
            if (this.isEnabled()) {
                this.burst(pos);
            }
        });
    }

    private void burst(BlockPos pos) {
        int n = Math.round(this.amount.get());
        double cx = pos.getX() + 0.5;
        double cy = pos.getY() + 0.5;
        double cz = pos.getZ() + 0.5;
        for (int i = 0; i < n; i++) {
            double vx = (this.random.nextDouble() - 0.5) * 0.25;
            double vy = this.random.nextDouble() * 0.2;
            double vz = (this.random.nextDouble() - 0.5) * 0.25;
            ParticleOptions opt = switch (this.style.index()) {
                case 1 -> new DustParticleOptions(Mth.hsvToRgb(this.random.nextFloat(), 0.85f, 1f), 1.0f);
                case 2 -> ParticleTypes.HEART;
                case 3 -> ParticleTypes.SOUL;
                case 4 -> ParticleTypes.POOF;
                case 5 -> ParticleTypes.TOTEM_OF_UNDYING;
                default -> ParticleTypes.END_ROD;
            };
            if (this.style.index() == 2) {
                vx *= 0.3;
                vy *= 0.3;
                vz *= 0.3;
            }
            ModParticles.spawn(opt, cx, cy, cz, vx, vy, vz);
        }
    }
}
