package net.developer.chromavisuals.client.gui.components;

import java.util.Locale;
import net.developer.chromavisuals.module.visuals.CustomCrosshairModule;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Живое превью прицела прямо в его настройках. Панель "прилипает" к верху
 * области прокрутки, поэтому видна, пока крутишь ползунки ниже.
 * Слева прицел в реальном размере, справа увеличенный, фон меняется сам
 * (небо, трава, камень, снег), чтобы сразу было видно контраст.
 */
public final class CrosshairPreview extends UiElement {
    public static final int BOX_H = 196;

    private static final int[][] BACKGROUNDS = {
            {0xFF7FB2F0, 0xFFB9D6F7},   // небо
            {0xFF4E8A34, 0xFF3A6B26},   // трава
            {0xFF6E6E6E, 0xFF555555},   // камень
            {0xFFEDF3F7, 0xFFD5DEE6},   // снег
            {0xFF2B0F12, 0xFF5A1A14},   // незер
    };
    private static final String[] BG_NAMES = {"sky", "grass", "stone", "snow", "nether"};

    private final CustomCrosshairModule module;
    private final ScrollView scroll;
    private float time;

    public CrosshairPreview(CustomCrosshairModule module, ScrollView scroll, int width) {
        this.module = module;
        this.scroll = scroll;
        this.size(width, BOX_H);
    }

    /** Высота колонки, в пределах которой панель может прилипать. */
    public void column(int height) {
        this.size(this.w, Math.max(BOX_H, height));
    }

    @Override
    public void render(GuiGraphicsExtractor g, Font font, float dt) {
        if (Float.isFinite(dt) && dt>0) this.time=(this.time+Math.min(dt,0.25f))%200f;
        int by = Math.max(this.y, Math.min(this.scroll.y + 4, this.y + this.h - BOX_H));
        int bx = this.x;
        int w = this.w;

        UiTheme.rrect(g, bx, by, w, BOX_H, 8, 0xC012141F);
        UiTheme.rrectBorder(g, bx, by, w, BOX_H, 8, UiTheme.BORDER);
        UiTheme.textBold(g, font, "PREVIEW", bx + 12, by + 10, UiTheme.TEXT_DIM);
        UiTheme.fill(g, bx + 12, by + 23, bx + w - 12, by + 24, 0x1AFFFFFF);

        // фон переключается раз в 2.5 секунды
        int bg = (int) (this.time / 2.5f) % BACKGROUNDS.length;
        String hint = net.developer.chromavisuals.Translations.ui("bg") + ": " + net.developer.chromavisuals.Translations.ui(BG_NAMES[bg]);
        if(font.width(hint)+font.width("PREVIEW")+32<=w)
            UiTheme.text(g,font,hint,bx+w-12-font.width(hint),by+10,UiTheme.TEXT_FAINT);

        float charge=module.dynamic.get()?Math.min(1f,(this.time%1.6f)/0.9f):1f;
        int top=by+30, areaH=BOX_H-30-22;
        int half=(w-24-6)/2;
        if(half<16)return;
        int ax=bx+12, zx=ax+half+6;
        int centerY=top+areaH/2;
        boolean shifted=module.offsetX.get()!=0 || module.offsetY.get()!=0;

        // The left panel really is 1:1; excessive offsets can legitimately be outside it.
        UiTheme.gradientV(g,ax,top,ax+half,top+areaH,BACKGROUNDS[bg][0],BACKGROUNDS[bg][1]);
        g.enableScissor(ax,top,ax+half,top+areaH);
        try {
            if(shifted) origin(g,ax+half/2,centerY);
            module.drawAtOrigin(g,ax+half/2,centerY,charge);
        } finally {
            g.disableScissor();
        }

        // Fit the same geometry, including current offsets and maximum dynamic spread.
        float fit=Math.min((half/2f-3)/Math.max(1,module.reachX()),(areaH/2f-4)/Math.max(1,module.reachY()));
        float zoom=Math.min(4f,fit);
        if(zoom>=1f)zoom=(float)Math.floor(zoom*2f)/2f;
        UiTheme.gradientV(g,zx,top,zx+half,top+areaH,BACKGROUNDS[bg][0],BACKGROUNDS[bg][1]);
        g.enableScissor(zx,top,zx+half,top+areaH);
        try {
            var pose=g.pose();
            pose.pushMatrix();
            try {
                pose.translate(zx+half/2f,centerY);
                pose.scale(zoom,zoom);
                if(shifted) origin(g,0,0);
                module.drawAtOrigin(g,0,0,charge);
            } finally {
                pose.popMatrix();
            }
        } finally {
            g.disableScissor();
        }
        int ly=top+areaH+6;
        UiTheme.text(g,font,"1:1",ax,ly,UiTheme.TEXT_FAINT);
        UiTheme.text(g,font,String.format(Locale.ROOT,"x%.2f",zoom),zx,ly,UiTheme.TEXT_FAINT);
        String info=String.format(Locale.ROOT,"%+d / %+d  ·  %s",Math.round(module.offsetX.get()),Math.round(module.offsetY.get()),
                net.developer.chromavisuals.Translations.ui(module.dynamic.get()?(charge>=1?"ready":"charging"):"static"));
        int infoW=font.width(info);
        if(infoW<=half-32)UiTheme.text(g,font,info,bx+w-12-infoW,ly,UiTheme.TEXT_FAINT);
    }

    // Tiny reference marker only in preview, making offset direction clear without altering the in-game crosshair.
    private static void origin(GuiGraphicsExtractor g,int cx,int cy) {
        g.fill(cx-4,cy,cx-2,cy+1,0x99626F7F); g.fill(cx+3,cy,cx+5,cy+1,0x99626F7F);
        g.fill(cx,cy-4,cx+1,cy-2,0x99626F7F); g.fill(cx,cy+3,cx+1,cy+5,0x99626F7F);
    }
}
