package net.developer.chromavisuals.module.hud;

/** Estimate a game-tick countdown from the observed fraction, even when attached mid-cooldown. */
final class CooldownClock {
    private double startTick, lastTick;
    private float startFraction, lastFraction;
    private boolean ready;
    static float unit(float f){return Float.isFinite(f)?Math.max(0,Math.min(1,f)):0;}
    double sample(double tick,float fraction) {
        if(!Double.isFinite(tick)||!Float.isFinite(fraction)){ready=false;return -1;}
        float f=unit(fraction);
        if(f<=0){ready=false;return 0;}
        if(!ready||tick<lastTick||f>lastFraction+0.002f) {
            ready=true;startTick=lastTick=tick;startFraction=lastFraction=f;
            return -1;
        }
        if(f==lastFraction && tick>lastTick+2){ready=false;return -1;}
        lastTick=tick;lastFraction=f;
        double elapsed=tick-startTick;
        double delta=startFraction-f;
        if(elapsed<2||delta<0.0001)return -1;
        double remaining=elapsed*f/delta/20d;
        return Double.isFinite(remaining)&&remaining>=0?remaining:-1;
    }
}
