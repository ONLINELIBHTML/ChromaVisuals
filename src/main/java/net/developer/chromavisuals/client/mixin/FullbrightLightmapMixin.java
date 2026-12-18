package net.developer.chromavisuals.client.mixin;

import net.developer.chromavisuals.module.visuals.FullbrightModule;
import net.minecraft.client.renderer.LightmapRenderStateExtractor;
import net.minecraft.client.renderer.state.LightmapRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Fullbright без эффекта зелья: после того как игра посчитала свет, подставляем
 * ночное зрение чистого белого цвета. Так нет цветного оттенка от измерения
 * и не нужен скрытый эффект на игроке.
 */
@Mixin(LightmapRenderStateExtractor.class)
public abstract class FullbrightLightmapMixin {

    @Inject(method = "extract", at = @At("TAIL"))
    private void chromavisuals$fullbright(LightmapRenderState state, float partial, CallbackInfo ci) {
        float strength = FullbrightModule.lightmapStrength();
        if (strength <= 0f) {
            return;
        }
        state.nightVisionEffectIntensity = Math.max(state.nightVisionEffectIntensity, strength);
        state.nightVisionColor = LightmapRenderStateExtractor.WHITE;
        state.darknessEffectScale = 0f;
        state.needsUpdate = true;
    }
}
