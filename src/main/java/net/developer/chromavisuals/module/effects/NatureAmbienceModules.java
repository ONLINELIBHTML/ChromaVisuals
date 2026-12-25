package net.developer.chromavisuals.module.effects;

import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ModeSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.client.render.ModParticles;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.Random;

/** Атмосферные частицы: светлячки, падающие листья, след за вашими снарядами. Видите только вы. */
public final class NatureAmbienceModules {

    private NatureAmbienceModules() {
    }

    /** Светлячки ночью над травой и цветами. */
    public static final class FirefliesModule extends Module {
        private final NumberSetting density = register(new NumberSetting("Density", "How many fireflies", 1, 10, 1, 4, ""));
        private final BooleanSetting nightOnly = register(new BooleanSetting("Night Only", "Only at night, like real fireflies", true));
        private final Random random = new Random();

        public FirefliesModule() {
            super("Fireflies", "Fireflies over grass at night", Category.EFFECTS, false);
        }

        @Override
        public void onTick() {
            Minecraft mc = Minecraft.getInstance();
            ClientLevel level = mc.level;
            LocalPlayer p = mc.player;
            if (level == null || p == null || level.dimension() != Level.OVERWORLD) {
                return;
            }
            long t = level.getDefaultClockTime() % 24000L;
            if (this.nightOnly.get() && (t < 12500 || t > 23500)) {
                return;
            }
            int tries = Math.round(this.density.get());
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            for (int i = 0; i < tries; i++) {
                int x = p.getBlockX() + this.random.nextInt(25) - 12;
                int z = p.getBlockZ() + this.random.nextInt(25) - 12;
                int y = p.getBlockY() + this.random.nextInt(9) - 4;
                pos.set(x, y, z);
                BlockState below = level.getBlockState(pos.below());
                if (!level.getBlockState(pos).isAir() && !level.getBlockState(pos).is(BlockTags.FLOWERS)
                        && !level.getBlockState(pos).is(BlockTags.REPLACEABLE)) {
                    continue;
                }
                if (!below.is(Blocks.GRASS_BLOCK) && !below.is(BlockTags.FLOWERS) && !below.is(BlockTags.REPLACEABLE)) {
                    continue;
                }
                ModParticles.spawn(ParticleTypes.FIREFLY, x + this.random.nextDouble(), y + 0.3 + this.random.nextDouble() * 1.5,
                        z + this.random.nextDouble(), 0, 0, 0);
            }
        }
    }

    /** Листья плавно падают из крон деревьев. */
    public static final class FallingLeavesModule extends Module {
        private final NumberSetting density = register(new NumberSetting("Density", "How many leaves fall", 1, 20, 1, 6, ""));
        private final Random random = new Random();

        public FallingLeavesModule() {
            super("Falling Leaves", "Leaves falling from trees", Category.EFFECTS, false);
        }

        @Override
        public void onTick() {
            Minecraft mc = Minecraft.getInstance();
            ClientLevel level = mc.level;
            LocalPlayer p = mc.player;
            if (level == null || p == null) {
                return;
            }
            int tries = Math.round(this.density.get()) * 6;
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            int spawned = 0;
            for (int i = 0; i < tries && spawned < this.density.get(); i++) {
                int x = p.getBlockX() + this.random.nextInt(21) - 10;
                int z = p.getBlockZ() + this.random.nextInt(21) - 10;
                int y = p.getBlockY() + this.random.nextInt(14) - 2;
                pos.set(x, y, z);
                BlockState state = level.getBlockState(pos);
                if (!state.is(BlockTags.LEAVES) || !level.getBlockState(pos.below()).isAir()) {
                    continue;
                }
                ParticleOptions particle;
                if (state.is(Blocks.CHERRY_LEAVES)) {
                    particle = ParticleTypes.CHERRY_LEAVES;
                } else if (state.is(Blocks.PALE_OAK_LEAVES)) {
                    particle = ParticleTypes.PALE_OAK_LEAVES;
                } else {
                    int color = level.getBiome(pos).value().getFoliageColor();
                    particle = ColorParticleOption.create(ParticleTypes.TINTED_LEAVES, 0xFF000000 | color);
                }
                ModParticles.spawn(particle, x + this.random.nextDouble(), y - 0.05, z + this.random.nextDouble(), 0, 0, 0);
                spawned++;
            }
        }
    }

    /** След за вашими стрелами, трезубцами, снежками и жемчугом. */
    public static final class ProjectileTrailsModule extends Module {
        private static final String[] STYLES = {"Rainbow", "Flame", "Soul Fire", "End Rod", "Hearts", "Sparks", "Studio", "Helix"};
        private final ModeSetting style = register(new ModeSetting("Style", "What the trail is made of", STYLES, 0));
        private final Random random = new Random();
        private int ticks;

        public ProjectileTrailsModule() {
            super("Projectile Trails", "Trails behind arrows and pearls", Category.EFFECTS, false);
        }

        @Override
        public void onTick() {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null || mc.player == null) {
                return;
            }
            this.ticks++;
            int detail=net.developer.chromavisuals.module.visuals.NeonStudioModule.detailLevel();
            int budget=8<<detail;
            for (Entity e : mc.level.entitiesForRendering()) {
                if (!(e instanceof Projectile proj) || proj.getOwner() != mc.player) {
                    continue;
                }
                Vec3 v = e.getDeltaMovement();
                if (v.lengthSqr() < 0.01 || e.distanceToSqr(mc.player) > (32<<detail)*(32<<detail)) {
                    continue; // воткнулась или далеко
                }
                ParticleOptions particle = switch (this.style.index()) {
                    case 1 -> ParticleTypes.FLAME;
                    case 2 -> ParticleTypes.SOUL_FIRE_FLAME;
                    case 3 -> ParticleTypes.END_ROD;
                    case 4 -> ParticleTypes.HEART;
                    case 5 -> ParticleTypes.ELECTRIC_SPARK;
                    case 6,7 -> new DustParticleOptions(net.developer.chromavisuals.module.visuals.NeonStudioModule.spectrum(0.5f+0.5f*(float)Math.sin(ticks*0.4)) & 0xFFFFFF, 1f);
                    default -> new DustParticleOptions(Mth.hsvToRgb((this.ticks * 7 % 360) / 360f, 0.85f, 1f), 1.0f);
                };
                int steps = Math.min(2 + net.developer.chromavisuals.module.visuals.NeonStudioModule.detailLevel(), 1 + (int)(v.length()*2));
                for (int i = 0; i < steps; i++) {
                    double k = i / (double)steps;
                    if (budget--<=0) return;
                    if (style.index()==7) {
                        double a=(ticks-k)*1.3, dx=Math.cos(a)*0.13,dz=Math.sin(a)*0.13;
                        ModParticles.spawn(particle,e.getX()-v.x*k+dx,e.getY()-v.y*k+dz,e.getZ()-v.z*k-dx,0,0,0);
                        continue;
                    }
                    ModParticles.spawn(particle, e.getX() - v.x * k, e.getY() - v.y * k, e.getZ() - v.z * k,
                            (this.random.nextDouble() - 0.5) * 0.01, 0, (this.random.nextDouble() - 0.5) * 0.01);
                }
            }
        }
    }
}
