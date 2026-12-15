package net.developer.chromavisuals.client.mixin;

import net.developer.chromavisuals.module.effects.OptimizationModule;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Optimization: сундуки, таблички, баннеры, головы и т.п. дальше заданной дистанции не рисуются.
 * Игра сама пропускает блок-сущность, если состояние отрисовки не создано (null).
 */
@Mixin(BlockEntityRenderDispatcher.class)
public abstract class BlockEntityCullingMixin {

    @Shadow
    private Vec3 cameraPos;

    @Inject(method = "tryExtractRenderState", at = @At("HEAD"), cancellable = true, require = 0)
    private <E extends BlockEntity, S extends BlockEntityRenderState> void chromavisuals$cullFar(
            E blockEntity, float partialTick, ModelFeatureRenderer.CrumblingOverlay crumbling,
            CallbackInfoReturnable<S> cir) {
        double limit = OptimizationModule.blockEntityLimitSqr();

        if (limit == Double.MAX_VALUE || this.cameraPos == null) {
            return;
        }

        BlockPos pos = blockEntity.getBlockPos();
        if (this.cameraPos.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > limit) {
            cir.setReturnValue(null);
        }
    }
}
