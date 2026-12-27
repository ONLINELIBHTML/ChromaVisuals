package net.developer.chromavisuals.qa.mixin;

import net.developer.chromavisuals.qa.WingFunctional;

import net.developer.chromavisuals.module.effects.AuraModule;
import net.developer.chromavisuals.client.render.WorldDraw;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Only controls the inputs to this one cosmetic. Camera and already-rendered avatar remain untouched. */
@Mixin(value=AuraModule.class,remap=false)
public abstract class WingStageMixin {
    @Shadow private float angle;
    @Unique private float cvOldTurn,cvOldPrev,cvOldBody,cvOldPartial,cvOldAngle;
    @Inject(method="render",at=@At("HEAD"))
    private void cvEnter(WorldDraw.Frame frame,CallbackInfo ci){
        if(!WingFunctional.stage)return;
        var p=Minecraft.getInstance().player;if(p==null)return;
        cvOldTurn=p.getYRot();cvOldBody=p.yBodyRot;cvOldPrev=p.yBodyRotO;cvOldPartial=frame.partial;cvOldAngle=angle;
        p.setYRot(WingFunctional.look);p.yBodyRot=p.yBodyRotO=WingFunctional.body;frame.partial=.5f;angle=.25f;
    }
    @Inject(method="render",at=@At("RETURN"))
    private void cvExit(WorldDraw.Frame frame,CallbackInfo ci){
        if(!WingFunctional.stage)return;
        var p=Minecraft.getInstance().player;if(p==null)return;
        p.setYRot(cvOldTurn);p.yBodyRot=cvOldBody;p.yBodyRotO=cvOldPrev;frame.partial=cvOldPartial;angle=cvOldAngle;
    }
}
