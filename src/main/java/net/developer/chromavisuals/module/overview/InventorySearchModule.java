package net.developer.chromavisuals.module.overview;

import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.client.mixin.ContainerScreenAccessor;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import org.lwjgl.glfw.GLFW;

import java.util.Locale;

/** Поле поиска над любым контейнером: неподходящие предметы затемняются. Ищет и внутри шалкеров. */
public class InventorySearchModule extends Module {

    public static InventorySearchModule INSTANCE;

    private EditBox box;
    private AbstractContainerScreen<?> owner;
    private String query = "";

    public InventorySearchModule() {
        super("Inventory Search", "Search box for chests and inventory", Category.OVERVIEW, false);
        INSTANCE = this;
        ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
            if (!this.isEnabled() || !(screen instanceof AbstractContainerScreen<?> cs) || screen instanceof CreativeModeInventoryScreen) {
                return;
            }
            resetBox();
            this.owner = cs;
            this.box = new EditBox(mc.font, 0, 0, 100, 12, Component.literal("Search"));
            this.box.setHint(Component.literal("Search..."));
            this.box.setMaxLength(40);
            this.box.setResponder(s -> this.query = s.trim().toLowerCase(Locale.ROOT));
            layout(cs);
            Screens.getWidgets(screen).add(this.box);
            ScreenKeyboardEvents.allowKeyPress(screen).register((s, event) -> {
                if (!this.isEnabled() || this.owner != s || this.box == null || !this.box.isFocused()) {
                    return true;
                }
                if (event.key() == GLFW.GLFW_KEY_ESCAPE) {
                    return true;
                }
                if (event.key() == GLFW.GLFW_KEY_ENTER || event.key() == GLFW.GLFW_KEY_KP_ENTER) {
                    this.box.setFocused(false);
                    s.setFocused(null);
                    return false;
                }
                // буквы не должны закрывать инвентарь или срабатывать как цифры хотбара
                this.box.keyPressed(event);
                return false;
            });
            ScreenEvents.remove(screen).register(s -> {
                if (this.owner == s) resetBox();
            });
        });
    }

    private void resetBox() {
        if (this.box != null) {
            this.box.setFocused(false);
            this.box.visible = false;
            if (owner != null && owner.getFocused() == box) owner.setFocused(null);
        }
        this.box = null;
        this.owner = null;
        this.query = "";
    }

    @Override
    protected void onDisable() { resetBox(); }

    public static void layout(AbstractContainerScreen<?> screen) {
        InventorySearchModule m = INSTANCE;
        if (m == null || m.box == null || m.owner != screen) {
            return;
        }
        ContainerScreenAccessor acc = (ContainerScreenAccessor) screen;
        int width = Math.min(120, acc.chromavisuals$imageWidth());
        m.box.setWidth(width);
        m.box.setX(acc.chromavisuals$leftPos() + acc.chromavisuals$imageWidth() - width);
        m.box.setY(Math.max(1, acc.chromavisuals$topPos() - 14));
        m.box.visible = m.isEnabled();
    }

    public static void drawOverlay(GuiGraphicsExtractor g, Slot slot) {
        InventorySearchModule m = INSTANCE;
        if (m == null || !m.isEnabled() || m.query.isEmpty()
                || net.minecraft.client.Minecraft.getInstance().screen != m.owner) {
            return;
        }
        if (slot.hasItem() && matches(slot.getItem(), m.query)) {
            g.fill(slot.x - 1, slot.y - 1, slot.x + 17, slot.y, 0xFFFFD34A);
            g.fill(slot.x - 1, slot.y + 16, slot.x + 17, slot.y + 17, 0xFFFFD34A);
            g.fill(slot.x - 1, slot.y, slot.x, slot.y + 16, 0xFFFFD34A);
            g.fill(slot.x + 16, slot.y, slot.x + 17, slot.y + 16, 0xFFFFD34A);
            return;
        }
        g.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, 0xC0101018);
    }

    private static boolean matches(ItemStack stack, String q) {
        if (stack.getHoverName().getString().toLowerCase(Locale.ROOT).contains(q)) {
            return true;
        }
        if (BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath().replace('_', ' ').contains(q)) {
            return true;
        }
        if (enchantMatches(stack.get(DataComponents.ENCHANTMENTS), q) || enchantMatches(stack.get(DataComponents.STORED_ENCHANTMENTS), q)) {
            return true;
        }
        ItemContainerContents contents = stack.get(DataComponents.CONTAINER);
        if (contents != null) {
            return contents.nonEmptyItemCopyStream().anyMatch(inner -> inner.getHoverName().getString().toLowerCase(Locale.ROOT).contains(q));
        }
        return false;
    }

    private static boolean enchantMatches(ItemEnchantments ench, String q) {
        if (ench == null || ench.isEmpty()) {
            return false;
        }
        for (Holder<Enchantment> h : ench.keySet()) {
            if (h.value().description().getString().toLowerCase(Locale.ROOT).contains(q)) {
                return true;
            }
        }
        return false;
    }
}
