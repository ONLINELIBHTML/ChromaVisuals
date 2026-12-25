package net.developer.chromavisuals.client.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.developer.chromavisuals.module.overview.ZoomModule;
import net.developer.chromavisuals.module.visuals.CustomHandModule;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;

/** Apply only cosmetic render arguments, and always balance our pose even on a cancelled/failed render. */
@Mixin(ItemInHandRenderer.class)
public class HandRenderMixin {
    @WrapMethod(method = "renderArmWithItem", require = 0)
    private void chromavisuals$hand(AbstractClientPlayer player, float partial, float pitch, InteractionHand hand,
                                    float swing, ItemStack stack, float equip, PoseStack pose,
                                    SubmitNodeCollector collector, int light, Operation<Void> original) {
        if (ZoomModule.hidesHand()) return;
        CustomHandModule module=CustomHandModule.INSTANCE;
        if (module==null || !module.isEnabled() || !module.appliesToHand(hand) || holdsMap(player)) {
            original.call(player,partial,pitch,hand,swing,stack,equip,pose,collector,light);
            return;
        }
        if (module.replacesSwing()) swing=0f;
        if (module.noCooldownDip() && hand==InteractionHand.MAIN_HAND && !stack.isEmpty()
                && player.getAttackStrengthScale(0f)<1f && ItemStack.isSameItemSameComponents(stack,player.getMainHandItem())) {
            equip=0f;
        }
        pose.pushPose();
        try {
            module.transform(pose,hand,stack,player,partial);
            original.call(player,partial,pitch,hand,swing,stack,equip,pose,collector,light);
        } finally {
            pose.popPose();
        }
    }

    /** Vanilla manages the map and both arms together. Never transform one independently. */
    private static boolean holdsMap(net.minecraft.world.entity.player.Player player) {
        return player != null && (player.getMainHandItem().has(net.minecraft.core.component.DataComponents.MAP_ID)
                || player.getOffhandItem().has(net.minecraft.core.component.DataComponents.MAP_ID));
    }
}
