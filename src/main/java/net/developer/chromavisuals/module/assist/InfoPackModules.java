package net.developer.chromavisuals.module.assist;

import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.client.track.PlaceTracker;
import net.developer.chromavisuals.module.pvp.CombatTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

import java.util.Locale;

/** Набор информационных строк: климат, броня, урон, руды, скорость копания и другое. */
public final class InfoPackModules {

    private InfoPackModules() {
    }

    private static String time(long seconds) {
        return seconds / 60 + ":" + String.format(Locale.ROOT, "%02d", seconds % 60);
    }

    /** Температура биома и что здесь падает с неба. */
    public static final class ClimateModule extends AssistModule {
        public ClimateModule() {
            super("Climate", "Temperature and rain or snow", false);
        }

        @Override
        public String line() {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null || mc.player == null) {
                return null;
            }
            BlockPos pos = mc.player.blockPosition();
            Biome biome = mc.level.getBiome(pos).value();
            String fall = switch (biome.getPrecipitationAt(pos, mc.level.getSeaLevel())) {
                case SNOW -> "snow";
                case RAIN -> "rain";
                default -> "dry";
            };
            return String.format(Locale.ROOT, "Climate: %.2f, %s", biome.getBaseTemperature(), fall);
        }
    }

    /** Очки брони, твёрдость и сколько урона гасит броня. */
    public static final class ArmorStatsModule extends AssistModule {
        public ArmorStatsModule() {
            super("Armor Stats", "Armor, toughness and protection", Category.PVP, false);
        }

        @Override
        public String line() {
            LocalPlayer p = Minecraft.getInstance().player;
            if (p == null) {
                return null;
            }
            float armor = p.getArmorValue();
            float tough = (float) p.getAttributeValue(Attributes.ARMOR_TOUGHNESS);
            // формула брони Minecraft для удара в 10 урона
            float dmg = 10f;
            float effective = Math.min(20f, Math.max(armor / 5f, armor - 4f * dmg / (tough + 8f)));
            int blocked = Math.round(effective / 25f * 100f);
            return String.format(Locale.ROOT, "Armor: %.0f  Tough: %.0f  -%d%%", armor, tough, blocked);
        }
    }

    /** Урон и скорость атаки предмета в руке. */
    public static final class AttackDamageModule extends AssistModule {
        public AttackDamageModule() {
            super("Attack Damage", "Damage and speed of your weapon", Category.PVP, false);
        }

        @Override
        public String line() {
            LocalPlayer p = Minecraft.getInstance().player;
            if (p == null) {
                return null;
            }
            double dmg = p.getAttributeValue(Attributes.ATTACK_DAMAGE);
            double speed = p.getAttributeValue(Attributes.ATTACK_SPEED);
            return String.format(Locale.ROOT, "Damage: %.1f (crit %.1f)  Speed: %.1f", dmg, dmg * 1.5, speed);
        }
    }

    /** Какие руды чаще всего встречаются на вашей высоте. */
    public static final class OreLevelsModule extends AssistModule {
        public OreLevelsModule() {
            super("Ore Levels", "Best ores at your height", false);
        }

        @Override
        public String line() {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || mc.level == null || mc.level.dimension() != net.minecraft.world.level.Level.OVERWORLD) {
                if (mc.level != null && mc.level.dimension() == net.minecraft.world.level.Level.NETHER && mc.player != null) {
                    int y = mc.player.getBlockY();
                    return y >= 8 && y <= 22 ? "Ores: ancient debris (best Y 15)" : "Ores: debris best at Y 15";
                }
                return null;
            }
            int y = mc.player.getBlockY();
            String ores;
            if (y < -58) {
                ores = "diamond, redstone";
            } else if (y < -16) {
                ores = "diamond, redstone, lapis, gold";
            } else if (y < 0) {
                ores = "gold, lapis, iron";
            } else if (y < 32) {
                ores = "iron, copper, lapis";
            } else if (y < 80) {
                ores = "copper, coal, iron";
            } else if (y < 136) {
                ores = "coal, iron (mountains)";
            } else {
                ores = "coal, emerald, iron";
            }
            return "Ores: " + ores;
        }
    }

    /** Сколько времени ломать блок под прицелом тем, что в руке. */
    public static final class MiningTimeModule extends AssistModule {
        public MiningTimeModule() {
            super("Mining Time", "Time to break the aimed block", false);
        }

        @Override
        public String line() {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null || mc.player == null || !(mc.hitResult instanceof BlockHitResult hit)
                    || hit.getType() != HitResult.Type.BLOCK) {
                return null;
            }
            BlockState state = mc.level.getBlockState(hit.getBlockPos());
            float progress = state.getDestroyProgress(mc.player, mc.level, hit.getBlockPos());
            if (progress <= 0f) {
                return "Mine: unbreakable";
            }
            if (progress >= 1f) {
                return "Mine: instant";
            }
            int ticks = (int) Math.ceil(1f / progress);
            return String.format(Locale.ROOT, "Mine: %.2fs", ticks / 20f);
        }
    }

    /** Сколько частиц сейчас на экране. */
    public static final class ParticleCountModule extends AssistModule {
        public ParticleCountModule() {
            super("Particle Count", "How many particles are alive right now", Category.PERFORMANCE, false);
        }

        @Override
        public String line() {
            Minecraft mc = Minecraft.getInstance();
            return mc.level == null ? null : "Particles: " + mc.particleEngine.countParticles();
        }
    }

    /** Время кадра в миллисекундах: среднее и худшее за последнюю секунду. */
    public static final class FrameTimeModule extends AssistModule {
        private float avg;
        private float worst;
        private float worstShown;
        private long worstReset;

        public FrameTimeModule() {
            super("Frame Time", "Milliseconds per frame", Category.PERFORMANCE, false);
        }

        @Override
        protected void onEnable() {
            this.avg = 0;
            this.worst = this.worstShown = 0f;
            this.worstReset = System.nanoTime();
        }

        @Override
        public String line() {
            long now = System.nanoTime();
            long frame = Minecraft.getInstance().getFrameTimeNs();
            if (frame <= 0) return null;
            float ms = frame / 1_000_000f;
            this.avg = this.avg == 0 ? ms : this.avg + (ms - this.avg) * 0.05f;
            this.worst = Math.max(this.worst, ms);
            if (now - this.worstReset > 1_000_000_000L) {
                this.worstShown = this.worst;
                this.worst = 0f;
                this.worstReset = now;
            }
            return String.format(Locale.ROOT, "Frame: %.1f ms (max %.0f)", this.avg, this.worstShown > 0 ? this.worstShown : this.worst);
        }
    }

    /** Слизневый чанк (только в одиночной игре: нужен сид мира). */
    public static final class SlimeChunkModule extends AssistModule {
        public SlimeChunkModule() {
            super("Slime Chunk", "Are you in a slime chunk", false);
        }

        @Override
        public String line() {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || mc.level == null || mc.level.dimension() != net.minecraft.world.level.Level.OVERWORLD
                    || mc.getSingleplayerServer() == null) {
                return null;
            }
            long seed = mc.getSingleplayerServer().overworld().getSeed();
            int cx = mc.player.getBlockX() >> 4;
            int cz = mc.player.getBlockZ() >> 4;
            boolean slime = WorldgenRandom.seedSlimeChunk(cx, cz, seed, 987234911L).nextInt(10) == 0;
            return slime ? "Slime chunk: yes" : "Slime chunk: no";
        }
    }

    /** Сколько всего таких же предметов, как в руке, у вас в инвентаре. */
    public static final class HeldTotalModule extends AssistModule {
        public HeldTotalModule() {
            super("Held Item Total", "Total of the held item", false);
        }

        @Override
        public String line() {
            LocalPlayer p = Minecraft.getInstance().player;
            if (p == null || p.getMainHandItem().isEmpty()) {
                return null;
            }
            ItemStack held = p.getMainHandItem();
            int total = 0;
            for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
                ItemStack s = p.getInventory().getItem(i);
                if (ItemStack.isSameItemSameComponents(s, held)) {
                    total += s.getCount();
                }
            }
            return "Total: " + total + " " + held.getHoverName().getString();
        }
    }

    /** Сколько дней до полнолуния. */
    public static final class FullMoonModule extends AssistModule {
        public FullMoonModule() {
            super("Full Moon In", "Days until full moon", false);
        }

        @Override
        public String line() {
            ClientLevel level = Minecraft.getInstance().level;
            if (level == null || level.dimension() != net.minecraft.world.level.Level.OVERWORLD) {
                return null;
            }
            int phase = AssistReadings.moonPhase(level.getDefaultClockTime());
            int days = (8 - phase) % 8;
            return days == 0 ? "Full moon: tonight" : "Full moon in " + days + (days == 1 ? " day" : " days");
        }
    }

    /** Можно ли сейчас лечь спать. */
    public static final class SleepStatusModule extends AssistModule {
        public SleepStatusModule() {
            super("Sleep Status", "Can you sleep now", false);
        }

        @Override
        public String line() {
            ClientLevel level = Minecraft.getInstance().level;
            if (level == null || level.dimension() != net.minecraft.world.level.Level.OVERWORLD) {
                return null;
            }
            long t = AssistReadings.timeOfDay(level.getDefaultClockTime());
            if ((t >= 12542 && t <= 23459) || level.isThundering()) {
                return "Sleep: you can sleep";
            }
            long wait = t < 12542 ? 12542 - t : 24000 - t + 12542;
            return "Sleep in " + time(wait / 20);
        }
    }

    /** Сколько блоков вы поставили с момента включения. */
    public static final class PlacedBlocksModule extends AssistModule {
        private int placed;

        public PlacedBlocksModule() {
            super("Placed Blocks", "Blocks you placed", Category.BUILD, false);
            PlaceTracker.listen((pos, block) -> {
                if (this.isEnabled()) {
                    this.placed++;
                }
            });
        }

        @Override
        protected void onEnable() {
            this.placed = 0;
        }

        @Override
        public String line() {
            return "Placed: " + this.placed;
        }
    }

    /** Предупреждение у потолка и дна мира. */
    public static final class BuildLimitModule extends AssistModule {
        public BuildLimitModule() {
            super("Build Limit", "Warns near the height limit", Category.BUILD, false);
        }

        @Override
        public String line() {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null || mc.player == null) {
                return null;
            }
            int y = mc.player.getBlockY();
            int top = mc.level.getMaxY() - y;
            int bottom = y - mc.level.getMinY();
            if (top < 0) return "Above build limit: " + -top + " bl";
            if (bottom < 0) return "Below world bottom: " + -bottom + " bl";
            if (top <= 24) {
                return "Build limit in " + top + " bl";
            }
            if (bottom <= 12) {
                return "World bottom in " + bottom + " bl";
            }
            return null;
        }
    }

    /** Сколько здоровья снял ваш последний удар. */
    public static final class LastHitModule extends AssistModule {
        private java.lang.ref.WeakReference<LivingEntity> target = new java.lang.ref.WeakReference<>(null);
        private java.lang.ref.WeakReference<Object> hitConnection = new java.lang.ref.WeakReference<>(null);
        private float before;
        private int wait;
        private float last = -1f;
        private long shownAt;

        public LastHitModule() {
            super("Last Hit Damage", "Damage of your last hit", Category.PVP, false);
            CombatTracker.onHit((t, crit) -> {
                if (!this.isEnabled()) return;
                this.target = new java.lang.ref.WeakReference<>(t);
                this.before = t.getHealth() + t.getAbsorptionAmount();
                this.wait = 4;
            });
        }

        @Override
        public void onTick() {
            LivingEntity t = this.target.get();
            if (t != null && t.level() != Minecraft.getInstance().level) { this.target.clear(); return; }
            if (t != null && --this.wait <= 0) {
                float after = t.isDeadOrDying() ? 0f : t.getHealth() + t.getAbsorptionAmount();
                float diff = this.before - after;
                if (diff > 0.01f) {
                    this.last = diff;
                    this.hitConnection = new java.lang.ref.WeakReference<>(Minecraft.getInstance().getConnection());
                    this.shownAt = System.currentTimeMillis();
                }
                this.target.clear();
            }
        }

        @Override
        protected void onDisable() {
            this.target.clear();
            this.last = -1;
        }

        @Override
        public String line() {
            if (this.last < 0 || this.hitConnection.get() != Minecraft.getInstance().getConnection()
                    || System.currentTimeMillis() - this.shownAt > 10_000L) {
                return null;
            }
            return String.format(Locale.ROOT, "Last hit: %.1f ❤", this.last / 2f);
        }
    }

    /** Сервер не отвечает: сколько секунд нет пакетов времени. */
    public static final class ServerLagModule extends AssistModule {
        public static volatile long lastTimePacket;
        private final ServerCadence cadence = new ServerCadence();

        public ServerLagModule() {
            super("Server Lag", "Warns when the server freezes", Category.PERFORMANCE, false);
        }

        @Override
        protected void onEnable() { cadence.reset(); }

        @Override
        public void onTick() {
            Minecraft mc = Minecraft.getInstance();
            cadence.poll(mc.getConnection(), System.nanoTime(), lastTimePacket, mc.isPaused());
        }

        @Override
        public String line() {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null || mc.isPaused()) return null;
            double silent = cadence.silence(System.nanoTime());
            return silent > 2.5f ? String.format(Locale.ROOT, "Server lag: %.1fs", silent) : null;
        }

        @Override
        public int color() {
            return 0xFFFF6B6B;
        }
    }

    /** Расстояние до границы мира, когда она близко. */
    public static final class WorldBorderModule extends AssistModule {
        public WorldBorderModule() {
            super("World Border", "Distance to the world border", false);
        }

        @Override
        public String line() {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null || mc.player == null) {
                return null;
            }
            double d = mc.level.getWorldBorder().getDistanceToBorder(mc.player);
            return d < 500 ? String.format(Locale.ROOT, "Border: %.0f bl", d) : null;
        }
    }
}
