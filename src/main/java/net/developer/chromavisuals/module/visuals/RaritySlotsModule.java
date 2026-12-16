package net.developer.chromavisuals.module.visuals;

import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;

/** Цветной фон под редкими предметами в инвентаре и сундуках. */
public class RaritySlotsModule extends Module {

    public static RaritySlotsModule INSTANCE;

    private final NumberSetting opacity = register(new NumberSetting("Opacity", "How bright the background is", 10, 100, 5, 45, "%"));
    private final BooleanSetting enchanted = register(new BooleanSetting("Enchanted Items", "Also mark enchanted common items", true));

    public RaritySlotsModule() {
        super("Rarity Slots", "Colored slot background under rare and enchanted items", Category.VISUALS, false);
        INSTANCE = this;
    }

    public static void drawBackground(GuiGraphicsExtractor g, Slot slot) {
        RaritySlotsModule m = INSTANCE;
        if (m == null || !m.isEnabled() || !slot.hasItem()) {
            return;
        }
        ItemStack stack = slot.getItem();
        Rarity rarity = stack.getRarity();
        int rgb;
        if (rarity != Rarity.COMMON && rarity.color() != null && rarity.color().getColor() != null) {
            rgb = rarity.color().getColor();
        } else if (m.enchanted.get() && stack.isEnchanted()) {
            rgb = ChatFormatting.LIGHT_PURPLE.getColor();
        } else {
            return;
        }
        int alpha = Math.round(m.opacity.get() * 2.55f);
        int top = (alpha << 24) | rgb;
        int bottom = ((alpha / 3) << 24) | rgb;
        g.fillGradient(slot.x, slot.y, slot.x + 16, slot.y + 16, bottom, top);
    }
}
