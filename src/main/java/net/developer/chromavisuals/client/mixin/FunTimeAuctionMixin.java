package net.developer.chromavisuals.client.mixin;

import net.developer.chromavisuals.module.pvp.FunTimeHelperModule;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** FunTime Helper: рамка вокруг самого дешёвого лота каждого предмета на странице аукциона. */
@Mixin(AbstractContainerScreen.class)
public abstract class FunTimeAuctionMixin {

    @Inject(method = "extractSlots", at = @At("TAIL"), require = 0)
    private void chromavisuals$cheapest(GuiGraphicsExtractor g, int mouseX, int mouseY, CallbackInfo ci) {
        AbstractContainerScreen<?> self = (AbstractContainerScreen<?>) (Object) this;
        int color = FunTimeHelperModule.cheapColor();
        for (Slot slot : FunTimeHelperModule.cheapestSlots(self)) {
            int x = slot.x - 1;
            int y = slot.y - 1;
            g.fill(x, y, x + 18, y + 1, color);
            g.fill(x, y + 17, x + 18, y + 18, color);
            g.fill(x, y + 1, x + 1, y + 17, color);
            g.fill(x + 17, y + 1, x + 18, y + 17, color);
        }
    }
}
