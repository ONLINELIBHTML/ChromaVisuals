package net.developer.chromavisuals.module.overview;

import net.developer.chromavisuals.Translations;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.Module;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.ComposterBlock;

import java.util.List;
import java.util.Locale;
import java.util.function.BiConsumer;

/** Дополнительные строки в подсказках предметов. */
public final class TooltipPackModules {

    private TooltipPackModules() {
    }

    private static Component line(String label, String value) {
        return Component.literal(Translations.description(label) + " ").withStyle(ChatFormatting.GRAY)
                .append(Component.literal(value).withStyle(ChatFormatting.WHITE));
    }

    /** Базовый класс: регистрирует свою строку подсказки. */
    private abstract static class TooltipModule extends Module {
        TooltipModule(String name, String description) {
            super(name, description, Category.OVERVIEW, false);
            BiConsumer<ItemStack, List<Component>> add = this::append;
            ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
                if (this.isEnabled() && !stack.isEmpty()) {
                    add.accept(stack, lines);
                }
            });
        }

        abstract void append(ItemStack stack, List<Component> lines);
    }

    /** Сколько предметов переплавит это топливо. */
    public static final class FuelInfoModule extends TooltipModule {
        public FuelInfoModule() {
            super("Fuel Info", "Furnace fuel: how many items one piece smelts");
        }

        @Override
        void append(ItemStack stack, List<Component> lines) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null) {
                return;
            }
            int ticks = mc.level.fuelValues().burnDuration(stack);
            if (ticks > 0) {
                float items = ticks / 200f;
                lines.add(line("Fuel:", (items == Math.floor(items) ? String.valueOf((int) items)
                        : String.format(Locale.ROOT, "%.1f", items)) + " " + Translations.description("items")));
            }
        }
    }

    /** Шанс поднять уровень компостера. */
    public static final class CompostInfoModule extends TooltipModule {
        public CompostInfoModule() {
            super("Compost Info", "Chance that the item raises the composter level");
        }

        @Override
        void append(ItemStack stack, List<Component> lines) {
            float chance = ComposterBlock.COMPOSTABLES.getFloat(stack.getItem());
            if (chance > 0f) {
                lines.add(line("Compost:", Math.round(chance * 100) + "%"));
            }
        }
    }

    /** Сколько таких предметов у вас всего. */
    public static final class InventoryTotalModule extends TooltipModule {
        public InventoryTotalModule() {
            super("Inventory Total", "How many of this item you have in your whole inventory");
        }

        @Override
        void append(ItemStack stack, List<Component> lines) {
            LocalPlayer p = Minecraft.getInstance().player;
            if (p == null) {
                return;
            }
            int total = 0;
            for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
                ItemStack s = p.getInventory().getItem(i);
                if (s.is(stack.getItem())) {
                    total += s.getCount();
                }
            }
            if (total > 0) {
                lines.add(line("In inventory:", String.valueOf(total)));
            }
        }
    }

    /** До скольких штук складывается предмет. */
    public static final class StackSizeModule extends TooltipModule {
        public StackSizeModule() {
            super("Stack Size", "How many of this item fit in one slot");
        }

        @Override
        void append(ItemStack stack, List<Component> lines) {
            lines.add(line("Stacks to:", String.valueOf(stack.getMaxStackSize())));
        }
    }
}
