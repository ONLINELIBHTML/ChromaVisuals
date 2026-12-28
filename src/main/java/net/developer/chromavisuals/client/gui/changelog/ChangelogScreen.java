package net.developer.chromavisuals.client.gui.changelog;

import net.developer.chromavisuals.ModConfig;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import java.util.List;

/** One reader for title screen and in-world J menu. ESC returns to the same screen instance. */
public final class ChangelogScreen extends Screen {
    private final Screen parent;
    private boolean archive;
    private int page,x,y,w,h,step;
    private Button previous,next;
    private List<List<JournalPages.Line>> pages;
    public ChangelogScreen(Screen parent) { super(Component.literal(JournalPaint.title()));this.parent=parent; }
    @Override protected void init() {
        super.init();
        w=Math.min(428,width-12);
        h=Math.min(382,(int)(height*.70));
        x=(width-w)/2;y=(height-h)/2;
        step=font.lineHeight+3;
        int cap=Math.max(1,(h-61)/step);
        var releases=ReleaseJournal.all();
        pages=JournalPages.paginate(archive?releases:JournalPages.recent(releases),ModConfig.descriptionsRussian,
                font::width,w-26,cap);
        int by=y+h-22,bw=Math.min(72,Math.max(42,w/5));
        add(JournalPaint.tr("Назад","Back"),x+6,by,bw,this::onClose);
        int middle=w-2*(bw+8);
        previous=add("<",x+8+bw,by,Math.min(34,middle/4),()->turn(-1));
        next=add(">",x+w-bw-8-Math.min(34,middle/4),by,Math.min(34,middle/4),()->turn(1));
        add(archive?JournalPaint.tr("Свежие","Recent"):JournalPaint.tr("Архив","Archive"),x+w-bw-6,by,bw,()->{
            archive=!archive;page=0;rebuildWidgets();
        });
        turn(0);
    }
    private Button add(String text,int x,int y,int w,Runnable action) {
        return addRenderableWidget(Button.builder(Component.literal(text),b->action.run()).bounds(x,y,w,18).build());
    }
    private void turn(int delta) {
        page=Math.clamp(page+delta,0,pages.size()-1);
        previous.active=page>0; next.active=page+1<pages.size();
    }
    @Override public void onClose() { if (minecraft!=null) minecraft.setScreen(parent); }
    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float delta) {
        JournalPaint.box(g,x,y,w,h);
        String title=JournalPaint.title()+(archive?JournalPaint.tr(" · Архив"," · Archive"):"");
        JournalPaint.fit(g,font,title,x+10,y+7,w-20,JournalPaint.INK);
        JournalPaint.fit(g,font,"Chroma Visuals · "+JournalPaint.version(),x+10,y+19,w-20,JournalPaint.MUTED);
        g.fill(x+10,y+31,x+w-10,y+32,0xFF344258);
        JournalPaint.lines(g,font,pages.get(page),x+10,y+36,step);
        String number=(page+1)+" / "+pages.size();
        g.text(font,number,x+(w-font.width(number))/2,y+h-17,JournalPaint.INK,false);
        super.extractRenderState(g,mx,my,delta);
    }
}
