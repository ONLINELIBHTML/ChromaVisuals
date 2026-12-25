package net.developer.chromavisuals.module.visuals;

import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class DirectorModule extends Module {
    private static DirectorModule instance;
    private final NumberSetting fov=register(new NumberSetting("Dolly","Gradual zoom for recording",0,30,1,12,"%"));
    private final NumberSetting bars=register(new NumberSetting("Letterbox","Height of cinema bars",0,20,1,9,"%"));
    private final BooleanSetting smooth=register(new BooleanSetting("Smooth Camera","Ease mouse movement",true));
    private long last;
    private float amount;
    private boolean old,owned;
    public DirectorModule(){
        super("Chroma Director","Smooth camera, dolly and cinema bars",Category.MEDIA,false);
        instance=this;
    }
    @Override public void onTick(){
        if (!smooth.get()) { restore(); return; }
        if (!owned) {
            var o=Minecraft.getInstance().options;
            old=o.smoothCamera;
            o.smoothCamera=true;
            owned=true;
        }
    }
    private void restore(){
        if (owned) Minecraft.getInstance().options.smoothCamera=old;
        owned=false;
    }
    @Override protected void onDisable(){ restore(); }
    @Override public void onClientStopping(){ restore(); }
    public static float lens(float original){
        var d=instance;
        if (d==null) return original;
        long now=System.nanoTime();
        float dt=d.last==0?0:Math.min(0.1f,(now-d.last)/1e9f);
        d.last=now;
        d.amount=Math.clamp(d.amount+(d.isEnabled()?dt:-dt)*1.5f,0f,1f);
        return original*(1-d.ease()*d.fov.get()*0.01f);
    }
    private float ease(){return amount*amount*(3-2*amount);}
    @Override public void renderHud(GuiGraphicsExtractor g, DeltaTracker delta){
        int h=Math.round(g.guiHeight()*bars.get()*0.01f*ease());
        if(h>0){
            g.fill(0,0,g.guiWidth(),h,0xFF000000);
            g.fill(0,g.guiHeight()-h,g.guiWidth(),g.guiHeight(),0xFF000000);
        }
    }
}
