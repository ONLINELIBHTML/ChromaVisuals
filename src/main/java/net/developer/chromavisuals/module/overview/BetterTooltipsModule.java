package net.developer.chromavisuals.module.overview;

import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.Module;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;

import java.util.Locale;

/** Полезные строки в подсказке предмета: прочность, сытость, стоимость ремонта. */
public class BetterTooltipsModule extends Module {

    private final BooleanSetting durability = register(new BooleanSetting("Durability", "Durability left as numbers and percent", true));
    private final BooleanSetting food = register(new BooleanSetting("Food Values", "How much hunger and saturation food restores", true));
    private final BooleanSetting repair = register(new BooleanSetting("Repair Cost", "Anvil repair cost of the item", true));

    public BetterTooltipsModule() {
        super("Better Tooltips", "Durability, food values and repair cost in item tooltips", Category.OVERVIEW, false);
        ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
            if (this.isEnabled()) {
                this.add(stack, flag.isAdvanced(), lines);
            }
        });
    }

    private void add(ItemStack stack, boolean advanced, java.util.List<Component> lines) {
        if (this.durability.get() && stack.isDamageableItem() && !advanced) {
            int max = stack.getMaxDamage();
            int left = max - stack.getDamageValue();
            float frac = max <= 0 ? 0 : (float) left / max;
            ChatFormatting color = frac > 0.5f ? ChatFormatting.GREEN : frac > 0.2f ? ChatFormatting.YELLOW : ChatFormatting.RED;
            lines.add(Component.literal("Durability: ").withStyle(ChatFormatting.GRAY)
                    .append(Component.literal(left + " / " + max + " (" + Math.round(frac * 100) + "%)").withStyle(color)));
        }
        FoodProperties foodProps = stack.get(DataComponents.FOOD);
        if (this.food.get() && foodProps != null) {
            lines.add(Component.literal("Food: ").withStyle(ChatFormatting.GRAY)
                    .append(Component.literal(String.format(Locale.ROOT, "+%d hunger, +%.1f saturation",
                            foodProps.nutrition(), foodProps.saturation())).withStyle(ChatFormatting.GOLD)));
        }
        Integer cost = stack.get(DataComponents.REPAIR_COST);
        if (this.repair.get() && cost != null && cost > 0) {
            lines.add(Component.literal("Repair cost: ").withStyle(ChatFormatting.GRAY)
                    .append(Component.literal(cost + " levels").withStyle(cost >= 30 ? ChatFormatting.RED : ChatFormatting.AQUA)));
        }
    }
}
