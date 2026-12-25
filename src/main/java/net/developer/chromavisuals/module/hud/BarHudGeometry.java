package net.developer.chromavisuals.module.hud;

/** Pure sizing policy shared by production status-bar rendering and drag bounds. */
final class BarHudGeometry {
    private static final int MIN_BAR = 6;
    private static final int RIGHT_BORDER = 1;

    record Plan(int barWidth, int totalWidth, boolean showLabel) {
        boolean visible() { return barWidth >= MIN_BAR; }
    }

    private BarHudGeometry() {}

    static Plan plan(int logicalWidth, int requestedBar, int leftInset, int labelSpace) {
        int room=Math.max(0,logicalWidth)-Math.max(0,leftInset);
        int requested=Math.max(0,requestedBar);
        boolean label=labelSpace>0;
        int right=label?labelSpace:RIGHT_BORDER;
        int bar=Math.min(requested,room-right);
        // On extremely narrow scaled viewports, keep the icon and bar rather than
        // drawing a label outside the screen. The saved width is never changed.
        if (bar<MIN_BAR && label) {
            label=false;right=RIGHT_BORDER;
            bar=Math.min(requested,room-right);
        }
        if(bar<MIN_BAR)return new Plan(0,0,false);
        return new Plan(bar, Math.max(0,leftInset)+bar+right, label);
    }
}
