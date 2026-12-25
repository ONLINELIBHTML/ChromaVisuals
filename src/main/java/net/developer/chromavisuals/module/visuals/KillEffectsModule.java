package net.developer.chromavisuals.module.visuals;

import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ModeSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.developer.chromavisuals.client.render.ModParticles;
import net.developer.chromavisuals.module.pvp.CombatTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import java.util.Random;

/** Красивый эффект на месте того, кого вы добили. Видите его только вы. */
public class KillEffectsModule extends Module {

    private static final String[] STYLES = {"Soul Burst", "Hearts", "Blood", "Confetti", "Lightning", "Fireworks", "Supernova", "Dissolve", "Ascension"};

    private final ModeSetting style = register(new ModeSetting("Style", "What appears where the target died", STYLES, 0));
    private final BooleanSetting playersOnly = register(new BooleanSetting("Players Only", "Only for players, not mobs", false));
    private final BooleanSetting sound = register(new BooleanSetting("Sound", "Play a sound with the effect", true));
    private final NumberSetting amount = register(new NumberSetting("Amount", "How many particles", 0.3f, 3f, 0.1f, 1f, "x"));

    private final Random random = new Random();

    public KillEffectsModule() {
        super("Kill Effects", "Effect where your target died", Category.VISUALS, false);
        CombatTracker.onKill(this::play);
    }

    private void play(LivingEntity victim) {
        if (!this.isEnabled() || (this.playersOnly.get() && !(victim instanceof Player))) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        double x = victim.getX();
        double y = victim.getY() + victim.getBbHeight() * 0.5;
        double z = victim.getZ();
        float h = victim.getBbHeight();
        int n = Math.max(4, Math.round(30 * this.amount.get()));

        switch (this.style.index()) {
            case 7,8 -> {
                int count=Math.min(n,12<<NeonStudioModule.detailLevel());
                boolean rise=style.index()==8;
                for (int i=0;i<count;i++) {
                    float u=(i+0.5f)/count;
                    double a=rise?u*12.56:i*2.4;
                    double dx=Math.cos(a),dz=Math.sin(a);
                    double r=rise?0.4*(1-u):0.29;
                    ModParticles.spawn(new DustParticleOptions(NeonStudioModule.spectrum(u)&0xFFFFFF,1.15f),
                            x+r*dx,y+(u-0.5)*h*(rise?1.7:1),z+r*dz,
                            rise?0:dx*0.075,rise?0.16:0.035,rise?0:dz*0.075);
                }
            }
            case 6 -> {
                int rays = Math.min(n, 12 << NeonStudioModule.detailLevel());
                for (int i = 0; i < rays; i++) {
                    double a = i * 2.3999632297;
                    double dy = 1 - 2.0 * (i+0.5)/rays;
                    double r = Math.sqrt(1 - dy*dy);
                    int rgb = NeonStudioModule.spectrum((float)(0.5+dy*0.5)) & 0xFFFFFF;
                    ModParticles.spawn(new DustParticleOptions(rgb, 1.2f), x, y, z,
                            Math.cos(a)*r*0.16,dy*0.16,Math.sin(a)*r*0.16);
                }
                this.sound(mc, x, y, z, SoundEvents.NOTE_BLOCK_CHIME.value(), 1.6f);
            }
            case 0 -> {
                burst(ParticleTypes.SOUL_FIRE_FLAME, x, y, z, n, 0.12, h);
                burst(ParticleTypes.SOUL, x, y, z, n / 3, 0.04, h);
                this.sound(mc, x, y, z, SoundEvents.SOUL_ESCAPE.value(), 1.2f);
            }
            case 1 -> {
                burst(ParticleTypes.HEART, x, y + h * 0.4, z, Math.max(3, n / 3), 0.08, h);
                this.sound(mc, x, y, z, SoundEvents.NOTE_BLOCK_CHIME.value(), 1.4f);
            }
            case 2 -> {
                burst(new DustParticleOptions(0xB3121A, 1.6f), x, y, z, n, 0.15, h);
                burst(ParticleTypes.DAMAGE_INDICATOR, x, y, z, n / 4, 0.1, h);
                this.sound(mc, x, y, z, SoundEvents.PLAYER_HURT_SWEET_BERRY_BUSH, 0.7f);
            }
            case 3 -> {
                for (int i = 0; i < n; i++) {
                    int rgb = UiTheme.lerpColor(0xFFFF4FD8, 0xFF4FD8FF, this.random.nextFloat()) & 0xFFFFFF;
                    if (this.random.nextBoolean()) {
                        rgb = UiTheme.lerpColor(0xFFFFE24F, 0xFF7CFF4F, this.random.nextFloat()) & 0xFFFFFF;
                    }
                    spawn(new DustParticleOptions(rgb, 1.2f), x, y, z, 0.2, h);
                }
                this.sound(mc, x, y, z, SoundEvents.FIREWORK_ROCKET_TWINKLE, 1.3f);
            }
            case 4 -> {
                for (int i = 0; i < 18; i++) {
                    ModParticles.spawn(ParticleTypes.ELECTRIC_SPARK, x, victim.getY() + i * 0.5, z,
                            (this.random.nextDouble() - 0.5) * 0.2, 0, (this.random.nextDouble() - 0.5) * 0.2);
                }
                burst(ParticleTypes.END_ROD, x, y, z, n / 2, 0.1, h);
                if (this.sound.get()) {
                    mc.level.playLocalSound(x, y, z, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 0.35f, 1.4f, false);
                }
            }
            default -> {
                burst(ParticleTypes.FIREWORK, x, y + h * 0.3, z, n, 0.18, h);
                burst(ParticleTypes.END_ROD, x, y + h * 0.3, z, n / 3, 0.12, h);
                this.sound(mc, x, y, z, SoundEvents.FIREWORK_ROCKET_BLAST, 1f);
            }
        }
    }

    private void sound(Minecraft mc, double x, double y, double z, net.minecraft.sounds.SoundEvent event, float pitch) {
        if (this.sound.get() && mc.level != null) {
            mc.level.playLocalSound(x, y, z, event, SoundSource.PLAYERS, 0.8f, pitch, false);
        }
    }

    private void burst(ParticleOptions type, double x, double y, double z, int count, double speed, float h) {
        for (int i = 0; i < count; i++) {
            this.spawnWith(type, x, y, z, speed, h);
        }
    }

    private void spawn(ParticleOptions type, double x, double y, double z, double speed, float h) {
        this.spawnWith(type, x, y, z, speed, h);
    }

    private void spawnWith(ParticleOptions type, double x, double y, double z, double speed, float h) {
        double ox = (this.random.nextDouble() - 0.5) * 0.6;
        double oy = (this.random.nextDouble() - 0.5) * h;
        double oz = (this.random.nextDouble() - 0.5) * 0.6;
        ModParticles.spawn(type, x + ox, y + oy, z + oz,
                (this.random.nextDouble() - 0.5) * speed * 2, this.random.nextDouble() * speed * 1.5,
                (this.random.nextDouble() - 0.5) * speed * 2);
    }
}
