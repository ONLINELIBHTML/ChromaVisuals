package net.developer.chromavisuals.module.effects;

import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ModeSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.client.mixin.LevelWeatherAccessor;
import net.developer.chromavisuals.client.render.ModParticles;
import net.developer.chromavisuals.client.track.PlaceTracker;
import net.developer.chromavisuals.module.pvp.CombatTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;

import java.util.Random;

/** Набор маленьких эффектов частиц. Все частицы видите только вы. */
public final class ParticlePackModules {

    private static final Random RANDOM = new Random();

    private ParticlePackModules() {
    }

    private static boolean raining(ClientLevel level) {
        return ((LevelWeatherAccessor) level).chromavisuals$rainLevel() > 0.2f;
    }

    /** Брызги на поверхности воды под дождём. */
    public static final class RainRipplesModule extends Module {
        private final NumberSetting density = register(new NumberSetting("Density", "How many splashes", 1, 20, 1, 8, ""));

        public RainRipplesModule() {
            super("Rain Ripples", "Rain splashes on water", Category.EFFECTS, false);
        }

        @Override
        public void onTick() {
            Minecraft mc = Minecraft.getInstance();
            ClientLevel level = mc.level;
            LocalPlayer p = mc.player;
            if (level == null || p == null || !raining(level) || !OptimizationModule.hasModParticleBudget()) {
                return;
            }
            int tries = Math.round(this.density.get()) * 4;
            for (int i = 0; i < tries; i++) {
                int x = p.getBlockX() + RANDOM.nextInt(24) - 12;
                int z = p.getBlockZ() + RANDOM.nextInt(24) - 12;
                int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) - 1;
                BlockPos pos = new BlockPos(x, top, z);
                if (Math.abs(top - p.getBlockY()) > 16 || !level.getFluidState(pos).is(Fluids.WATER)
                        || level.getBiome(pos).value().getPrecipitationAt(pos, level.getSeaLevel()) != net.minecraft.world.level.biome.Biome.Precipitation.RAIN) {
                    continue;
                }
                ModParticles.spawn(ParticleTypes.SPLASH, x + RANDOM.nextDouble(), top + 0.95, z + RANDOM.nextDouble(), 0, 0.05, 0);
                if (!OptimizationModule.hasModParticleBudget()) break;
            }
        }
    }

    /** Пар изо рта в холодных биомах. */
    public static final class ColdBreathModule extends Module {
        private int timer;

        public ColdBreathModule() {
            super("Cold Breath", "Visible breath in the cold", Category.EFFECTS, false);
        }

        @Override
        public void onTick() {
            Minecraft mc = Minecraft.getInstance();
            ClientLevel level = mc.level;
            LocalPlayer p = mc.player;
            if (level == null || p == null || p.isUnderWater()) { this.timer = 0; return; }
            if (Math.min(++this.timer, 50) < 50) {
                return;
            }
            BlockPos pos = p.blockPosition();
            if (!level.getBiome(pos).value().coldEnoughToSnow(pos, level.getSeaLevel())) {
                this.timer = 50;
                return;
            }
            this.timer = RANDOM.nextInt(15);
            Vec3 look = p.getViewVector(1f);
            Vec3 mouth = p.getEyePosition().add(look.scale(0.45)).add(0, -0.12, 0);
            for (int i = 0; i < 4; i++) {
                ModParticles.spawn(ParticleTypes.CLOUD, mouth.x, mouth.y, mouth.z,
                        look.x * 0.03 + (RANDOM.nextDouble() - 0.5) * 0.01, 0.005, look.z * 0.03 + (RANDOM.nextDouble() - 0.5) * 0.01);
            }
        }

        @Override
        protected void onDisable() { timer = 0; }
    }
    /** Капли воды с персонажа после купания. */
    public static final class WetDripsModule extends Module {
        private int wetTicks;
        private Object owner, world;

        public WetDripsModule() {
            super("Wet Drips", "Water drips off you after swimming", Category.EFFECTS, false);
        }

        @Override
        public void onTick() {
            Minecraft mc = Minecraft.getInstance();
            LocalPlayer p = mc.player;
            if (p != owner || mc.level != world) {
                wetTicks = 0; owner = p; world = mc.level;
            }
            if (p == null || mc.level == null) return;
            if (p.isInWater()) {
                this.wetTicks = 160;
                return;
            }
            if (this.wetTicks <= 0) {
                return;
            }
            this.wetTicks--;
            if (RANDOM.nextInt(160) < this.wetTicks / 2 + 10) {
                double x = p.getX() + (RANDOM.nextDouble() - 0.5) * 0.6;
                double y = p.getY() + RANDOM.nextDouble() * p.getBbHeight();
                double z = p.getZ() + (RANDOM.nextDouble() - 0.5) * 0.6;
                ModParticles.spawn(ParticleTypes.FALLING_WATER, x, y, z, 0, 0, 0);
            }
        }

        @Override
        protected void onDisable() { wetTicks = 0; owner = world = null; }
    }
    /** Пыльца над цветами днём. */
    public static final class PollenModule extends Module {
        private final NumberSetting density = register(new NumberSetting("Density", "How much pollen", 1, 10, 1, 4, ""));

        public PollenModule() {
            super("Pollen", "Pollen floats above flowers", Category.EFFECTS, false);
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
            if (t > 12000 || raining(level) || !OptimizationModule.hasModParticleBudget()) {
                return;
            }
            int tries = Math.round(this.density.get()) * 3;
            for (int i = 0; i < tries; i++) {
                BlockPos pos = p.blockPosition().offset(RANDOM.nextInt(17) - 8, RANDOM.nextInt(7) - 3, RANDOM.nextInt(17) - 8);
                if (!level.getBlockState(pos).is(BlockTags.FLOWERS)) {
                    continue;
                }
                ModParticles.spawn(new DustParticleOptions(0xFFE36B, 0.45f), pos.getX() + RANDOM.nextDouble(),
                        pos.getY() + 0.6 + RANDOM.nextDouble() * 0.8, pos.getZ() + RANDOM.nextDouble(), 0, 0.01, 0);
                if (!OptimizationModule.hasModParticleBudget()) break;
            }
        }
    }

    /** Пузырьки изо рта под водой. */
    public static final class BreathBubblesModule extends Module {
        private int timer;

        public BreathBubblesModule() {
            super("Breath Bubbles", "Bubbles from your mouth underwater", Category.EFFECTS, false);
        }

        @Override
        public void onTick() {
            LocalPlayer p = Minecraft.getInstance().player;
            if (p == null || !p.isUnderWater()) { timer = 0; return; }
            if (++timer < 30) return;
            this.timer = RANDOM.nextInt(10);
            Vec3 mouth = p.getEyePosition().add(p.getViewVector(1f).scale(0.4)).add(0, -0.1, 0);
            int n = 2 + RANDOM.nextInt(3);
            for (int i = 0; i < n; i++) {
                ModParticles.spawn(ParticleTypes.BUBBLE, mouth.x + (RANDOM.nextDouble() - 0.5) * 0.1, mouth.y,
                        mouth.z + (RANDOM.nextDouble() - 0.5) * 0.1, 0, 0.08 + RANDOM.nextDouble() * 0.05, 0);
            }
        }

        @Override
        protected void onDisable() { timer = 0; }
    }
    /** Вспышка частиц при установке блока. */
    public static final class PlaceEffectsModule extends Module {
        private final ModeSetting style = register(new ModeSetting("Style", "Look of the effect", new String[]{"Sparkles", "Green", "Cloud", "Rainbow"}, 0));

        public PlaceEffectsModule() {
            super("Place Effects", "Particles when placing blocks", Category.EFFECTS, false);
            PlaceTracker.listen((pos, block) -> {
                if (this.isEnabled()) {
                    this.burst(pos);
                }
            });
        }

        private void burst(BlockPos pos) {
            for (int i = 0; i < 8; i++) {
                ParticleOptions opt = switch (this.style.index()) {
                    case 1 -> ParticleTypes.HAPPY_VILLAGER;
                    case 2 -> ParticleTypes.POOF;
                    case 3 -> new DustParticleOptions(Mth.hsvToRgb(RANDOM.nextFloat(), 0.8f, 1f), 0.9f);
                    default -> ParticleTypes.END_ROD;
                };
                double x = pos.getX() + RANDOM.nextDouble();
                double y = pos.getY() + RANDOM.nextDouble();
                double z = pos.getZ() + RANDOM.nextDouble();
                double s = this.style.index() == 0 ? 0.04 : 0.01;
                ModParticles.spawn(opt, x, y, z, (RANDOM.nextDouble() - 0.5) * s, (RANDOM.nextDouble() - 0.5) * s, (RANDOM.nextDouble() - 0.5) * s);
            }
        }
    }

    /** Искры над факелами, фонарями и кострами. */
    public static final class TorchSparksModule extends Module {
        public TorchSparksModule() {
            super("Torch Sparks", "Sparks above torches and campfires", Category.EFFECTS, false);
        }

        @Override
        public void onTick() {
            Minecraft mc = Minecraft.getInstance();
            ClientLevel level = mc.level;
            LocalPlayer p = mc.player;
            if (level == null || p == null) {
                return;
            }
            for (int i = 0; i < 40; i++) {
                BlockPos pos = p.blockPosition().offset(RANDOM.nextInt(21) - 10, RANDOM.nextInt(9) - 4, RANDOM.nextInt(21) - 10);
                BlockState s = level.getBlockState(pos);
                boolean torch = s.is(Blocks.TORCH) || s.is(Blocks.WALL_TORCH) || s.is(Blocks.SOUL_TORCH) || s.is(Blocks.SOUL_WALL_TORCH);
                boolean lantern = s.is(Blocks.LANTERN) || s.is(Blocks.SOUL_LANTERN);
                boolean fire = s.is(BlockTags.CAMPFIRES)
                        && s.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT)
                        && s.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT);
                if (!torch && !lantern && !fire) {
                    continue;
                }
                double y = pos.getY() + (torch ? 0.75 : lantern ? 0.55 : 0.9);
                ModParticles.spawn(ParticleTypes.SMALL_FLAME, pos.getX() + 0.5 + (RANDOM.nextDouble() - 0.5) * 0.15, y,
                        pos.getZ() + 0.5 + (RANDOM.nextDouble() - 0.5) * 0.15,
                        (RANDOM.nextDouble() - 0.5) * 0.01, 0.03 + RANDOM.nextDouble() * 0.02, (RANDOM.nextDouble() - 0.5) * 0.01);
            }
        }
    }

    /** След за вами в полёте на элитрах. */
    public static final class ElytraTrailModule extends Module {
        private final ModeSetting style = register(new ModeSetting("Style", "Look of the trail", new String[]{"Clouds", "Sparkles", "Fireworks", "Rainbow", "Studio"}, 1));

        public ElytraTrailModule() {
            super("Elytra Trail", "Trail while flying with elytra", Category.EFFECTS, false);
        }

        @Override
        public void onTick() {
            LocalPlayer p = Minecraft.getInstance().player;
            if (p == null || !p.isFallFlying()) {
                return;
            }
            Vec3 v = p.getDeltaMovement();
            for (int side = -1; side <= 1; side += 2) {
                double yaw = Math.toRadians(p.getYRot());
                double ox = Math.cos(yaw) * 0.6 * side;
                double oz = Math.sin(yaw) * 0.6 * side;
                ParticleOptions opt = switch (this.style.index()) {
                    case 0 -> ParticleTypes.CLOUD;
                    case 2 -> ParticleTypes.FIREWORK;
                    case 4 -> new DustParticleOptions(net.developer.chromavisuals.module.visuals.NeonStudioModule.spectrum(side < 0 ? 0 : 1) & 0xFFFFFF, 1.1f);
                    case 3 -> new DustParticleOptions(Mth.hsvToRgb((System.currentTimeMillis() % 3000L) / 3000f, 0.85f, 1f), 1.2f);
                    default -> ParticleTypes.END_ROD;
                };
                int steps = Math.min(1 + net.developer.chromavisuals.module.visuals.NeonStudioModule.detailLevel(), 1 + (int)v.length());
                for (int i = 1; i <= steps; i++) {
                    double t = (double)i / steps;
                    ModParticles.spawn(opt,p.getX()+ox-v.x*t,p.getY()+0.4-v.y*t,p.getZ()+oz-v.z*t,0,0,0);
                }
            }
        }
    }

    /** Большой всплеск, когда вы падаете в воду. */
    public static final class BigSplashModule extends Module {
        private boolean wasInWater = true;
        private double lastFallSpeed;
        private Object owner, world;

        public BigSplashModule() {
            super("Big Splash", "Big splash when falling into water", Category.EFFECTS, false);
        }

        @Override
        public void onTick() {
            Minecraft mc = Minecraft.getInstance();
            LocalPlayer p = mc.player;
            if (p == null || mc.level == null) { reset(); return; }
            boolean in = p.isInWater();
            if (p != owner || mc.level != world) {
                owner = p; world = mc.level;
                wasInWater = in;
                lastFallSpeed = p.getDeltaMovement().y;
                return;
            }
            if (in && !this.wasInWater && this.lastFallSpeed < -0.35) {
                int n = (int) Math.min(60, 20 + -this.lastFallSpeed * 30);
                for (int i = 0; i < n; i++) {
                    double a = RANDOM.nextDouble() * Math.PI * 2;
                    double r = RANDOM.nextDouble() * 0.6;
                    ModParticles.spawn(ParticleTypes.SPLASH, p.getX() + Math.cos(a) * r, p.getY() + 0.9, p.getZ() + Math.sin(a) * r,
                            Math.cos(a) * 0.2, 0.3 + RANDOM.nextDouble() * 0.3, Math.sin(a) * 0.2);
                    ModParticles.spawn(ParticleTypes.BUBBLE, p.getX() + Math.cos(a) * r, p.getY() + 0.3, p.getZ() + Math.sin(a) * r, 0, 0.05, 0);
                }
            }
            this.wasInWater = in;
            this.lastFallSpeed = p.getDeltaMovement().y;
        }

        @Override
        protected void onDisable() { reset(); }

        private void reset() { owner = world = null; wasInWater = true; lastFallSpeed = 0; }
    }
    /** Звёздочки при критическом ударе. */
    public static final class CritStarsModule extends Module {
        public CritStarsModule() {
            super("Crit Stars", "More stars on critical hits", Category.EFFECTS, false);
            CombatTracker.onHit((target, crit) -> {
                if (!this.isEnabled() || !crit) {
                    return;
                }
                double y = target.getY() + target.getBbHeight() * 0.7;
                for (int i = 0; i < 12; i++) {
                    double a = Math.PI * 2 * i / 12;
                    ModParticles.spawn(ParticleTypes.END_ROD, target.getX(), y, target.getZ(), Math.cos(a) * 0.15, 0.05, Math.sin(a) * 0.15);
                    ModParticles.spawn(ParticleTypes.ENCHANTED_HIT, target.getX(), y, target.getZ(), Math.cos(a) * 0.3, 0.1, Math.sin(a) * 0.3);
                }
            });
        }
    }

    /** Кольцо искр и звук при новом уровне опыта. */
    public static final class LevelUpEffectModule extends Module {
        private final BooleanSetting sound = register(new BooleanSetting("Sound", "Play a chime on every new level", true));
        private int lastLevel = -1;
        private Object owner, world;

        public LevelUpEffectModule() {
            super("Level Up Effect", "Sparkles when you level up", Category.EFFECTS, false);
        }

        @Override
        public void onTick() {
            Minecraft mc = Minecraft.getInstance();
            LocalPlayer p = mc.player;
            if (p != owner || mc.level != world) {
                lastLevel = -1; owner = p; world = mc.level;
            }
            if (p == null || mc.level == null || !p.isAlive()) { lastLevel = -1; return; }
            int level = p.experienceLevel;
            if (this.lastLevel >= 0 && level > this.lastLevel) {
                for (int i = 0; i < 36; i++) {
                    double a = Math.PI * 2 * i / 36;
                    ModParticles.spawn(ParticleTypes.TOTEM_OF_UNDYING, p.getX() + Math.cos(a) * 0.8, p.getY() + 0.2, p.getZ() + Math.sin(a) * 0.8,
                            Math.cos(a) * 0.05, 0.25, Math.sin(a) * 0.05);
                }
                if (this.sound.get() && level % 5 != 0) {
                    // каждые 5 уровней игра сама играет свой звук
                    Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.PLAYER_LEVELUP, 1.4f, 0.5f));
                }
            }
            this.lastLevel = level;
        }

        @Override
        protected void onDisable() { lastLevel = -1; owner = world = null; }
    }
}
