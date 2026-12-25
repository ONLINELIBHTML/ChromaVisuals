package net.developer.chromavisuals.module.assist;

import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ModeSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.WeatherData;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.lang.management.ManagementFactory;
import java.lang.management.OperatingSystemMXBean;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Ещё информационные строки. */
public final class InfoPack2Modules {

    private InfoPack2Modules() {
    }

    private static String duration(long seconds) {
        long h = seconds / 3600;
        long m = seconds / 60 % 60;
        long s = seconds % 60;
        return h > 0 ? String.format(Locale.ROOT, "%d:%02d:%02d", h, m, s) : String.format(Locale.ROOT, "%d:%02d", m, s);
    }

    /** Прогноз погоды (одиночная игра: мод видит таймеры погоды сервера). */
    public static final class WeatherForecastModule extends AssistModule {
        public WeatherForecastModule() {
            super("Weather Forecast", "When rain starts or stops", false);
        }

        @Override
        public String line() {
            MinecraftServer server = Minecraft.getInstance().getSingleplayerServer();
            if (server == null || Minecraft.getInstance().level == null) {
                return null;
            }
            WeatherData w = server.getWeatherData();
            if (w.isRaining()) {
                String rain = "Rain stops in " + duration(w.getRainTime() / 20);
                return w.isThundering() ? rain + ", thunder " + duration(w.getThunderTime() / 20) : rain;
            }
            if (w.getClearWeatherTime() > 0) {
                return "Clear for " + duration(w.getClearWeatherTime() / 20);
            }
            return "Rain in " + duration(w.getRainTime() / 20);
        }
    }

    /** Нагрузка на процессор: игра и весь компьютер. */
    public static final class CpuUsageModule extends AssistModule {
        private long lastSample;
        private boolean sampled;
        private String cached;

        public CpuUsageModule() {
            super("CPU Usage", "CPU load of the game and PC", Category.PERFORMANCE, false);
        }

        @Override
        public String line() {
            long now = System.nanoTime();
            if (!this.sampled || now - this.lastSample >= 1_000_000_000L) {
                this.sampled = true;
                this.lastSample = now;
                OperatingSystemMXBean os = ManagementFactory.getOperatingSystemMXBean();
                if (os instanceof com.sun.management.OperatingSystemMXBean bean) {
                    double game = bean.getProcessCpuLoad();
                    double all = bean.getCpuLoad();
                    this.cached = AssistReadings.cpuReading(game, all);
                }
            }
            return this.cached;
        }
    }

    /** Сколько пакетов в секунду приходит и уходит. */
    public static final class PacketsModule extends AssistModule {
        public PacketsModule() {
            super("Packets", "Network packets per second", Category.PERFORMANCE, false);
        }

        @Override
        public String line() {
            ClientPacketListener c = Minecraft.getInstance().getConnection();
            if (c == null) {
                return null;
            }
            return String.format(Locale.ROOT, "Packets: in %.0f/s, out %.0f/s",
                    c.getConnection().getAverageReceivedPackets(), c.getConnection().getAverageSentPackets());
        }
    }

    /** Сегодняшняя дата. */
    public static final class RealDateModule extends AssistModule {
        private final ModeSetting format = register(new ModeSetting("Format", "Date format", new String[]{"dd.MM.yyyy", "yyyy-MM-dd", "MM/dd/yyyy", "EEE, d MMM"}, 0));

        public RealDateModule() {
            super("Date", "Today's date", false);
        }

        @Override
        public String line() {
            return "Date: " + LocalDate.now().format(DateTimeFormatter.ofPattern(this.format.get(), Locale.ENGLISH));
        }
    }

    /** Сколько блоков вы прошли, проплыли и пролетели. */
    public static final class OdometerModule extends AssistModule {
        private Vec3 last;
        private java.lang.ref.WeakReference<LocalPlayer> previousPlayer = new java.lang.ref.WeakReference<>(null);
        private String previousDimension;
        private double walked;
        private double flown;
        private double swum;

        public OdometerModule() {
            super("Odometer", "Distance walked, swum and flown", false);
        }

        @Override
        protected void onEnable() {
            this.last = null;
            this.walked = 0;
            this.flown = 0;
            this.swum = 0;
        }

        @Override
        public void onTick() {
            LocalPlayer p = Minecraft.getInstance().player;
            if (p == null) {
                this.last = null;
                return;
            }
            String dimension = p.level().dimension().identifier().toString();
            if (this.previousPlayer.get() != p || !dimension.equals(this.previousDimension)) {
                this.last = null;
                this.previousPlayer = new java.lang.ref.WeakReference<>(p);
                this.previousDimension = dimension;
            }
            Vec3 pos = p.position();
            if (this.last != null) {
                double d = pos.distanceTo(this.last);
                if (d < 10) {
                    if (p.isFallFlying() || p.getAbilities().flying) {
                        this.flown += d;
                    } else if (p.isInWater()) {
                        this.swum += d;
                    } else {
                        this.walked += Math.sqrt((pos.x - this.last.x) * (pos.x - this.last.x) + (pos.z - this.last.z) * (pos.z - this.last.z));
                    }
                }
            }
            this.last = pos;
        }

        @Override
        public String line() {
            if (Minecraft.getInstance().player == null) {
                return null;
            }
            StringBuilder sb = new StringBuilder("Walked: ").append(Math.round(this.walked));
            if (this.swum >= 1) {
                sb.append("  Swum: ").append(Math.round(this.swum));
            }
            if (this.flown >= 1) {
                sb.append("  Flown: ").append(Math.round(this.flown));
            }
            return sb.toString();
        }
    }

    /** Когда начнут появляться фантомы (одиночная игра). */
    public static final class PhantomTimerModule extends AssistModule {
        public PhantomTimerModule() {
            super("Phantom Timer", "Time until phantoms appear", false);
        }

        @Override
        public String line() {
            Minecraft mc = Minecraft.getInstance();
            MinecraftServer server = mc.getSingleplayerServer();
            if (server == null || mc.player == null) {
                return null;
            }
            ServerPlayer sp = server.getPlayerList().getPlayer(mc.player.getUUID());
            if (sp == null) {
                return null;
            }
            int since = sp.getStats().getValue(Stats.CUSTOM.get(Stats.TIME_SINCE_REST));
            int left = 72000 - since;
            return left <= 0 ? "Phantoms: can spawn" : "Phantoms in " + duration(left / 20);
        }

        @Override
        public int color() {
            String l = this.line();
            return l != null && l.endsWith("spawn") ? 0xFFE5484D : super.color();
        }
    }

    /** Сколько не хватает до полной сытости и чем это лучше закрыть. */
    public static final class FoodNeededModule extends AssistModule {
        public FoodNeededModule() {
            super("Food Needed", "Hunger missing and the best food", false);
        }

        @Override
        public String line() {
            LocalPlayer p = Minecraft.getInstance().player;
            if (p == null || p.getAbilities().instabuild) {
                return null;
            }
            int missing = 20 - p.getFoodData().getFoodLevel();
            if (missing <= 0) {
                return null;
            }
            ItemStack best = ItemStack.EMPTY;
            int bestWaste = Integer.MAX_VALUE;
            int bestCount = 0;
            for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
                ItemStack s = p.getInventory().getItem(i);
                FoodProperties food = s.get(DataComponents.FOOD);
                if (food == null || food.nutrition() <= 0 || s.is(net.minecraft.world.item.Items.ROTTEN_FLESH) || s.is(net.minecraft.world.item.Items.SPIDER_EYE)
                        || s.is(net.minecraft.world.item.Items.POISONOUS_POTATO) || s.is(net.minecraft.world.item.Items.PUFFERFISH)) {
                    continue;
                }
                int count = Math.min(s.getCount(), Math.max(1, Math.round(missing / (float) food.nutrition())));
                int waste = Math.abs(missing - count * food.nutrition());
                if (waste < bestWaste) {
                    bestWaste = waste;
                    best = s;
                    bestCount = count;
                }
            }
            String text = "Hunger: -" + missing;
            if (!best.isEmpty()) {
                text += ", eat " + best.getHoverName().getString() + " x" + bestCount;
            }
            return text;
        }
    }

    /** Куда будет повёрнут блок, который вы ставите. */
    public static final class PlacementFacingModule extends AssistModule {
        public PlacementFacingModule() {
            super("Placement Facing", "Clicked block face and your facing direction", Category.BUILD, false);
        }

        @Override
        public String line() {
            Minecraft mc = Minecraft.getInstance();
            LocalPlayer p = mc.player;
            if (p == null || !(p.getMainHandItem().getItem() instanceof BlockItem) || !(mc.hitResult instanceof BlockHitResult hit)
                    || hit.getType() != HitResult.Type.BLOCK) {
                return null;
            }
            String side = hit.getDirection().getName();
            String facing = p.getDirection().getName();
            return "Place on " + side + ", looking " + facing;
        }
    }
}
