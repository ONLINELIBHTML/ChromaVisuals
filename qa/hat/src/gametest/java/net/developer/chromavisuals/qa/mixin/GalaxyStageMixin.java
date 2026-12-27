package net.developer.chromavisuals.qa.mixin;

import net.developer.chromavisuals.module.visuals.ChinaHatModule;
import net.developer.chromavisuals.client.render.WorldDraw;
import net.developer.chromavisuals.qa.HatFunctional;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value=ChinaHatModule.class,remap=false)
public abstract class GalaxyStageMixin {
    @Unique private int cvOldTick;
    @Unique private float cvOldPartial;
    @Inject(method="render",at=@At("HEAD"))
    private void cvEnter(WorldDraw.Frame f,CallbackInfo ci){
        var p=Minecraft.getInstance().player;
        if(p==null||HatFunctional.stagedTicks<0)return;
        cvOldTick=p.tickCount;cvOldPartial=f.partial;p.tickCount=HatFunctional.stagedTicks;f.partial=.5f;
    }
    @Inject(method="render",at=@At("RETURN"))
    private void cvRest(WorldDraw.Frame f,CallbackInfo ci){
        var p=Minecraft.getInstance().player;
        if(p==null||HatFunctional.stagedTicks<0)return;
        p.tickCount=cvOldTick;f.partial=cvOldPartial;
    }
}
