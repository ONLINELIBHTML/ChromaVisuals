package net.developer.chromavisuals.module.hud;

/** Regression for HUD functional case BAR_EDGE_BOUNDS (427 x 240 at 1.5x). */
public final class BarHudGeometryChecks {
    private static int checks;
    private static void check(boolean value,String message) {
        if(!value)throw new AssertionError(message);
        checks++;
    }
    public static void main(String[] args) {
        var normal=BarHudGeometry.plan(427,80,16,43);
        check(normal.visible() && normal.barWidth()==80 && normal.totalWidth()==139 && normal.showLabel(),"normal width and label");
        float scale=1.5f;
        int logical=HudViewport.logical(427,scale);
        var saved=BarHudGeometry.plan(logical,80,16,43);
        check(saved.barWidth()==80 && saved.totalWidth()==139,"saved bar width unchanged when it fits");
        int x=HudViewport.clampPosition(3984,427,saved.totalWidth(),scale);
        int y=HudViewport.clampPosition(3997,240,12,scale);
        check(x==218 && y==222,"clamp actual stored offscreen regression");
        check(x+Math.ceil(saved.totalWidth()*scale)<=427 && y+Math.ceil(12*scale)<=240,"scaled editor rectangle fits screen");
        var wide=BarHudGeometry.plan(logical,300,16,43);
        check(wide.showLabel()&&wide.barWidth()==logical-59&&wide.totalWidth()==logical,"shrink oversized configured bar without mutating width");
        var small=BarHudGeometry.plan(40,80,16,43);
        check(small.visible()&&!small.showLabel()&&small.barWidth()==23&&small.totalWidth()==40,"small viewport drops label instead of overflowing");
        var tiny=BarHudGeometry.plan(15,80,16,43);
        check(!tiny.visible()&&tiny.totalWidth()==0,"viewport too small safely omits bar");
        var noLabel=BarHudGeometry.plan(40,80,16,0);
        check(noLabel.visible()&&!noLabel.showLabel()&&noLabel.totalWidth()==40,"air bar border fits without label");
        check(HudViewport.clampPosition(-16,427,normal.totalWidth(),1f)==0,"negative raw icon coordinate clamps");
        for(int screen=0;screen<=640;screen+=7)for(float s:new float[]{0.6f,1f,1.5f,2f}){
            int w=HudViewport.logical(screen,s);
            var plan=BarHudGeometry.plan(w,300,16,43);
            if(plan.visible()) {
                check(plan.totalWidth()<=w && plan.barWidth()>=6,"layout fits logical width");
                int pos=HudViewport.clampPosition(4000,screen,plan.totalWidth(),s);
                check(pos+(int)Math.ceil(plan.totalWidth()*s)<=screen,"layout fits physical width");
            }
        }
        System.out.println("BarHudGeometryChecks: "+checks+" assertions passed");
    }
}
