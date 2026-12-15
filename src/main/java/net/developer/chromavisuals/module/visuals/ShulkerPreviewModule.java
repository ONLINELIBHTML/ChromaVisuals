package net.developer.chromavisuals.module.visuals;

import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.client.ModFont;
import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.ShulkerBoxBlock;

/**
 * Предпросмотр шалкера: при наведении на шалкер-бокс в любом инвентаре рядом показывается сетка
 * 9x3 с его содержимым. Рисует миксин ContainerTooltipMixin (после обычной подсказки).
 */
public class ShulkerPreviewModule extends Module {

    public static ShulkerPreviewModule INSTANCE;

    private static final int SLOT = 18;
    private static final int PAD = 6;
    private static final int TITLE = 14;

    public ShulkerPreviewModule() {
        super("Shulker Preview", "Hover a shulker box in any inventory to see everything inside it",
                Category.VISUALS, false);
        INSTANCE = this;
    }

    /** Вызывается миксином после отрисовки подсказки контейнера. */
    public static void render(GuiGraphicsExtractor g, Slot hovered, int mouseX, int mouseY) {
        ShulkerPreviewModule module = INSTANCE;

        if (module == null || !module.isEnabled() || hovered == null || !hovered.hasItem()) {
            return;
        }

        ItemStack stack = hovered.getItem();

        if (!(stack.getItem() instanceof BlockItem blockItem) || !(blockItem.getBlock() instanceof ShulkerBoxBlock)) {
            return;
        }

        ItemContainerContents contents = stack.get(DataComponents.CONTAINER);

        if (contents == null) {
            return;
        }

        NonNullList<ItemStack> items = NonNullList.withSize(27, ItemStack.EMPTY);
        contents.copyInto(items);

        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;
        int screenW = mc.getWindow().getGuiScaledWidth();
        int screenH = mc.getWindow().getGuiScaledHeight();

        int width = 9 * SLOT + PAD * 2;
        int height = 3 * SLOT + PAD * 2 + TITLE;

        // Над курсором - так предпросмотр не перекрывает обычную подсказку, которая идёт вправо-вниз
        int x = Math.max(4, Math.min(screenW - width - 4, mouseX - width / 2));
        int y = mouseY - height - 14;

        if (y < 4) {
            y = Math.min(screenH - height - 4, mouseY + 28);
        }

        g.nextStratum();
        UiTheme.rrect(g, x, y, width, height, 6, 0xF0101320);
        UiTheme.rrectBorder(g, x, y, width, height, 6, UiTheme.withAlpha(UiTheme.accent(), 0.8f));

        ModFont.draw(g, font, stack.getHoverName().getString(), x + PAD, y + 5, 0xFFE8E8F4, false);

        int gridX = x + PAD;
        int gridY = y + PAD + TITLE - 2;

        for (int i = 0; i < 27; i++) {
            int sx = gridX + (i % 9) * SLOT;
            int sy = gridY + (i / 9) * SLOT;
            g.fill(sx, sy, sx + SLOT - 1, sy + SLOT - 1, 0x66000000);

            ItemStack item = items.get(i);

            if (!item.isEmpty()) {
                g.item(item, sx + 1, sy + 1);
                g.itemDecorations(font, item, sx + 1, sy + 1);
            }
        }
    }
}
