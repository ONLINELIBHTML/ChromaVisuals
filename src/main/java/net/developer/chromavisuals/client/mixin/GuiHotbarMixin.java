package net.developer.chromavisuals.client.mixin;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.developer.chromavisuals.module.hud.CustomHotbarModule;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Custom Hotbar: подменяем спрайты хотбара своей отрисовкой. */
@Mixin(Gui.class)
public abstract class GuiHotbarMixin {

    @Redirect(method = "extractItemHotbar", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIII)V"),
            require = 0)
    private void chromavisuals$hotbar(GuiGraphicsExtractor g, RenderPipeline pipeline, Identifier sprite, int x, int y, int w, int h) {
        if (CustomHotbarModule.active() && CustomHotbarModule.INSTANCE.draw(g, sprite, x, y, w, h)) {
            return;
        }
        g.blitSprite(pipeline, sprite, x, y, w, h);
    }
}
