package net.developer.chromavisuals.client.mixin;

import net.developer.chromavisuals.module.visuals.ShulkerPreviewModule;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** После подсказки предмета в любом контейнере рисует предпросмотр содержимого шалкера. */
@Mixin(AbstractContainerScreen.class)
public abstract class ContainerTooltipMixin {

    @Shadow
    protected Slot hoveredSlot;

    @Inject(method = "extractTooltip(Lnet/minecraft/client/gui/GuiGraphicsExtractor;II)V", at = @At("TAIL"))
    private void chromavisuals$shulkerPreview(GuiGraphicsExtractor graphics, int mouseX, int mouseY, CallbackInfo ci) {
        ShulkerPreviewModule.render(graphics, this.hoveredSlot, mouseX, mouseY);
    }
}
