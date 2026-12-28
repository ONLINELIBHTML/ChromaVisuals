package net.developer.chromavisuals.client.gui.changelog;

import net.developer.chromavisuals.BuildInfo;
import net.developer.chromavisuals.ModConfig;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import java.util.List;

final class JournalPaint {
    static final int INK=0xFFF0F5FF, MUTED=0xFFBAC6D9, MINT=0xFF78ECDA, BG=0xF4151A26;
    static String tr(String ru, String en) { return ModConfig.descriptionsRussian ? ru : en; }
    static String title() { return tr("Изменения","Changelog"); }
    static String version() { return "v" + BuildInfo.VERSION; }
    static void box(GuiGraphicsExtractor g,int x,int y,int w,int h) {
        g.fill(x,y,x+w,y+h,BG);
        g.fill(x,y,x+2,y+h,0xFF7474EF);
        g.fill(x+2,y,x+w,y+1,0xFF44556E);
        g.fill(x+2,y+h-1,x+w,y+h,0xFF344258);
    }
    static void fit(GuiGraphicsExtractor g,Font f,String s,int x,int y,int w,int color) {
        if (w<=0) return;
        String visible = f.width(s)<=w ? s : f.plainSubstrByWidth(s,Math.max(0,w-f.width("…")))+"…";
        g.text(f,visible,x,y,color,false);
    }
    static void lines(GuiGraphicsExtractor g, Font f,List<JournalPages.Line> lines,int x,int y,int step) {
        for (var line:lines) {
            if (line.bullet()) g.fill(x,y+3,x+2,y+5,MINT);
            g.text(f,line.text(),x+6,y,line.heading()?MINT:INK,false);
            y+=step;
        }
    }
}
