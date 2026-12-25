package net.developer.chromavisuals.module.hud;

import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ModeSetting;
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
    private final ModeSetting layout = register(new ModeSetting("Layout","Compact line or a source label and message",
            new String[]{"Compact","Signal"},1));
    private final BooleanSetting still = register(new BooleanSetting("Reduce Motion","Snap to content width without sliding",false));
    private static DynamicIslandModule instance;
    private String message, comboLabel = "";
    private int color, lastCombo;
    private long until, previous, noticeDuration;
    private Object noticeToken, drawnNotice;
    private int drawnX, drawnY, drawnW, drawnH;
    private float width;
    private Object noticeWorld;

    public DynamicIslandModule() {
        super("Dynamic Island","Music, notifications and combos in one panel",Category.HUD,false);
        instance=this;
    }

    static void notify(Object token,String title,String text,int color,long lifeMillis) {
        if (instance==null || !instance.isEnabled()) return;
        instance.noticeWorld=Minecraft.getInstance().level;
        instance.message = text.isBlank() ? title : title + "  ·  " + text;
        instance.color = color;
        instance.noticeToken=token;
        instance.noticeDuration=Math.max(1L,lifeMillis)*1_000_000L;
        instance.until = System.nanoTime() + instance.noticeDuration;
    }

    static boolean draws(Object token) {
        return instance!=null && instance.isEnabled() && instance.drawnNotice==token;
    }

    static int belowIfOverlapping(int x,int w,int y,int h) {
        if(instance==null || !instance.isEnabled() || instance.drawnH==0
                || !HudNoticeLanes.intersects(x,w,instance.drawnX,instance.drawnW)
                || !HudNoticeLanes.intersects(y,h,instance.drawnY,instance.drawnH)) return y;
        return instance.drawnY+instance.drawnH+HudNoticeLanes.GAP;
    }

    @Override
    protected void onDisable() {
        message = null;
        noticeToken=drawnNotice=null; drawnH=0;
        noticeWorld=null;
        previous = 0;
        width = 0;
    }

    @Override
    public void renderHud(GuiGraphicsExtractor g, DeltaTracker dt) {
        drawnH=0; drawnNotice=null;
        Minecraft mc = Minecraft.getInstance();
        if(noticeWorld!=mc.level){message=null;noticeWorld=mc.level;}
        if (mc.player == null || mc.options.hideGui || !ModConfig.hudEnabled) return;
        long now = System.nanoTime();
        long remaining = message == null ? 0 : until - now;
        if (remaining <= 0) {message = null; noticeToken=null;}
        int combo = CombatTracker.combo();
        var track = MusicPlayer.current();
        HudClarity.Source source = HudClarity.source(remaining, combo, track != null && MusicPlayer.isPlaying());
        boolean signal = layout.index() == 1;
        boolean ru = ModConfig.descriptionsRussian;
        String kind = ru ? source.ru : source.en;
        String label;
        double progress = 0;
        int accent = source == HudClarity.Source.NOTICE ? color : UiTheme.hudAccent();
        switch (source) {
            case NOTICE -> {
                label = message;
                progress = remaining / (double)noticeDuration;
            }
            case COMBO -> {
                if (lastCombo != combo) {
                    lastCombo = combo;
                    comboLabel = "×" + combo;
                }
                label = comboLabel;
                progress = combo / 10.0;
            }
            case MUSIC -> {
                label = track.title;
                long duration = MusicPlayer.duration();
                if (duration > 0) progress = MusicPlayer.position() / (double)duration;
            }
            default -> label = ChromaEngine.stats();
        }
        if (label == null || label.isBlank()) return;

        int cap = HudClarity.cap(g.guiWidth()), h = signal ? 27 : 21;
        if (cap == 0 || g.guiHeight() < h) return;
        int labelW = ModFont.width(mc.font, label), kindW = signal ? ModFont.width(mc.font, kind) : 0;
        int goal = HudClarity.goal(cap, labelW, kindW);
        width = HudClarity.nextWidth(width, goal, now - previous, still.get());
        previous = now;
        int w = Math.min(cap, Math.round(width)), x = (g.guiWidth() - w) / 2;
        int floor=HudNoticeLanes.vanillaFloor(x,w,g.guiWidth()), oy=0, oh=0;
        var mark=HudPack2Modules.WatermarkModule.instance;
        if(mark!=null && mark.isEnabled() && HudNoticeLanes.intersects(x,w,mark.hudDrawX(),HudNoticeLanes.extent(mark.hudWidth(),mark.hudScale()))) {
            oy=mark.hudDrawY(); oh=HudNoticeLanes.extent(mark.hudHeight(),mark.hudScale());
        }
        int y=HudNoticeLanes.freeY(Math.round(offset.get()),h,floor,g.guiHeight(),oy,oh);
        if(y<0) return; // Notifications retain ownership if no readable island fits.
        drawnX=x; drawnY=y; drawnW=w; drawnH=h;
        int available = w - HudClarity.TEXT_X - 8;
        // Fixed high-contrast ink. Theme colour is a secondary cue, never required to distinguish sources.
        UiTheme.rrectExact(g, x, y, w, h, 7, 0xF00D1220);
        UiTheme.rrectExact(g, x + 5, y + (h - 14) / 2, 15, 14, 4, 0xFF303B51);
        drawGlyph(g, source, x + 8, y + (h - 8) / 2);
        if (signal) {
            ModFont.draw(g, mc.font, kindW <= available ? kind : ModFont.head(mc.font, kind, available),
                    x + HudClarity.TEXT_X, y + 3, 0xFFC1CBDC, false);
        }
        ModFont.draw(g, mc.font, labelW <= available ? label : ModFont.head(mc.font,label,available),
                x + HudClarity.TEXT_X, y + (signal ? 14 : 6), 0xFFF7F9FF, false);
        if (source != HudClarity.Source.STATS) {
            int rail = w - HudClarity.TEXT_X - 8;
            int start = x + HudClarity.TEXT_X, lineY = y + h - 3;
            g.fill(start, lineY, start + rail, lineY + 1, 0xFF455168);
            int filled = HudClarity.progressPixels(rail, progress);
            if (filled > 0) g.fill(start, lineY, start + filled, lineY + 1,
                    UiTheme.lerpColor(accent | 0xFF000000, 0xFFFFFFFF, 0.40f));
        }
        if(source==HudClarity.Source.NOTICE) drawnNotice=noticeToken;
    }

    /** Original block glyphs: no textures, font symbols, animated equalizer or per-frame arrays. */
    private static void drawGlyph(GuiGraphicsExtractor g, HudClarity.Source source, int x, int y) {
        int ink = 0xFFF7F9FF;
        switch (source) {
            case NOTICE -> {
                g.fill(x+3,y,x+6,y+5,ink);
                g.fill(x+3,y+6,x+6,y+8,ink);
            }
            case COMBO -> {
                g.fill(x,y+1,x+2,y+3,ink); g.fill(x+2,y+3,x+4,y+5,ink); g.fill(x,y+5,x+2,y+7,ink);
                g.fill(x+4,y+1,x+6,y+3,ink); g.fill(x+6,y+3,x+8,y+5,ink); g.fill(x+4,y+5,x+6,y+7,ink);
            }
            case MUSIC -> {
                g.fill(x+3,y,x+8,y+2,ink); g.fill(x+3,y+2,x+5,y+7,ink); g.fill(x,y+6,x+5,y+8,ink);
            }
            case STATS -> {
                g.fill(x,y+5,x+2,y+8,ink); g.fill(x+3,y+3,x+5,y+8,ink); g.fill(x+6,y,x+8,y+8,ink);
            }
        }
    }
}
