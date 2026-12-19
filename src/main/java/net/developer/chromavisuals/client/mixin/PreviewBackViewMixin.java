package net.developer.chromavisuals.client.mixin;

import net.developer.chromavisuals.client.gui.components.VisualPreview;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Превью плаща в меню: модель поворачивается спиной к зрителю. */
@Mixin(InventoryScreen.class)
public abstract class PreviewBackViewMixin {

    @ModifyArg(method = "extractEntityInInventoryFollowsMouse", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;entity(Lnet/minecraft/client/renderer/entity/state/EntityRenderState;FLorg/joml/Vector3f;Lorg/joml/Quaternionf;Lorg/joml/Quaternionf;IIII)V"),
            index = 0, require = 0)
    private static EntityRenderState chromavisuals$backView(EntityRenderState state) {
        if (VisualPreview.showBack && state instanceof LivingEntityRenderState living) {
            living.bodyRot += 180f;
        }
        return state;
    }
}
