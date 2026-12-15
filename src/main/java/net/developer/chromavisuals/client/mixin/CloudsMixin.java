package net.developer.chromavisuals.client.mixin;

import net.developer.chromavisuals.module.effects.CloudsHazeModule;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.renderer.CloudRenderer;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Clouds & Haze: высота, цвет, стиль, дальность и скорость облаков. */
@Mixin(CloudRenderer.class)
public class CloudsMixin {

    @Inject(method = "render", at = @At("HEAD"), cancellable = true, require = 0)
    private void chromavisuals$off(int color, CloudStatus status, float height, int range, Vec3 cam, long time,
                                   float partial, CallbackInfo ci) {
        CloudsHazeModule m = CloudsHazeModule.active();
        if (m != null && m.cloudsOff()) {
            ci.cancel();
        }
    }

    @ModifyVariable(method = "render", at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 0)
    private int chromavisuals$color(int color) {
        CloudsHazeModule m = CloudsHazeModule.active();
        return m != null ? m.cloudColor(color) : color;
    }

    @ModifyVariable(method = "render", at = @At("HEAD"), argsOnly = true, ordinal = 1, require = 0)
    private int chromavisuals$range(int range) {
        CloudsHazeModule m = CloudsHazeModule.active();
        return m != null ? m.cloudRange(range) : range;
    }

    @ModifyVariable(method = "render", at = @At("HEAD"), argsOnly = true, require = 0)
    private CloudStatus chromavisuals$status(CloudStatus status) {
        CloudsHazeModule m = CloudsHazeModule.active();
        return m != null ? m.cloudStatus(status) : status;
    }

    @ModifyVariable(method = "render", at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 0)
    private float chromavisuals$height(float height) {
        CloudsHazeModule m = CloudsHazeModule.active();
        return m != null ? m.cloudHeight(height) : height;
    }

    @ModifyVariable(method = "render", at = @At("HEAD"), argsOnly = true, ordinal = 1, require = 0)
    private float chromavisuals$partial(float partial) {
        CloudsHazeModule m = CloudsHazeModule.active();
        return m != null ? m.cloudPartial(partial) : partial;
    }

    @ModifyVariable(method = "render", at = @At("HEAD"), argsOnly = true, require = 0)
    private long chromavisuals$time(long time) {
        CloudsHazeModule m = CloudsHazeModule.active();
        return m != null ? m.cloudTime(time) : time;
    }
}
