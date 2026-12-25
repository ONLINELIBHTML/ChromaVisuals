package net.developer.chromavisuals.module.assist;

import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Дополнительные информационные функции HUD. Каждая может показываться отдельной панелью
 * или в общей группе (настройка Panel) и перетаскиваться в режиме редактирования HUD.
 */
public final class ExtraInfoModules {

    private ExtraInfoModules() {
    }

    private static LocalPlayer player() {
        return Minecraft.getInstance().player;
    }

    public static final class ClockModule extends AssistModule {
        private static final DateTimeFormatter FORMAT = DateTimeFormatter.ofPattern("HH:mm:ss");

        public ClockModule() {
            super("Clock", "Real-world time on your computer", false);
        }

        @Override
        public String line() {
            return "Clock: " + LocalTime.now().format(FORMAT);
        }
    }

    public static final class WorldDayModule extends AssistModule {
        public WorldDayModule() {
            super("World Day", "Number of the current in-game day", false);
        }

        @Override
        public String line() {
            Minecraft mc = Minecraft.getInstance();
            return mc.level == null ? null : "Day: " + (AssistReadings.day(mc.level.getDefaultClockTime()) + 1);
        }
    }

    public static final class MoonPhaseModule extends AssistModule {
        private static final String[] PHASES = {"Full Moon", "Waning Gibbous", "Last Quarter", "Waning Crescent",
                "New Moon", "Waxing Crescent", "First Quarter", "Waxing Gibbous"};

        public MoonPhaseModule() {
            super("Moon Phase", "Current moon phase", false);
        }

        @Override
        public String line() {
            Minecraft mc = Minecraft.getInstance();

            if (mc.level == null) {
                return null;
            }

            int phase = AssistReadings.moonPhase(mc.level.getDefaultClockTime());
            return "Moon: " + PHASES[phase];
        }
    }

    public static final class EntityCountModule extends AssistModule {
        public EntityCountModule() {
            super("Entity Count", "Loaded entities around you", Category.PERFORMANCE, false);
        }

        @Override
        public String line() {
            Minecraft mc = Minecraft.getInstance();

            if (mc.level == null) {
                return null;
            }

            int count = 0;
            for (Entity ignored : mc.level.entitiesForRendering()) {
                count++;
            }

            return "Entities: " + count;
        }
    }

    public static final class PlayersOnlineModule extends AssistModule {
        private final net.developer.chromavisuals.api.module.BooleanSetting names = register(
                new net.developer.chromavisuals.api.module.BooleanSetting("Show Names",
                        "List the nicknames of players online under the counter", false));
        private final net.developer.chromavisuals.api.module.NumberSetting maxNames = register(
                new net.developer.chromavisuals.api.module.NumberSetting("Max Names",
                        "How many nicknames to show at most", 1, 40, 1, 10, ""));

        public PlayersOnlineModule() {
            super("Players Online", "How many players are on the server, optionally with their nicknames", false);
        }

        @Override
        public void collectLines(java.util.List<String> out) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.getConnection() == null) {
                return;
            }
            var players = mc.getConnection().getOnlinePlayers();
            out.add("Players: " + players.size());
            if (!this.names.get()) {
                return;
            }
            java.util.List<String> list = new java.util.ArrayList<>();
            for (var info : players) {
                list.add(info.getProfile().name());
            }
            list.sort(String.CASE_INSENSITIVE_ORDER);
            int max = Math.round(this.maxNames.get());
            for (int i = 0; i < list.size() && i < max; i++) {
                out.add("  " + list.get(i));
            }
            if (list.size() > max) {
                out.add("  +" + (list.size() - max));
            }
        }
    }

    public static final class ServerModule extends AssistModule {
        public ServerModule() {
            super("Server", "Server address", false);
        }

        @Override
        public String line() {
            Minecraft mc = Minecraft.getInstance();
            ServerData server = mc.getCurrentServer();
            return server == null ? "Server: singleplayer" : "Server: " + server.ip;
        }
    }

    public static final class FallDistanceModule extends AssistModule {
        public FallDistanceModule() {
            super("Fall Distance", "How far you have fallen (shown while falling)", Category.PLAYER, false);
        }

        @Override
        public String line() {
            LocalPlayer player = player();

            if (player == null || player.fallDistance < 1.0) {
                return null;
            }

            return String.format(Locale.ROOT, "Fall: %.1f bl.", player.fallDistance);
        }
    }

    public static final class VerticalSpeedModule extends AssistModule {
        public VerticalSpeedModule() {
            super("Vertical Speed", "Climbing and falling speed in blocks per second", Category.PLAYER, false);
        }

        @Override
        public String line() {
            LocalPlayer player = player();
            return player == null ? null : String.format(Locale.ROOT, "Vertical: %+.1f bl/s", player.getDeltaMovement().y * 20.0);
        }
    }

    public static final class ArmorPointsModule extends AssistModule {
        public ArmorPointsModule() {
            super("Armor Points", "Your total armor points", Category.PLAYER, false);
        }

        @Override
        public String line() {
            LocalPlayer player = player();
            return player == null ? null : "Armor: " + player.getArmorValue();
        }
    }

    public static final class ArmorDurabilityModule extends AssistModule {
        private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
        private static final String[] NAMES = {"Head", "Chest", "Legs", "Feet"};

        private final net.developer.chromavisuals.api.module.ModeSetting display = register(new net.developer.chromavisuals.api.module.ModeSetting(
                "Display", "Icons (armor picture and percent), Text (Head: 90%) or both", new String[]{"Icons", "Text", "Icons + Text"}, 0));
        private final net.developer.chromavisuals.api.module.ModeSetting value = register(new net.developer.chromavisuals.api.module.ModeSetting(
                "Value", "Percent or durability points left", new String[]{"Percent", "Points", "Both"}, 0));

        public ArmorDurabilityModule() {
            super("Armor Durability", "Durability of each armor piece", Category.PVP, false);
        }

        @Override
        public void collectLines(List<String> out) {
            LocalPlayer player = player();

            if (player == null) {
                return;
            }

            for (int i = 0; i < SLOTS.length; i++) {
                ItemStack stack = player.getItemBySlot(SLOTS[i]);

                if (stack.isEmpty() || !stack.isDamageableItem()) {
                    continue;
                }

                int max = stack.getMaxDamage();
                int left = max - stack.getDamageValue();
                int percent = max <= 0 ? 100 : Math.round(100f * left / max);
                String number = switch (this.value.index()) {
                    case 1 -> String.valueOf(left);
                    case 2 -> percent + "% (" + left + ")";
                    default -> percent + "%";
                };
                switch (this.display.index()) {
                    case 0 -> out.add(withItem(stack.getItem(), number));
                    case 2 -> out.add(withItem(stack.getItem(), NAMES[i] + ": " + number));
                    default -> out.add(NAMES[i] + ": " + number);
                }
            }
        }
    }

    public static final class PotionEffectsModule extends AssistModule {
        public PotionEffectsModule() {
            super("Potion Effects", "Active effects with time left", Category.EFFECTS, false);
        }

        @Override
        public void collectLines(List<String> out) {
            LocalPlayer player = player();

            if (player == null) {
                return;
            }

            for (MobEffectInstance effect : player.getActiveEffects()) {
                String name = effect.getEffect().value().getDisplayName().getString();
                int level = effect.getAmplifier() + 1;
                String time;

                if (effect.isInfiniteDuration()) {
                    time = "inf";
                } else {
                    int seconds = effect.getDuration() / 20;
                    time = String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60);
                }

                out.add(withIcon(net.minecraft.client.gui.Gui.getMobEffectSprite(effect.getEffect()), name + (level > 1 ? " " + level : "") + "  " + time));
            }
        }
    }

    public static final class ItemCountersModule extends AssistModule {
        private final BooleanSetting totems = register(new BooleanSetting("Totems", "Count Totems of Undying", true));
        private final BooleanSetting pearls = register(new BooleanSetting("Ender Pearls", "Count Ender Pearls", true));
        private final BooleanSetting apples = register(new BooleanSetting("Golden Apples", "Count Golden Apples (including enchanted)", true));
        private final BooleanSetting crystals = register(new BooleanSetting("End Crystals", "Count End Crystals", true));
        private final BooleanSetting bottles = register(new BooleanSetting("XP Bottles", "Count Bottles o' Enchanting", false));
        private final BooleanSetting arrows = register(new BooleanSetting("Arrows", "Count Arrows", false));
        private final BooleanSetting hideZero = register(new BooleanSetting("Hide Zero", "Hide items you do not have", false));
        private final net.developer.chromavisuals.api.module.ModeSetting display = register(new net.developer.chromavisuals.api.module.ModeSetting(
                "Display", "Text (Totems: 5), Icons (item picture and number) or both", new String[]{"Icons", "Text", "Icons + Text"}, 0));

        public ItemCountersModule() {
            super("Item Counters", "Totems, pearls, gapples you carry", Category.PVP, false);
        }

        private static int count(LocalPlayer player, Item... items) {
            int total = 0;

            for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
                ItemStack stack = player.getInventory().getItem(i);

                for (Item item : items) {
                    if (stack.is(item)) {
                        total += stack.getCount();
                    }
                }
            }

            return total;
        }

        private void add(List<String> out, boolean enabled, String label, int amount, Item icon) {
            if (enabled && (amount > 0 || !this.hideZero.get())) {
                switch (this.display.index()) {
                    case 0 -> out.add(withItem(icon, String.valueOf(amount)));
                    case 2 -> out.add(withItem(icon, label + ": " + amount));
                    default -> out.add(label + ": " + amount);
                }
            }
        }

        @Override
        public void collectLines(List<String> out) {
            LocalPlayer player = player();

            if (player == null) {
                return;
            }

            this.add(out, this.totems.get(), "Totems", count(player, Items.TOTEM_OF_UNDYING), Items.TOTEM_OF_UNDYING);
            this.add(out, this.pearls.get(), "Pearls", count(player, Items.ENDER_PEARL), Items.ENDER_PEARL);
            this.add(out, this.apples.get(), "Gapples", count(player, Items.GOLDEN_APPLE, Items.ENCHANTED_GOLDEN_APPLE), Items.GOLDEN_APPLE);
            this.add(out, this.crystals.get(), "Crystals", count(player, Items.END_CRYSTAL), Items.END_CRYSTAL);
            this.add(out, this.bottles.get(), "XP Bottles", count(player, Items.EXPERIENCE_BOTTLE), Items.EXPERIENCE_BOTTLE);
            this.add(out, this.arrows.get(), "Arrows", count(player, Items.ARROW), Items.ARROW);
        }
    }

    public static final class NearbyPlayersModule extends AssistModule {
        private final NumberSetting radius = register(new NumberSetting(
                "Radius", "Only players closer than this are listed", 16, 256, 8, 64, " bl."));
        private final NumberSetting maxLines = register(new NumberSetting(
                "Max Players", "How many players to list", 1, 12, 1, 5, ""));

        public NearbyPlayersModule() {
            super("Nearby Players", "Nearby players: distance and health", Category.ENTITIES, false);
        }

        @Override
        public void collectLines(List<String> out) {
            Minecraft mc = Minecraft.getInstance();
            LocalPlayer self = mc.player;

            if (self == null || mc.level == null) {
                return;
            }

            List<AbstractClientPlayer> players = new ArrayList<>();
            double limit = this.radius.get() * this.radius.get();

            for (AbstractClientPlayer other : mc.level.players()) {
                // только видимые игроки: список не должен подсказывать, кто за стеной или невидим
                if (other != self && !other.isSpectator() && other.distanceToSqr(self) <= limit
                        && net.developer.chromavisuals.client.LegitVisibility.canSee(other)) {
                    players.add(other);
                }
            }

            players.sort(Comparator.comparingDouble(p -> p.distanceToSqr(self)));
            int shown = Math.min(players.size(), Math.round(this.maxLines.get()));

            for (int i = 0; i < shown; i++) {
                AbstractClientPlayer p = players.get(i);
                out.add(String.format(Locale.ROOT, "%s  %.0f m  %.0f HP", p.getName().getString(),
                        Math.sqrt(p.distanceToSqr(self)), p.getHealth() + p.getAbsorptionAmount()));
            }
        }
    }
}
