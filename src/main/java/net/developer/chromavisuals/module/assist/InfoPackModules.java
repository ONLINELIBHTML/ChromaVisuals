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
            super("Climate", "Biome temperature and whether rain or snow falls here", false);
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
            super("Armor Stats", "Armor points, toughness and how much damage your armor blocks", Category.PVP, false);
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
            super("Attack Damage", "Damage and attack speed of what you hold, crit damage too", Category.PVP, false);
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
            super("Ore Levels", "Which ores are most common at your height (overworld)", false);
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
            super("Mining Time", "How long it takes to break the block you look at with what you hold", false);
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
        private long last;
        private float avg = 16f;
        private float worst;
        private float worstShown;
        private long worstReset;

        public FrameTimeModule() {
            super("Frame Time", "Milliseconds per frame: average and the worst frame in the last second", Category.PERFORMANCE, false);
        }

        @Override
        public String line() {
            long now = System.nanoTime();
            if (this.last != 0) {
                float ms = (now - this.last) / 1_000_000f;
                this.avg += (ms - this.avg) * 0.05f;
                this.worst = Math.max(this.worst, ms);
            }
            this.last = now;
            if (now - this.worstReset > 1_000_000_000L) {
                this.worstShown = this.worst;
                this.worst = 0f;
                this.worstReset = now;
            }
            return String.format(Locale.ROOT, "Frame: %.1f ms (max %.0f)", this.avg, this.worstShown);
        }
    }

    /** Слизневый чанк (только в одиночной игре: нужен сид мира). */
    public static final class SlimeChunkModule extends AssistModule {
        public SlimeChunkModule() {
            super("Slime Chunk", "Whether you stand in a slime chunk (singleplayer only, needs the world seed)", false);
        }

        @Override
        public String line() {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || mc.getSingleplayerServer() == null) {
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
            super("Held Item Total", "How many of the item in your hand you have in the whole inventory", false);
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
            super("Full Moon In", "Days until the next full moon (more slimes in swamps)", false);
        }

        @Override
        public String line() {
            ClientLevel level = Minecraft.getInstance().level;
            if (level == null || level.dimension() != net.minecraft.world.level.Level.OVERWORLD) {
                return null;
            }
            int phase = (int) ((level.getDefaultClockTime() / 24000L) % 8L);
            int days = (8 - phase) % 8;
            return days == 0 ? "Full moon: tonight" : "Full moon in " + days + (days == 1 ? " day" : " days");
        }
    }

    /** Можно ли сейчас лечь спать. */
    public static final class SleepStatusModule extends AssistModule {
        public SleepStatusModule() {
            super("Sleep Status", "Whether you can sleep now or how long until you can", false);
        }

        @Override
        public String line() {
            ClientLevel level = Minecraft.getInstance().level;
            if (level == null || level.dimension() != net.minecraft.world.level.Level.OVERWORLD) {
                return null;
            }
            long t = level.getDefaultClockTime() % 24000L;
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
            super("Placed Blocks", "How many blocks you placed since turning it on", Category.BUILD, false);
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
            super("Build Limit", "Shows how close you are to the top or bottom of the world when it gets near", Category.BUILD, false);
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
        private LivingEntity target;
        private float before;
        private int wait;
        private float last = -1f;
        private long shownAt;

        public LastHitModule() {
            super("Last Hit Damage", "How much health your last hit took from the target", Category.PVP, false);
            CombatTracker.onHit((t, crit) -> {
                this.target = t;
                this.before = t.getHealth() + t.getAbsorptionAmount();
                this.wait = 4;
            });
        }

        @Override
        public void onTick() {
            if (this.target != null && --this.wait <= 0) {
                float after = this.target.isDeadOrDying() ? 0f : this.target.getHealth() + this.target.getAbsorptionAmount();
                float diff = this.before - after;
                if (diff > 0.01f) {
                    this.last = diff;
                    this.shownAt = System.currentTimeMillis();
                }
                this.target = null;
            }
        }

        @Override
        public String line() {
            if (this.last < 0 || System.currentTimeMillis() - this.shownAt > 10_000L) {
                return null;
            }
            return String.format(Locale.ROOT, "Last hit: %.1f ❤", this.last / 2f);
        }
    }

    /** Сервер не отвечает: сколько секунд нет пакетов времени. */
    public static final class ServerLagModule extends AssistModule {
        public static volatile long lastTimePacket;

        public ServerLagModule() {
            super("Server Lag", "Warns when the server stops responding and shows for how long", Category.PERFORMANCE, false);
        }

        @Override
        public String line() {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null || lastTimePacket == 0) {
                return null;
            }
            float silent = (System.nanoTime() - lastTimePacket) / 1e9f;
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
            super("World Border", "Distance to the world border when it is closer than 500 blocks", false);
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
