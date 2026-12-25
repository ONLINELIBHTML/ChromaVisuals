package net.developer.chromavisuals.module.hud;

/** Bounds are in unscaled HUD coordinates; never return a negative pixel span. */
public final class HudViewport {
    private HudViewport() {}
    public static float scale(float value) {
        return Float.isFinite(value)&&value>0?Math.max(0.1f,value):1f;
    }
    public static int logical(int screen,float scale) {
        return Math.max(0,(int)Math.floor(Math.max(0,screen)/(double)scale(scale)));
    }
    public static int rows(int screen,float scale,int padding,int lineHeight,int requested) {
        if(lineHeight<=0)return 0;
        return Math.max(0,Math.min(requested,(logical(screen,scale)-Math.max(0,padding))/lineHeight));
    }
    public static int clampPosition(int preferred,int screen,int logicalSize,float scale) {
        int size=(int)Math.ceil(Math.max(0,logicalSize)*(double)scale(scale));
        return Math.max(0,Math.min(preferred,Math.max(0,screen-size)));
    }
    public static int rowAt(float local,int padding,int lineHeight,int visibleRows) {
        if(!Float.isFinite(local)||lineHeight<=0||local<padding)return -1;
        int row=(int)Math.floor((local-padding)/lineHeight);
        return row>=0&&row<visibleRows?row:-1;
    }
}
