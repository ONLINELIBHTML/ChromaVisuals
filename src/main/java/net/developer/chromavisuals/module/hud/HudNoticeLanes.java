package net.developer.chromavisuals.module.hud;

import net.developer.chromavisuals.client.mixin.ToastManagerAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.Toast;

/** All bounds are half-open in scaled GUI pixels, not framebuffer pixels. */
final class HudNoticeLanes {
    static final int GAP = 3;
    private HudNoticeLanes() {}

    static boolean intersects(int x,int w,int otherX,int otherW) {
        return w>0 && otherW>0 && x<otherX+otherW && otherX<x+w;
    }

    // Vanilla's standard recipe/advancement cards share a top-right column of toast slots.
    static int vanillaFloor(int x,int w,int screenW) {
        if (!intersects(x,w,screenW-Toast.DEFAULT_WIDTH,Toast.DEFAULT_WIDTH)) return 0;
        int slots=((ToastManagerAccessor)Minecraft.getInstance().getToastManager()).chromaVisuals$occupiedSlots().length();
        return slots==0 ? 0 : slots*Toast.SLOT_HEIGHT+GAP;
    }

    static int extent(int logical,float scale) {
        return (int)Math.ceil(logical*(double)HudViewport.scale(scale));
    }

    // Keep the requested y when possible; otherwise try the nearest side of the other panel.
    // A negative result means neither side fits without covering a higher priority surface.
    static int freeY(int preferred,int h,int floor,int screenH,int otherY,int otherH) {
        int limit=screenH-h;
        if(floor>limit) return -1;
        int y=Math.clamp(preferred,floor,limit);
        if(otherH<=0 || !intersects(y,h,otherY-GAP,otherH+2*GAP)) return y;
        int below=otherY+otherH+GAP, above=otherY-GAP-h;
        if(above>=floor && (below>limit || y-above<below-y)) return above;
        return below<=limit ? below : -1;
    }
}
