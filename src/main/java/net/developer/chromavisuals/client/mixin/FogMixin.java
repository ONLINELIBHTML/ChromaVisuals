package net.developer.chromavisuals.client.mixin;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import net.developer.chromavisuals.module.effects.FogModule;
import net.developer.chromavisuals.client.render.AtmosphereColor;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.world.level.Level;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FogRenderer.class)
public class FogMixin {

    // Пустой буфер тумана (все дистанции = Float.MAX_VALUE), его же использует F3+F
    @Shadow
    @Final
    private GpuBuffer emptyBuffer;

    private static FogModule activeFog() {
        FogModule fog = FogModule.INSTANCE;
        return fog != null && fog.isEnabled() ? fog : null;
    }

    /** Своя окраска тумана. computeFogColor возвращает void и пишет результат в dest. */
    @Inject(
            method = "computeFogColor",
            at = @At("TAIL")
    )
    private void onComputeFogColor(
            Camera camera,
            float partialTicks,
            ClientLevel level,
            int renderDistance,
            float darkenWorldAmount,
            Vector4f dest,
            CallbackInfo ci
    ) {
        FogModule fog = activeFog();

        if (fog == null || !fog.customColor.get() || fog.color.a() == 0) {
            return;
        }

        // Opacity controls only the tint, never the thickness or visibility of vanilla fog.
        int rgba = fog.color.argb();
        int alpha = rgba >>> 24;
        dest.set(
                AtmosphereColor.tintChannel(dest.x, (rgba >>> 16) & 255, alpha),
                AtmosphereColor.tintChannel(dest.y, (rgba >>> 8) & 255, alpha),
                AtmosphereColor.tintChannel(dest.z, rgba & 255, alpha),
                dest.w
        );
    }

    /** Свои дистанции тумана (начало и конец). */
    @Inject(
            method = "setupFog",
            at = @At("RETURN")
    )
    private void onSetupFog(
            Camera camera,
            int renderDistanceInChunks,
            DeltaTracker deltaTracker,
            float darkenWorldAmount,
            ClientLevel level,
            CallbackInfoReturnable<FogData> cir
    ) {
        FogModule fog = activeFog();

        if (fog == null || !fog.customDistance.get()) {
            return;
        }

        FogData data = cir.getReturnValue();

        if (data == null) {
            return;
        }

        // Smooth fog interpolation needs a positive interval even if both sliders are equal.
        data.environmentalStart = Math.min(511.99f, fog.fogStart.get());
        data.environmentalEnd = Math.max(fog.fogEnd.get(), data.environmentalStart + 0.01f);
    }

    /** Полное отключение тумана: вместо обычного буфера отдаём пустой (как F3+F). */
    @Inject(
            method = "getBuffer",
            at = @At("HEAD"),
            cancellable = true
    )
    private void onGetBuffer(
            FogRenderer.FogMode mode,
            CallbackInfoReturnable<GpuBufferSlice> cir
    ) {
        FogModule fog = activeFog();

        if (fog != null && fog.removeFog.get() && isFogDisabledInCurrentDimension(fog)) {
            cir.setReturnValue(this.emptyBuffer.slice(0L, (long) FogRenderer.FOG_UBO_SIZE));
        }
    }

    private static boolean isFogDisabledInCurrentDimension(FogModule fog) {
        ClientLevel level = Minecraft.getInstance().level;

        if (level == null) {
            return false;
        }

        if (level.dimension() == Level.NETHER) {
            return fog.nether.get();
        }

        if (level.dimension() == Level.END) {
            return fog.end.get();
        }

        // Обычный мир и любые другие измерения
        return fog.overworld.get();
    }
}