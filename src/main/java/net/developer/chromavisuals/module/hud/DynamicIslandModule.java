package net.developer.chromavisuals.module.hud;

import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.client.ChromaEngine;
import net.developer.chromavisuals.client.ModFont;
import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.developer.chromavisuals.media.player.MusicPlayer;
import net.developer.chromavisuals.module.pvp.CombatTracker;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class DynamicIslandModule extends Module {
    private final NumberSetting offset = register(new NumberSetting("Y","Distance from the top",0,240,1,7," px"));
    private static DynamicIslandModule instance;
    private String message = "";
    private int color;
    private long until, previous;
    private float width = 112;

    public DynamicIslandModule() {
        super("Dynamic Island","Music, notifications and combos in one panel",Category.HUD,false);
        instance=this;
    }

    static void notify(String title,String text,int color) {
        if (instance==null || !instance.isEnabled()) return;
        instance.message=title+(text.isBlank()?"":"  ·  "+text);
        instance.color=color;
        instance.until=System.nanoTime()+3_000_000_000L;
    }

    @Override
    public void renderHud(GuiGraphicsExtractor g, DeltaTracker dt) {
        Minecraft mc = Minecraft.getInstance();
        long now=System.nanoTime();
        boolean toast=now<until;
        int combo=CombatTracker.combo();
        var track=MusicPlayer.current();
        boolean music=track!=null && MusicPlayer.isPlaying();
        String label=toast ? message : combo>1 ? "COMBO  ×"+combo : music ? track.title : ChromaEngine.stats();
        if (label==null || label.isBlank()) return;
        int color=toast?this.color:UiTheme.hudAccent();
        int max=Math.min(g.guiWidth()-16,260);
        float elapsed=Math.min(0.1f,(now-previous)/1e9f);
        previous=now;
        width=UiTheme.approach(width, Math.min(max,ModFont.width(mc.font,label)+40),elapsed,14);
        int w=Math.min(max,Math.round(width)),x=(g.guiWidth()-w)/2,y=Math.round(offset.get());
        UiTheme.rrect(g,x,y,w,21,10,0xED090D1A);
        UiTheme.rrectBorder(g,x,y,w,21,10,UiTheme.withAlpha(color,0.5f));
        for (int i=0;i<4;i++) {
            int h=3+Math.round((3+6*ChromaEngine.beat())*(0.5f+0.5f*(float)Math.sin(i*2+now/1.7e8)));
            UiTheme.rrect(g,x+9+i*3,y+10-h/2,2,h,1,color);
        }
        ModFont.draw(g,mc.font,ModFont.head(mc.font,label,Math.max(1,w-34)),x+25,y+6,0xFFF5F7FF,false);
        float progress=toast?(until-now)/3e9f:combo>1?combo/10f:music?MusicPlayer.position()/(float)Math.max(1,MusicPlayer.duration()):0;
        if (progress>0) UiTheme.fill(g,x+11,y+19,x+11+Math.round((w-22)*Math.min(1,progress)),y+20,color);
    }
}
