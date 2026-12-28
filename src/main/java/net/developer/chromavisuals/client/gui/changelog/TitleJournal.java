package net.developer.chromavisuals.client.gui.changelog;

import net.developer.chromavisuals.ModConfig;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import java.util.List;

public final class TitleJournal {
    private final Minecraft mc;
    private final Screen owner;
    private int x=4,y=3,w,h,step,page;
    private boolean strip;
    private List<List<JournalPages.Line>> pages;
    private Button previous, next, open;
    private TitleJournal(Minecraft mc,Screen owner) { this.mc=mc; this.owner=owner; }
    public static void register() {
        ScreenEvents.AFTER_INIT.register((mc,screen,w,h)->{
            if (screen instanceof TitleScreen) new TitleJournal(mc,screen).attach(w,h);
        });
    }
    private void attach(int width,int height) {
        // Reserve the central 256px logo and 200px-wide vanilla action stack.
        int gutter=width/2-128-x-5;
        step=mc.font.lineHeight+3;
        int maxH=Math.min((int)(height*.70),height-y-24);
        strip=gutter<132 || maxH<80;
        // Optional Last Server button and third-party top-left widgets keep priority.
        int occupiedRight=0, occupiedBottom=0;
        for (var widget:Screens.getWidgets(owner)) {
            if (widget.visible && widget.getY()<27 && widget.getX()<Math.max(154,gutter)) {
                occupiedRight=Math.max(occupiedRight,widget.getX()+widget.getWidth());
                occupiedBottom=Math.max(occupiedBottom,widget.getY()+widget.getHeight());
            }
        }
        if (strip) {
            if (occupiedRight>0) x=occupiedRight+4;
            w=Math.min(320,width-x-4);
            if (w<82) { x=4;y=Math.max(y,occupiedBottom+2);w=Math.min(240,width-8); }
            h=Math.min(24,(int)(height*.70));
            open=add(JournalPaint.title(),x,y,w,h,()->show());
            open.setTooltip(Tooltip.create(Component.literal(JournalPaint.tr("Открыть журнал изменений","Open release notes"))));
        } else {
            if (occupiedBottom>0) y=occupiedBottom+4;
            w=Math.min(252,gutter);
            maxH=Math.min((int)(height*.70),height-y-24);
            int rows=Math.max(1,(maxH-62)/step);
            pages=JournalPages.paginate(JournalPages.recent(ReleaseJournal.all()),ModConfig.descriptionsRussian,
                    mc.font::width,w-22,rows);
            int used=pages.stream().mapToInt(List::size).max().orElse(1);
            h=Math.min(maxH,62+Math.max(1,used)*step);
            int foot=y+h-18;
            previous=add("<",x,foot,20,18,()->turn(-1));
            open=add(JournalPaint.tr("Читать","Read"),x+22,foot,w-44,18,()->show());
            next=add(">",x+w-20,foot,20,18,()->turn(1));
            previous.setTooltip(Tooltip.create(Component.literal(JournalPaint.tr("Предыдущая страница","Previous page"))));
            next.setTooltip(Tooltip.create(Component.literal(JournalPaint.tr("Следующая страница","Next page"))));
            turn(0);
        }
        ScreenEvents.afterExtract(owner).register((screen,g,mx,my,t)->draw(g,mx,my));
    }
    private void show() { mc.setScreen(new ChangelogScreen(owner)); }
    private Button add(String text,int x,int y,int w,int h,Runnable action) {
        var b=Button.builder(Component.literal(text),it->action.run()).bounds(x,y,w,h).build();
        Screens.getWidgets(owner).add(b); return b;
    }
    private void turn(int delta) {
        page=Math.clamp(page+delta,0,pages.size()-1);
        previous.active=page>0; next.active=page+1<pages.size();
        open.setMessage(Component.literal(JournalPaint.tr("Читать","Read")+"  "+(page+1)+"/"+pages.size()));
    }
    private void draw(GuiGraphicsExtractor g,int mx,int my) {
        var f=mc.font;
        if (strip) {
            JournalPaint.box(g,x,y,w,h);
            boolean highlight=open.isFocused()||(mx>=x && mx<x+w && my>=y && my<y+h);
            if (highlight) g.fill(x,y+h-1,x+w,y+h,JournalPaint.MINT);
            String brand="Chroma Visuals";
            int left=x+5;
            JournalPaint.fit(g,f,brand,left,y+2,w-10,JournalPaint.INK);
            int vx=left+f.width(brand)+5;
            String version=w>=220?JournalPaint.version():ReleaseJournal.all().isEmpty()?"":ReleaseJournal.all().getFirst().label();
            JournalPaint.fit(g,f,version,vx,y+2,x+w-4-vx,JournalPaint.MUTED);
            String label=JournalPaint.title()+" › ";
            JournalPaint.fit(g,f,label,left,y+13,w-10,JournalPaint.MINT);
            var all=ReleaseJournal.all();
            if (!all.isEmpty()&&!all.getFirst().entries().isEmpty()) {
                int nx=left+f.width(label);
                JournalPaint.fit(g,f,all.getFirst().entries().getFirst().text(ModConfig.descriptionsRussian),nx,y+13,x+w-4-nx,JournalPaint.INK);
            }
        } else {
            JournalPaint.box(g,x,y,w,h-19);
            JournalPaint.fit(g,f,"Chroma Visuals",x+7,y+5,w-14,JournalPaint.INK);
            JournalPaint.fit(g,f,JournalPaint.version(),x+7,y+16,w-14,JournalPaint.MUTED);
            g.fill(x+7,y+28,x+w-7,y+29,0xFF344258);
            JournalPaint.fit(g,f,JournalPaint.title(),x+7,y+33,w-14,JournalPaint.MUTED);
            JournalPaint.lines(g,f,pages.get(page),x+8,y+45,step);
        }
    }
}
