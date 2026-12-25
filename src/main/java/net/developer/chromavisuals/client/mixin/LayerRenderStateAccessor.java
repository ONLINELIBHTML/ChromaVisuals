package net.developer.chromavisuals.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.List;

@Mixin(ItemStackRenderState.LayerRenderState.class)
public interface LayerRenderStateAccessor {

    @Accessor("quads")
    List<BakedQuad> chromavisuals$quads();

    @Accessor("foilType")
    ItemStackRenderState.FoilType chromavisuals$foilType();

    @Invoker("applyTransform")
    void chromavisuals$applyTransform(PoseStack.Pose pose);
}
