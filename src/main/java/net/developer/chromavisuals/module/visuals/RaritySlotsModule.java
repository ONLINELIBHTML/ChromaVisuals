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
    private final BooleanSetting marker = register(new BooleanSetting("Rarity Marker",
            "One to three bright corner bars for rarity, a diamond for enchanted common items", true));

    public RaritySlotsModule() {
        super("Rarity Slots", "Slot color by item rarity", Category.VISUALS, false);
        INSTANCE = this;
    }

    private static int rank(RaritySlotsModule m, ItemStack stack) {
        Rarity rarity = stack.getRarity();
        if (rarity == Rarity.UNCOMMON) return 1;
        if (rarity == Rarity.RARE) return 2;
        if (rarity == Rarity.EPIC) return 3;
        return m.enchanted.get() && stack.isEnchanted() ? 4 : 0;
    }

    public static void drawBackground(GuiGraphicsExtractor g, Slot slot) {
        RaritySlotsModule m = INSTANCE;
        if (m == null || !m.isEnabled() || !slot.hasItem()) return;

        ItemStack stack = slot.getItem();
        int rank = rank(m, stack);
        if (rank == 0) return;
        Rarity rarity = stack.getRarity();
        Integer c = rank == 4 ? ChatFormatting.LIGHT_PURPLE.getColor()
                : rarity.color() == null ? null : rarity.color().getColor();
        if (c == null) c = 0xA9C8FF;
        int rgb = c & 0xFFFFFF;
        // Keep the item silhouette and vanilla selection readable even at maximum opacity.
        int alpha = Math.round(m.opacity.get() * 2.0f);
        int light = (alpha << 24) | rgb;
        int shade = ((alpha / 4) << 24) | rgb;
        g.fillGradient(slot.x, slot.y, slot.x + 16, slot.y + 16, shade, light);
        g.fill(slot.x, slot.y, slot.x + 16, slot.y + 1, light);
    }

    /** Post-item marking: the count/durability overlay stays clear, color is not required. */
    public static void drawMarker(GuiGraphicsExtractor g, Slot slot) {
        RaritySlotsModule m = INSTANCE;
        if (m == null || !m.isEnabled() || !m.marker.get() || !slot.hasItem()) return;
        int rank = rank(m, slot.getItem());
        if (rank == 0) return;
        int x = slot.x, y = slot.y;
        int bright = 0xFFF4F5FA;
        if (rank == 4) {
            g.fill(x, y, x + 5, y + 5, 0xC0101420);
            g.fill(x + 2, y + 1, x + 3, y + 2, bright);
            g.fill(x + 1, y + 2, x + 4, y + 3, bright);
            g.fill(x + 2, y + 3, x + 3, y + 4, bright);
        } else {
            g.fill(x, y, x + rank * 2 + 1, y + 4, 0xC0101420);
            for (int i = 0; i < rank; i++) {
                g.fill(x + 1 + i * 2, y + 1, x + 2 + i * 2, y + 3, bright);
            }
        }
    }
}
