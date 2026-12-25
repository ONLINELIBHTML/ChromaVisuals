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
        super("Shulker Preview", "See shulker and ender chest contents on hover",
                Category.VISUALS, false);
        INSTANCE = this;
        EnderChestMemory.get();
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register(
                (handler, mc) -> mc.execute(() -> {
                    clearLock();
                    EnderChestMemory.get().stop();
                }));
    }

    private final net.developer.chromavisuals.api.module.BooleanSetting enderChest = register(
            new net.developer.chromavisuals.api.module.BooleanSetting("Ender Chest Contents",
                    "Remembers your ender chest and shows its items in the ender chest tooltip", true));

    /** Подсказка эндер-сундука включена вместе с превью шалкера. */
    public static boolean enderChestOn() {
        ShulkerPreviewModule m = INSTANCE;
        return m != null && m.isEnabled() && m.enderChest.get();
    }

    @Override
    public void onTick() {
        checkContext(Minecraft.getInstance());
        if (this.enderChest.get()) EnderChestMemory.get().tick();
        else EnderChestMemory.get().stop();
    }

    private final net.developer.chromavisuals.api.module.ModeSetting lockKey = register(new net.developer.chromavisuals.api.module.ModeSetting(
            "Lock Key", "Hold to freeze the preview and hover the items inside",
            new String[]{"Ctrl", "Alt", "Shift"}, 0));

    /** Закреплённое превью: шалкер, его содержимое и место на экране. */
    private static ItemStack lockedStack = ItemStack.EMPTY;
    private static int lockedX;
    private static int lockedY;
    private static Object lockedScreen;
    private static int lockedW, lockedH;
    private static boolean lockedCopy;

    private static void clearLock() {
        lockedStack = ItemStack.EMPTY;
        lockedScreen = null;
        lockedCopy = false;
    }

    @Override
    protected void onDisable() {
        clearLock();
        EnderChestMemory.get().stop();
    }

    @Override
    public void onClientStopping() {
        clearLock();
        EnderChestMemory.get().stop();
    }

    private static void checkContext(Minecraft mc) {
        int width = mc.getWindow().getGuiScaledWidth(), height = mc.getWindow().getGuiScaledHeight();
        if (lockedScreen != mc.screen || lockedW != width || lockedH != height || mc.player == null) clearLock();
        if (!lockedStack.isEmpty() && !isShulker(lockedStack)) clearLock();
    }

    private static boolean lockHeld() {
        Minecraft mc = Minecraft.getInstance();
        return switch (INSTANCE.lockKey.index()) {
            case 1 -> mc.hasAltDown();
            case 2 -> mc.hasShiftDown();
            default -> mc.hasControlDown();
        };
    }

    private static boolean isShulker(ItemStack stack) {
        return stack.getItem() instanceof BlockItem blockItem && blockItem.getBlock() instanceof ShulkerBoxBlock
                && stack.get(DataComponents.CONTAINER) != null;
    }

    /**
     * Вызывается миксином до обычной подсказки. true - превью закреплено и курсор над ним:
     * обычную подсказку слота под превью не рисуем.
     */
    public static boolean coversTooltip(int mouseX, int mouseY) {
        ShulkerPreviewModule module = INSTANCE;
        if (module == null || !module.isEnabled()) return false;
        checkContext(Minecraft.getInstance());
        if (lockedStack.isEmpty() || !lockHeld()) {
            return false;
        }
        return mouseX >= lockedX && mouseX < lockedX + width() && mouseY >= lockedY && mouseY < lockedY + height();
    }

    private static int width() {
        return 9 * SLOT + PAD * 2;
    }

    private static int height() {
        return 3 * SLOT + PAD * 2 + TITLE;
    }

    /** Вызывается миксином после отрисовки подсказки контейнера. */
    public static void render(GuiGraphicsExtractor g, Slot hovered, int mouseX, int mouseY) {
        ShulkerPreviewModule module = INSTANCE;

        if (module == null || !module.isEnabled()) {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        checkContext(mc);
        int screenW = mc.getWindow().getGuiScaledWidth();
        int screenH = mc.getWindow().getGuiScaledHeight();
        if (mc.player == null || screenW < width() + 8 || screenH < height() + 8) {
            clearLock();
            return;
        }
        boolean held = lockHeld();
        ItemStack stack;
        int x;
        int y;

        if (held && !lockedStack.isEmpty()) {
            // закреплено: не следуем за курсором
            if (!lockedCopy) {
                lockedStack = lockedStack.copy();
                lockedCopy = true;
            }
            stack = lockedStack;
            x = lockedX;
            y = lockedY;
        } else {
            if (hovered == null || !hovered.hasItem() || !isShulker(hovered.getItem())) {
                if (!held) {
                    clearLock();
                }
                return;
            }
            stack = hovered.getItem();
            // Над курсором - так предпросмотр не перекрывает обычную подсказку, которая идёт вправо-вниз
            x = Math.max(4, Math.min(screenW - width() - 4, mouseX - width() / 2));
            y = mouseY - height() - 14;
            if (y < 4) {
                y = Math.min(screenH - height() - 4, mouseY + 28);
            }
            y = Math.max(4, Math.min(screenH - height() - 4, y));
            lockedStack = held ? stack.copy() : stack;
            lockedCopy = held;
            lockedScreen = mc.screen;
            lockedW = screenW;
            lockedH = screenH;
            lockedX = x;
            lockedY = y;
            if (held) stack = lockedStack;
        }

        ItemContainerContents contents = stack.get(DataComponents.CONTAINER);
        if (contents == null) {
            clearLock();
            return;
        }
        NonNullList<ItemStack> items = NonNullList.withSize(27, ItemStack.EMPTY);
        contents.copyInto(items);
        Font font = mc.font;
        int width = width();
        int height = height();

        g.nextStratum();
        UiTheme.rrect(g, x, y, width, height, 6, 0xF0101320);
        UiTheme.rrectBorder(g, x, y, width, height, 6, UiTheme.withAlpha(held ? 0xFFF5B83D : UiTheme.accent(), 0.8f));

        String title = stack.getHoverName().getString();
        String hint = held ? (net.developer.chromavisuals.ModConfig.descriptionsRussian ? "Закреплён" : "Locked") : module.lockKey.get();
        int hintW = ModFont.width(font, hint);
        UiTheme.textFit(g, font, title, x + PAD, y + 5, width - PAD * 2 - hintW - 8, 0xFFE8E8F4);
        ModFont.draw(g, font, hint, x + width - PAD - hintW, y + 5, held ? 0xFFF5B83D : 0xFF6B7088, false);

        int gridX = x + PAD;
        int gridY = y + PAD + TITLE - 2;
        ItemStack under = ItemStack.EMPTY;

        for (int i = 0; i < 27; i++) {
            int sx = gridX + (i % 9) * SLOT;
            int sy = gridY + (i / 9) * SLOT;
            ItemStack item = items.get(i);
            boolean over = held && mouseX >= sx && mouseX < sx + SLOT - 1 && mouseY >= sy && mouseY < sy + SLOT - 1;
            g.fill(sx, sy, sx + SLOT - 1, sy + SLOT - 1, over ? 0x66FFFFFF : 0x66000000);

            if (!item.isEmpty()) {
                g.item(item, sx + 1, sy + 1);
                g.itemDecorations(font, item, sx + 1, sy + 1);
                if (over) {
                    under = item;
                }
            }
        }

        if (!under.isEmpty()) {
            g.setTooltipForNextFrame(font, under, mouseX, mouseY);
        }
    }
}
