package net.developer.chromavisuals.module.assist;

import net.developer.chromavisuals.api.module.Category;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

import java.util.List;
import java.util.Locale;

/** Ещё строки для информационных панелей. */
public final class MoreInfoModules {

    private MoreInfoModules() {
    }

    /** Куда ставить портал: координаты в другом измерении (Незер = Верхний мир / 8). */
    public static final class PortalCoordsModule extends AssistModule {
        public PortalCoordsModule() {
            super("Portal Coords", "Matching coordinates in the other dimension for linking nether portals", false);
        }

        @Override
        public String line() {
            Minecraft mc = Minecraft.getInstance();
            LocalPlayer p = mc.player;
            if (p == null || mc.level == null) {
                return null;
            }
            if (mc.level.dimension() == Level.NETHER) {
                return "Overworld: " + Math.round(p.getX() * 8) + ", " + Math.round(p.getZ() * 8);
            }
            if (mc.level.dimension() == Level.OVERWORLD) {
                return "Nether: " + Math.round(p.getX() / 8) + ", " + Math.round(p.getZ() / 8);
            }
            return null;
        }
    }

    /** Сколько осталось до ночи (когда появляются мобы) или до утра. */
    public static final class DayNightTimerModule extends AssistModule {
        public DayNightTimerModule() {
            super("Day/Night Timer", "Real time left until night (mobs spawn) or until morning", false);
        }

        @Override
        public String line() {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null || mc.level.dimension() != Level.OVERWORLD) {
                return null;
            }
            long t = mc.level.getDefaultClockTime() % 24000L;
            // ночь для мобов: 13000..23000
            if (t < 13000) {
                return "Night in: " + format((13000 - t) / 20);
            }
            if (t < 23000) {
                return "Morning in: " + format((23000 - t) / 20);
            }
            return "Night in: " + format((24000 - t + 13000) / 20);
        }

        private static String format(long seconds) {
            return seconds / 60 + ":" + String.format(Locale.ROOT, "%02d", seconds % 60);
        }
    }

    /** Секундомер: идёт, пока функция включена. Клавиша функции - старт/стоп. */
    public static final class StopwatchModule extends AssistModule {
        private long started;

        public StopwatchModule() {
            super("Stopwatch", "Counts time while it is on: bind a key to start and stop it", false);
        }

        @Override
        protected void onEnable() {
            this.started = System.currentTimeMillis();
        }

        @Override
        public String line() {
            long ms = System.currentTimeMillis() - this.started;
            long s = ms / 1000;
            return String.format(Locale.ROOT, "Stopwatch: %d:%02d.%d", s / 60, s % 60, (ms % 1000) / 100);
        }
    }

    /** Во время полёта на элитрах: скорость, высота, прочность крыльев и запас фейерверков. */
    public static final class ElytraInfoModule extends AssistModule {
        public ElytraInfoModule() {
            super("Elytra Info", "While gliding: speed, height, elytra durability and rockets left", Category.PLAYER, false);
        }

        @Override
        public void collectLines(List<String> out) {
            LocalPlayer p = Minecraft.getInstance().player;
            if (p == null || !p.isFallFlying()) {
                return;
            }
            double speed = p.getDeltaMovement().length() * 20;
            out.add(String.format(Locale.ROOT, "Flight: %.1f bl/s", speed));
            out.add("Height: " + p.getBlockY());
            ItemStack chest = p.getItemBySlot(EquipmentSlot.CHEST);
            if (chest.isDamageableItem()) {
                int left = chest.getMaxDamage() - chest.getDamageValue();
                out.add("Elytra: " + left + " / " + chest.getMaxDamage());
            }
            int rockets = 0;
            for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
                ItemStack s = p.getInventory().getItem(i);
                if (s.is(Items.FIREWORK_ROCKET)) {
                    rockets += s.getCount();
                }
            }
            out.add("Rockets: " + rockets);
        }
    }

    /** Скорость, прыжок и здоровье лошади, на которой вы сидите или на которую смотрите. */
    public static final class HorseStatsModule extends AssistModule {
        public HorseStatsModule() {
            super("Horse Stats", "Speed, jump height and health of the horse you ride or look at", Category.ENTITIES, false);
        }

        @Override
        public void collectLines(List<String> out) {
            Minecraft mc = Minecraft.getInstance();
            LocalPlayer p = mc.player;
            if (p == null) {
                return;
            }
            AbstractHorse horse = null;
            if (p.getVehicle() instanceof AbstractHorse h) {
                horse = h;
            } else {
                Entity look = mc.crosshairPickEntity;
                if (look instanceof AbstractHorse h) {
                    horse = h;
                }
            }
            if (horse == null) {
                return;
            }
            double speed = horse.getAttributeValue(Attributes.MOVEMENT_SPEED) * 42.16;
            double jump = horse.getAttributeValue(Attributes.JUMP_STRENGTH);
            // высота прыжка по формуле из вики
            double height = -0.1817584952 * jump * jump * jump + 3.689713992 * jump * jump + 2.128599134 * jump - 0.343930367;
            out.add(String.format(Locale.ROOT, "Horse speed: %.1f bl/s", speed));
            out.add(String.format(Locale.ROOT, "Horse jump: %.1f bl.", height));
            out.add(String.format(Locale.ROOT, "Horse health: %.0f / %.0f", horse.getHealth(), horse.getMaxHealth()));
        }
    }
}
