package net.developer.chromavisuals.module.effects;

import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.client.render.ModParticles;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.material.Fluids;

import java.util.Random;

/** Ещё частицы. Видите их только вы. */
public final class ParticlePack2Modules {

    private static final Random RANDOM = new Random();

    private ParticlePack2Modules() {
    }

    /** Угольки над лавой. */
    public static final class LavaEmbersModule extends Module {
        private final NumberSetting density = register(new NumberSetting("Density", "How many embers", 1, 10, 1, 4, ""));

        public LavaEmbersModule() {
            super("Lava Embers", "Embers rising from lava", Category.EFFECTS, false);
        }

        @Override
        public void onTick() {
            Minecraft mc = Minecraft.getInstance();
            ClientLevel level = mc.level;
            LocalPlayer p = mc.player;
            if (level == null || p == null || !OptimizationModule.hasModParticleBudget()) {
                return;
            }
            int tries = Math.round(this.density.get()) * 12;
            for (int i = 0; i < tries; i++) {
                BlockPos pos = p.blockPosition().offset(RANDOM.nextInt(25) - 12, RANDOM.nextInt(13) - 6, RANDOM.nextInt(25) - 12);
                if (!level.getFluidState(pos).is(Fluids.LAVA) || !level.getBlockState(pos.above()).isAir()) {
                    continue;
                }
                ModParticles.spawn(RANDOM.nextInt(3) == 0 ? ParticleTypes.LAVA : ParticleTypes.SMALL_FLAME,
                        pos.getX() + RANDOM.nextDouble(), pos.getY() + 1.0, pos.getZ() + RANDOM.nextDouble(),
                        (RANDOM.nextDouble() - 0.5) * 0.02, 0.04 + RANDOM.nextDouble() * 0.04, (RANDOM.nextDouble() - 0.5) * 0.02);
                if (!OptimizationModule.hasModParticleBudget()) break;
            }
        }
    }

    /** Сердечки, когда восстанавливается здоровье. */
    public static final class HealHeartsModule extends Module {
        private float lastHealth = -1;
        private Object owner, world;

        public HealHeartsModule() {
            super("Heal Hearts", "Hearts when you heal", Category.EFFECTS, false);
        }

        @Override
        public void onTick() {
            Minecraft mc = Minecraft.getInstance();
            LocalPlayer p = mc.player;
            if (p != owner || mc.level != world) {
                lastHealth = -1; owner = p; world = mc.level;
            }
            if (p == null || mc.level == null || !p.isAlive()) {
                this.lastHealth = -1;
                return;
            }
            float h = p.getHealth();
            if (this.lastHealth >= 0 && h > this.lastHealth + 0.4f) {
                int n = Math.min(6, 1 + Math.round(h - this.lastHealth));
                for (int i = 0; i < n; i++) {
                    ModParticles.spawn(ParticleTypes.HEART, p.getX() + (RANDOM.nextDouble() - 0.5) * 0.8,
                            p.getY() + 0.8 + RANDOM.nextDouble() * 0.8, p.getZ() + (RANDOM.nextDouble() - 0.5) * 0.8, 0, 0.05, 0);
                }
            }
            this.lastHealth = h;
        }

        @Override
        protected void onDisable() { lastHealth = -1; owner = world = null; }
    }
    /** Блёстки вокруг выпавших зачарованных и редких предметов. */
    public static final class EnchantedSparklesModule extends Module {
        public EnchantedSparklesModule() {
            super("Enchanted Sparkles", "Dropped rare items sparkle", Category.EFFECTS, false);
        }

        @Override
        public void onTick() {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null || mc.player == null) {
                return;
            }
            for (Entity e : mc.level.entitiesForRendering()) {
                if (!(e instanceof ItemEntity item) || e.distanceToSqr(mc.player) > 48 * 48 || RANDOM.nextInt(4) != 0) {
                    continue;
                }
                boolean special = item.getItem().isEnchanted() || item.getItem().getRarity() != net.minecraft.world.item.Rarity.COMMON;
                if (!special) {
                    continue;
                }
                ModParticles.spawn(ParticleTypes.ENCHANT, e.getX() + (RANDOM.nextDouble() - 0.5) * 0.5, e.getY() + 0.3 + RANDOM.nextDouble() * 0.4,
                        e.getZ() + (RANDOM.nextDouble() - 0.5) * 0.5, 0, 0.02, 0);
                if (RANDOM.nextInt(3) == 0) {
                    ModParticles.spawn(ParticleTypes.END_ROD, e.getX(), e.getY() + 0.4, e.getZ(),
                            (RANDOM.nextDouble() - 0.5) * 0.02, 0.02, (RANDOM.nextDouble() - 0.5) * 0.02);
                }
            }
        }
    }

    /** Песок, который несёт ветер в пустынях и бедлендах. */
    public static final class DesertWindModule extends Module {
        private final NumberSetting density = register(new NumberSetting("Density", "How much sand in the air", 1, 10, 1, 4, ""));

        public DesertWindModule() {
            super("Desert Wind", "Blowing sand in deserts", Category.EFFECTS, false);
        }

        @Override
        public void onTick() {
            Minecraft mc = Minecraft.getInstance();
            ClientLevel level = mc.level;
            LocalPlayer p = mc.player;
            if (level == null || p == null) {
                return;
            }
            var biome = level.getBiome(p.blockPosition());
            boolean desert = biome.is(net.minecraft.world.level.biome.Biomes.DESERT);
            boolean badlands = biome.is(net.minecraft.tags.BiomeTags.IS_BADLANDS);
            if (!desert && !badlands || !level.canSeeSky(p.blockPosition().above())) {
                return;
            }
            int color = badlands ? 0xC8703A : 0xE3D29B;
            int n = Math.round(this.density.get()) * 3;
            double wind = 0.15 + 0.08 * Math.sin(level.getGameTime() / 80.0);
            for (int i = 0; i < n; i++) {
                double x = p.getX() - 12 + RANDOM.nextDouble() * 14;
                double y = p.getY() + RANDOM.nextDouble() * 4 - 0.5;
                double z = p.getZ() + (RANDOM.nextDouble() - 0.5) * 24;
                ModParticles.spawn(new net.minecraft.core.particles.DustParticleOptions(color, 0.6f + RANDOM.nextFloat() * 0.5f),
                        x, y, z, wind, (RANDOM.nextDouble() - 0.5) * 0.02, (RANDOM.nextDouble() - 0.5) * 0.03);
            }
        }
    }
}
