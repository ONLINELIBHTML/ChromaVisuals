package net.developer.chromavisuals.module.assist;

import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.fabricmc.fabric.api.event.client.player.ClientPlayerBlockBreakEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.ComparatorMode;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Locale;

/** Строки для фермы, редстоуна и шахты. */
public final class WorkInfoModules {

    private WorkInfoModules() {
    }

    private static BlockState lookedAt() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) {
            return null;
        }
        return mc.level.getBlockState(hit.getBlockPos());
    }

    /** Сила сигнала, задержка повторителя и режим компаратора у блока под прицелом. */
    public static final class RedstoneInfoModule extends AssistModule {
        public RedstoneInfoModule() {
            super("Redstone Info", "Redstone power and modes", false);
        }

        @Override
        public String line() {
            BlockState state = lookedAt();
            if (state == null) {
                return null;
            }
            StringBuilder sb = new StringBuilder();
            if (state.hasProperty(BlockStateProperties.POWER)) {
                sb.append("Power: ").append(state.getValue(BlockStateProperties.POWER));
            }
            if (state.hasProperty(BlockStateProperties.DELAY)) {
                append(sb, "Delay: " + state.getValue(BlockStateProperties.DELAY) + (state.getValue(BlockStateProperties.DELAY) == 1 ? " tick" : " ticks"));
            }
            if (state.hasProperty(BlockStateProperties.MODE_COMPARATOR)) {
                append(sb, state.getValue(BlockStateProperties.MODE_COMPARATOR) == ComparatorMode.SUBTRACT ? "Subtract" : "Compare");
            }
            if (state.hasProperty(BlockStateProperties.POWERED) && sb.isEmpty()) {
                sb.append(state.getValue(BlockStateProperties.POWERED) ? "Powered" : "Not powered");
            }
            return sb.isEmpty() ? null : sb.toString();
        }

        private static void append(StringBuilder sb, String s) {
            if (!sb.isEmpty()) {
                sb.append("  ");
            }
            sb.append(s);
        }
    }

    /** Насколько выросло растение под прицелом. */
    public static final class CropGrowthModule extends AssistModule {
        public CropGrowthModule() {
            super("Crop Growth", "How grown a crop is", false);
        }

        @Override
        public String line() {
            BlockState state = lookedAt();
            if (state == null || state.is(Blocks.CACTUS) || state.is(Blocks.SUGAR_CANE) || state.is(Blocks.KELP)
                    || state.is(Blocks.BAMBOO) || state.is(BlockTags.FIRE)) {
                // у этих "age" - внутренний счётчик, а не стадия роста
                return null;
            }
            for (Property<?> prop : state.getProperties()) {
                if (prop instanceof IntegerProperty age && "age".equals(prop.getName())) {
                    int max = 0;
                    for (int v : age.getPossibleValues()) {
                        max = Math.max(max, v);
                    }
                    if (max <= 0) {
                        return null;
                    }
                    int cur = state.getValue(age);
                    if (cur >= max) {
                        return "Crop: ready";
                    }
                    return "Crop: " + Math.round(cur * 100f / max) + "% (" + cur + "/" + max + ")";
                }
            }
            return null;
        }
    }

    /** Сколько руды вы накопали с момента включения. */
    public static final class MiningStatsModule extends AssistModule {
        private static MiningStatsModule instance;
        private static boolean registered;

        private final BooleanSetting showRate = register(new BooleanSetting("Show Rate", "Blocks per minute", true));
        private int blocks;
        private int coal;
        private int iron;
        private int copper;
        private int gold;
        private int redstone;
        private int lapis;
        private int diamonds;
        private int emeralds;
        private int debris;
        private long started;

        public MiningStatsModule() {
            super("Mining Stats", "Ores and blocks you mined", false);
            instance = this;
            if (!registered) {
                registered = true;
                ClientPlayerBlockBreakEvents.AFTER.register((level, player, pos, state) -> {
                    if (instance != null && instance.isEnabled()) {
                        instance.count(state);
                    }
                });
            }
        }

        @Override
        public void onEnable() {
            this.blocks = this.coal = this.iron = this.copper = this.gold = 0;
            this.redstone = this.lapis = this.diamonds = this.emeralds = this.debris = 0;
            this.started = System.currentTimeMillis();
        }

        private void count(BlockState s) {
            this.blocks++;
            if (s.is(BlockTags.COAL_ORES)) {
                this.coal++;
            } else if (s.is(BlockTags.IRON_ORES)) {
                this.iron++;
            } else if (s.is(BlockTags.COPPER_ORES)) {
                this.copper++;
            } else if (s.is(BlockTags.GOLD_ORES)) {
                this.gold++;
            } else if (s.is(BlockTags.REDSTONE_ORES)) {
                this.redstone++;
            } else if (s.is(BlockTags.LAPIS_ORES)) {
                this.lapis++;
            } else if (s.is(BlockTags.DIAMOND_ORES)) {
                this.diamonds++;
            } else if (s.is(BlockTags.EMERALD_ORES)) {
                this.emeralds++;
            } else if (s.is(Blocks.ANCIENT_DEBRIS)) {
                this.debris++;
            }
        }

        @Override
        public void collectLines(List<String> out) {
            String head = "Mined: " + this.blocks;
            if (this.showRate.get()) {
                float min = Math.max(1f / 60f, (System.currentTimeMillis() - this.started) / 60000f);
                head += String.format(Locale.ROOT, this.blocks / min < 10 ? " (%.1f/min)" : " (%.0f/min)", this.blocks / min);
            }
            out.add(head);
            StringBuilder ores = new StringBuilder();
            add(ores, "Diamond", this.diamonds);
            add(ores, "Debris", this.debris);
            add(ores, "Emerald", this.emeralds);
            add(ores, "Gold", this.gold);
            add(ores, "Iron", this.iron);
            add(ores, "Copper", this.copper);
            add(ores, "Redstone", this.redstone);
            add(ores, "Lapis", this.lapis);
            add(ores, "Coal", this.coal);
            if (!ores.isEmpty()) {
                out.add(ores.toString());
            }
        }

        private static void add(StringBuilder sb, String name, int n) {
            if (n <= 0) {
                return;
            }
            if (!sb.isEmpty()) {
                sb.append(" ");
            }
            sb.append(name).append(' ').append(n);
        }
    }

    /** Сколько вы стоите без дела. */
    public static final class AfkTimerModule extends AssistModule {
        private final NumberSetting after = register(new NumberSetting("Show After", "Seconds without moving before the timer shows up", 5, 120, 5, 15, "s"));
        private Vec3 lastPos;
        private java.lang.ref.WeakReference<LocalPlayer> previousPlayer = new java.lang.ref.WeakReference<>(null);
        private float lastYaw;
        private float lastPitch;
        private long lastActive = System.nanoTime();

        public AfkTimerModule() {
            super("AFK Timer", "How long you have been standing still", false);
        }

        @Override
        public void onTick() {
            LocalPlayer p = Minecraft.getInstance().player;
            if (p == null) {
                return;
            }
            Vec3 pos = p.position();
            if (this.previousPlayer.get() != p) {
                this.previousPlayer = new java.lang.ref.WeakReference<>(p);
                this.lastPos = null;
            }
            if (this.lastPos == null || pos.distanceToSqr(this.lastPos) > 0.0004 || Math.abs(p.getYRot() - this.lastYaw) > 0.5f
                    || Math.abs(p.getXRot() - this.lastPitch) > 0.5f || p.swinging || p.isUsingItem()
                    || Minecraft.getInstance().screen != null) {
                this.lastActive = System.nanoTime();
            }
            this.lastPos = pos;
            this.lastYaw = p.getYRot();
            this.lastPitch = p.getXRot();
        }

        @Override
        protected void onEnable() {
            this.lastPos = null;
            this.lastActive = System.nanoTime();
        }

        @Override
        public String line() {
            if (this.lastPos == null) return null;
            long idle = (System.nanoTime() - this.lastActive) / 1_000_000_000L;
            if (idle < this.after.get()) {
                return null;
            }
            return "AFK: " + idle / 60 + ":" + String.format(Locale.ROOT, "%02d", idle % 60);
        }
    }

    /** Каким инструментом лучше ломать блок под прицелом и какой нужен уровень. */
    public static final class BestToolModule extends AssistModule {
        public BestToolModule() {
            super("Best Tool", "Best tool for the aimed block", false);
        }

        @Override
        public String line() {
            BlockState state = lookedAt();
            if (state == null) {
                return null;
            }
            String tool;
            if (state.is(BlockTags.MINEABLE_WITH_PICKAXE)) {
                tool = "Pickaxe";
            } else if (state.is(BlockTags.MINEABLE_WITH_AXE)) {
                tool = "Axe";
            } else if (state.is(BlockTags.MINEABLE_WITH_SHOVEL)) {
                tool = "Shovel";
            } else if (state.is(BlockTags.MINEABLE_WITH_HOE)) {
                tool = "Hoe";
            } else if (state.is(BlockTags.LEAVES) || state.is(BlockTags.WOOL) || state.is(Blocks.COBWEB)) {
                tool = "Shears";
            } else {
                tool = "Any";
            }
            String tier = "";
            if (state.is(BlockTags.NEEDS_DIAMOND_TOOL)) {
                tier = " (diamond+)";
            } else if (state.is(BlockTags.NEEDS_IRON_TOOL)) {
                tier = " (iron+)";
            } else if (state.is(BlockTags.NEEDS_STONE_TOOL)) {
                tier = " (stone+)";
            }
            return "Tool: " + tool + tier;
        }
    }

    /** Уровень опыта и сколько осталось до следующего. */
    public static final class XpInfoModule extends AssistModule {
        public XpInfoModule() {
            super("XP Info", "XP until the next level", false);
        }

        @Override
        public String line() {
            LocalPlayer p = Minecraft.getInstance().player;
            if (p == null) {
                return null;
            }
            int need = p.getXpNeededForNextLevel();
            int have = Math.round(p.experienceProgress * need);
            return "XP: lvl " + p.experienceLevel + "  " + have + "/" + need + " (" + Math.round(p.experienceProgress * 100) + "%)";
        }
    }

    /** Дальномер: расстояние до блока в центре экрана, до 256 блоков. */
    public static final class RangefinderModule extends AssistModule {
        private String cached;
        private int age;
        private java.lang.ref.WeakReference<LocalPlayer> sampledPlayer = new java.lang.ref.WeakReference<>(null);
        private String sampledDimension;

        @Override
        protected void onEnable() { this.age = 0; }

        public RangefinderModule() {
            super("Rangefinder", "Distance to the aimed block", false);
        }

        @Override
        public String line() {
            Minecraft mc = Minecraft.getInstance();
            LocalPlayer p = mc.player;
            if (p == null || mc.level == null) {
                return null;
            }
            String dimension = mc.level.dimension().identifier().toString();
            if (this.sampledPlayer.get() != p || !dimension.equals(this.sampledDimension)) {
                this.age = 0;
                this.sampledPlayer = new java.lang.ref.WeakReference<>(p);
                this.sampledDimension = dimension;
            }
            if (this.age-- > 0) {
                return this.cached;
            }
            this.age = 3;
            Vec3 eye = p.getEyePosition();
            Vec3 end = eye.add(p.getViewVector(1f).scale(256));
            BlockHitResult hit = mc.level.clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, p));
            this.cached = hit.getType() == HitResult.Type.MISS ? "Distance: -"
                    : String.format(Locale.ROOT, "Distance: %.1f bl", hit.getLocation().distanceTo(eye));
            return this.cached;
        }
    }
}
