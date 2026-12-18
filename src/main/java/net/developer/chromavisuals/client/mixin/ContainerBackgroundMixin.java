package net.developer.chromavisuals.client.mixin;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.developer.chromavisuals.module.visuals.InventoryThemeModule;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Inventory Theme: окна инвентаря и сундуков рисуются своим цветом и с картинкой. */
@Mixin(GuiGraphicsExtractor.class)
public abstract class ContainerBackgroundMixin {

    @Inject(method = "blit(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIFFIIII)V",
            at = @At("HEAD"), cancellable = true, require = 0)
    private void chromavisuals$container(RenderPipeline pipeline, Identifier id, int x, int y, float u, float v,
                                         int w, int h, int texW, int texH, CallbackInfo ci) {
        GuiGraphicsExtractor self = (GuiGraphicsExtractor) (Object) this;
        if (InventoryThemeModule.drawContainer(self, self, pipeline, id, x, y, u, v, w, h, texW, texH)) {
            ci.cancel();
        }
    }
}
