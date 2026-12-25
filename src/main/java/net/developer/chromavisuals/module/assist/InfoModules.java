package net.developer.chromavisuals.module.assist;

import net.developer.chromavisuals.api.module.Category;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

import java.util.List;
import java.util.Locale;

/**
 * Небольшие информационные модули, разложенные по вкладкам:
 * PERFORMANCE (FPS, Ping, Память), OVERVIEW (Свет), PLAYER (Скорость, Поворот, Состояние),
 * ITEMS (Предмет в руке, Слоты), BLOCKS (Блок под прицелом), ENTITIES (Сущность под прицелом).
 * Информация о блоке/сущности показывается только для того, на что вы
 * прямо смотрите (в пределах досягаемости) - это не ESP.
 */
public final class InfoModules {

    private InfoModules() {
    }

    public static final class FpsModule extends AssistModule {
        public FpsModule() {
            super("FPS", "Frame rate", Category.PERFORMANCE, false);
        }

        @Override
        public String line() {
            return "FPS: " + Minecraft.getInstance().getFps();
        }
    }

    public static final class PingModule extends AssistModule {
        public PingModule() {
            super("Ping", "Latency to the server", Category.PERFORMANCE, false);
        }

        @Override
        public String line() {
            Minecraft mc = Minecraft.getInstance();

            if (mc.player == null || mc.getConnection() == null) {
                return null;
            }

            var info = mc.getConnection().getPlayerInfo(mc.player.getUUID());
            return info == null ? "Ping: -" : "Ping: " + info.getLatency() + " ms";
        }
    }

    public static final class MemoryModule extends AssistModule {
        public MemoryModule() {
            super("Memory", "Game memory usage", Category.PERFORMANCE, false);
        }

        @Override
        public String line() {
            Runtime rt = Runtime.getRuntime();
            long used = (rt.totalMemory() - rt.freeMemory()) >> 20;
            long max = rt.maxMemory() >> 20;
            return "Memory: " + used + "/" + max + " MiB";
        }
    }

    public static final class LightLevelModule extends AssistModule {
        public LightLevelModule() {
            super("Light Level", "Light level where you stand", Category.OVERVIEW, false);
        }

        @Override
        public String line() {
            Minecraft mc = Minecraft.getInstance();

            if (mc.player == null || mc.level == null) {
                return null;
            }

            BlockPos pos = mc.player.blockPosition();
            int block = mc.level.getBrightness(LightLayer.BLOCK, pos);
            int sky = mc.level.getBrightness(LightLayer.SKY, pos);

            String text = "Light: block " + block + ", sky " + sky;
            return block == 0 && sky <= 7 ? text + " (mobs can spawn)" : text;
        }
    }

    public static final class SpeedModule extends AssistModule {
        public SpeedModule() {
            super("Speed", "Horizontal speed in blocks per second", Category.PLAYER, false);
        }

        @Override
        public String line() {
            Minecraft mc = Minecraft.getInstance();

            if (mc.player == null) {
                return null;
            }

            double speed = mc.player.getDeltaMovement().horizontalDistance() * 20.0;
            return String.format(Locale.ROOT, "Speed: %.2f bl/s", speed);
        }
    }

    public static final class RotationModule extends AssistModule {
        public RotationModule() {
            super("Rotation", "Yaw and pitch", Category.PLAYER, false);
        }

        @Override
        public String line() {
            Minecraft mc = Minecraft.getInstance();

            if (mc.player == null) {
                return null;
            }

            float yaw = mc.player.getYRot() % 360.0f;
            if (yaw > 180.0f) {
                yaw -= 360.0f;
            } else if (yaw < -180.0f) {
                yaw += 360.0f;
            }

            return String.format(Locale.ROOT, "Yaw: %.1f  Pitch: %.1f", yaw, mc.player.getXRot());
        }
    }

    public static final class PlayerStateModule extends AssistModule {
        public PlayerStateModule() {
            super("Player State", "On ground / sprinting / sneaking", Category.PLAYER, false);
        }

        @Override
        public String line() {
            Minecraft mc = Minecraft.getInstance();

            if (mc.player == null) {
                return null;
            }

            return "State: " + (mc.player.onGround() ? "on ground" : "airborne")
                    + (mc.player.isSprinting() ? ", sprinting" : "")
                    + (mc.player.isShiftKeyDown() ? ", sneaking" : "");
        }
    }

    public static final class HeldItemModule extends AssistModule {
        public HeldItemModule() {
            super("Held Item", "Name, count and durability", Category.PVP, false);
        }

        @Override
        public String line() {
            Minecraft mc = Minecraft.getInstance();

            if (mc.player == null) {
                return null;
            }

            ItemStack stack = mc.player.getMainHandItem();

            if (stack.isEmpty()) {
                return "Holding: nothing";
            }

            String text = "Holding: " + stack.getHoverName().getString() + " x" + stack.getCount();

            if (stack.isDamageableItem()) {
                int max = stack.getMaxDamage();
                int left = max - stack.getDamageValue();
                text += String.format(Locale.ROOT, " | durability %d/%d (%d%%)", left, max, AssistReadings.durabilityPercent(left, max));
            }

            return text;
        }
    }

    public static final class FreeSlotsModule extends AssistModule {
        public FreeSlotsModule() {
            super("Free Slots", "How many inventory slots are free", Category.ITEMS, false);
        }

        @Override
        public String line() {
            Minecraft mc = Minecraft.getInstance();

            if (mc.player == null) {
                return null;
            }

            var inventory = mc.player.getInventory();
            int free = 0;

            for (int i = 0; i < 36; i++) {
                if (inventory.getItem(i).isEmpty()) {
                    free++;
                }
            }

            return "Slots: free " + free + " of 36 (used " + (36 - free) * 100 / 36 + "%)";
        }
    }

    public static final class BlockInfoModule extends AssistModule {
        public BlockInfoModule() {
            super("Block Info", "Name, ID, position, distance and hardness", Category.BLOCKS, false);
        }

        @Override
        public void collectLines(List<String> out) {
            Minecraft mc = Minecraft.getInstance();

            if (mc.level == null || mc.player == null) {
                return;
            }

            HitResult hit = mc.hitResult;

            if (!(hit instanceof BlockHitResult blockHit) || hit.getType() != HitResult.Type.BLOCK) {
                return;
            }

            BlockPos pos = blockHit.getBlockPos();
            BlockState state = mc.level.getBlockState(pos);

            double dist = Math.sqrt(mc.player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5));
            float hardness = state.getDestroySpeed(mc.level, pos);

            out.add("Block: " + state.getBlock().getName().getString());
            out.add("ID: " + BuiltInRegistries.BLOCK.getKey(state.getBlock()));
            out.add(String.format(Locale.ROOT, "Position: %d, %d, %d", pos.getX(), pos.getY(), pos.getZ()));
            out.add(String.format(Locale.ROOT, "Distance: %.1f bl.", dist));
            out.add("Hardness: " + (hardness < 0 ? "unbreakable" : String.format(Locale.ROOT, "%.1f", hardness)));
            out.add("Tool required: " + (state.requiresCorrectToolForDrops() ? "yes" : "no"));
        }
    }

    public static final class EntityInfoModule extends AssistModule {
        public EntityInfoModule() {
            super("Entity Info", "Name, type, health and distance", Category.ENTITIES, false);
        }

        @Override
        public void collectLines(List<String> out) {
            Minecraft mc = Minecraft.getInstance();

            if (mc.player == null) {
                return;
            }

            HitResult hit = mc.hitResult;

            if (!(hit instanceof EntityHitResult entityHit)) {
                return;
            }

            Entity entity = entityHit.getEntity();

            out.add("Entity: " + entity.getName().getString());
            out.add("Type: " + entity.getType().getDescription().getString());

            if (entity instanceof LivingEntity living) {
                out.add(String.format(Locale.ROOT, "Health: %.1f / %.1f", living.getHealth(), living.getMaxHealth()));
            }

            out.add(String.format(Locale.ROOT, "Distance: %.1f bl.", mc.player.distanceTo(entity)));
        }
    }
}