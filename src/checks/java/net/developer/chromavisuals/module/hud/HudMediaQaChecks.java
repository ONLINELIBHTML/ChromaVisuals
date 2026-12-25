package net.developer.chromavisuals.module.hud;

import net.developer.chromavisuals.media.player.PlaybackMath;

/** Regression coverage for HUD bounds, countdown timing and actual normalized PCM. */
public final class HudMediaQaChecks {
    private static int checks;
    private static void check(boolean result,String label) {
        checks++;
        if(!result) throw new AssertionError(label);
    }
    private static void near(double actual,double expected,String label) {
        check(Math.abs(actual-expected)<0.0001,label+": "+actual);
    }
    public static void main(String[] args) {
        check(HudViewport.logical(320,2f)==160,"scaled logical width");
        check(HudViewport.logical(320,Float.NaN)==320,"invalid scale");
        check(HudViewport.logical(-1,1f)==0,"negative viewport");
        check(HudViewport.rows(100,2f,10,8,20)==5,"row cap at 2x");
        check(HudViewport.rows(6,1f,10,8,20)==0,"short viewport");
        check(HudViewport.rows(100,1f,0,0,20)==0,"zero row height");
        check(HudViewport.clampPosition(400,320,100,2f)==120,"right edge");
        check(HudViewport.clampPosition(-50,320,100,2f)==0,"left edge");
        check(HudViewport.clampPosition(10,100,200,2f)==0,"oversized panel");
        check(HudViewport.rowAt(8.5f,8,10,3)==0,"first row");
        check(HudViewport.rowAt(28.5f,8,10,3)==2,"last row");
        check(HudViewport.rowAt(38f,8,10,3)==-1,"overflow marker");
        check(HudViewport.rowAt(Float.NaN,8,10,3)==-1,"invalid mouse coordinate");
        var clock=new CooldownClock();
        near(clock.sample(100,.7f),-1,"mid-cooldown initially unknown");
        near(clock.sample(104,.5f),.5,"correct seconds");
        near(clock.sample(104,.5f),.5,"paused tick unchanged");
        near(clock.sample(105,.9f),-1,"new cooldown");
        near(clock.sample(103,.8f),-1,"world tick rewound");
        near(clock.sample(108,0),0,"finished");
        near(clock.sample(109,Float.NaN),-1,"invalid progress");
        near(CooldownClock.unit(Float.NaN),0,"invalid normalized fraction");
        near(PlaybackMath.volume(Float.NaN),.6,"invalid persisted volume");
        near(PlaybackMath.volume(-1),0,"mute lower clamp");
        near(PlaybackMath.volume(4),1,"volume upper clamp");
        near(PlaybackMath.followPeak(0,32768),.4,"actual PCM attack");
        near(PlaybackMath.followPeak(.4f,0),.24,"silence decay");
        near(PlaybackMath.followPeak(Float.NaN,-1),0,"invalid peak and history");
        System.out.println("HudMediaQaChecks: "+checks+" checks passed");
        BarHudGeometryChecks.main(args);
    }
}
