package net.developer.chromavisuals.client.mixin;

import net.developer.chromavisuals.module.overview.InventorySearchModule;
import net.developer.chromavisuals.module.visuals.RaritySlotsModule;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Фон слота по редкости предмета и затемнение слотов, не подходящих под поиск. */
@Mixin(AbstractContainerScreen.class)
public abstract class ContainerSlotMixin {

    @Inject(method = "extractContents", at = @At("HEAD"))
    private void chromavisuals$layout(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a, CallbackInfo ci) {
        InventorySearchModule.layout((AbstractContainerScreen<?>) (Object) this);
    }

    @Inject(method = "extractSlot", at = @At("HEAD"))
    private void chromavisuals$rarity(GuiGraphicsExtractor graphics, Slot slot, int mouseX, int mouseY, CallbackInfo ci) {
        RaritySlotsModule.drawBackground(graphics, slot);
    }

    @Inject(method = "extractSlot", at = @At("TAIL"))
    private void chromavisuals$search(GuiGraphicsExtractor graphics, Slot slot, int mouseX, int mouseY, CallbackInfo ci) {
        RaritySlotsModule.drawMarker(graphics, slot);
        InventorySearchModule.drawOverlay(graphics, slot);
    }
}
