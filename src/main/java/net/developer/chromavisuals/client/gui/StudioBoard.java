package net.developer.chromavisuals.client.gui;

/** Единая раскладка карточек и областей нажатия в координатах меню. */
public final class StudioBoard {
    public interface Canvas {
        void box(int x,int y,int w,int h,int radius,int color);
        void line(float x,float y,float u,float v,float weight,int color);
        void text(String s,int x,int y,int width,int color,boolean bold);
    }

    private static final String[] LOOKS = {"Drift", "Aurora", "Nova"};
    private static final String[] RU = {"Лёгкий след", "Аура и орбиты", "Звёздный поток"};
    private static final String[] EN = {"Light trails", "Orbiting halos", "Star shower"};
    private static final String[] SWITCHES = {"Аура", "Круг прыжка", "Шлейф", "Искры удара", "Сияние у ног", "Звёздная пыль"};
    private static final String[] NAMES = {"Aura", "Jump halo", "Trail", "Impact sparks", "Ground aura", "Stardust"};
    private static final String[] COLORS = {"Aurora","Ember","Glacier","Orchid","Auto"};
    private static final int[] FROM = {0xFFAC79FF,0xFFFF649B,0xFF668AFF,0xFF9C76FF,0xFFFCDA93};
    private static final int[] TO = {0xFF35EBDC,0xFFFFB252,0xFF6FFFE7,0xFFFF78CD,0xFF9BB9FF};
    private static final int WHITE = 0xFFF3F5FF, MUTED = 0xFFABAFCD, PANEL = 0xFF171C32;
    public static final int CONTROLS = 22;
    private final int width, compareY, paletteY, toggleY;
    private final int[][] rect = new int[CONTROLS][4];

    public StudioBoard(int width) {
        this.width = width;
        int cardH = width < 318 ? 54 : 88;
        int paletteCols = width < 360 ? 3 : 5;
        compareY = 29 + cardH;
        paletteY = compareY + 121;
        toggleY = paletteY + (paletteCols == 5 ? 52 : 80);
        for (int i=0; i<3; i++) cell(i, i, 3, 29, cardH);
        for (int i=0; i<5; i++) cell(i+3, i, paletteCols, paletteY+15, 28);
        for (int i=0; i<6; i++) cell(i+8,i,width < 318 ? 1 : 2,toggleY+15,31);
        cell(14,0,2,height()-62,32);
        cell(15,1,2,height()-62,32);
        rect[16] = new int[]{width-72,0,72,21};
        cell(17,0,2,compareY+60,28);
        cell(18,1,2,compareY+60,28);
        cell(19,0,2,compareY+88,28);
        cell(20,1,2,compareY+88,28);
        cell(21,0,1,height()-30,30);
    }

    public int height() { return toggleY+15+(width < 318 ? 6 : 3)*31+70; }

    private void cell(int id,int i,int cols,int y,int h) {
        int x = (width+6)*(i%cols)/cols;
        rect[id] = new int[]{x,y + i/cols*h,(width+6)*(i%cols+1)/cols-x-6,h-6};
    }

    public int hit(double x,double y) {
        for (int i=0; i<rect.length; i++) {
            int[] r = rect[i];
            if (x>=r[0] && x<r[0]+r[2] && y>=r[1] && y<r[1]+r[3]) return i;
        }
        return -1;
    }

    public void draw(Canvas c,boolean ru,int look,int livePalette,int liveMask,boolean undo,
                     boolean laptop,int hover,float time,StudioComparison compare,boolean still) {
        int draft=compare.draft();
        boolean pending=draft>=0, after=compare.showingDraft();
        int mask=compare.mask(liveMask), palette=compare.palette(livePalette);
        c.text(ru?"Студия эффектов":"Effects studio",1,6,width-80,WHITE,true);
        int chartW=Math.min(140,width*45/100);
        c.box(0,compareY,width,55,6,0xFF11182C);
        sketch(c,chartW,compareY,mask,FROM[palette],TO[palette],time);
        String view=after?"B: "+LOOKS[draft]:(ru?"A: текущий":"A: current");
        int tx=chartW+6, tw=width-tx-5;
        c.text(view,tx,compareY+5,tw,WHITE,true);
        c.text((ru?"Эскиз · ":"Sketch · ")+Integer.bitCount(mask)+"/6",tx,compareY+21,tw,MUTED,false);
        c.text(pending?COLORS[palette]:(ru?"Выбери пресет":"Pick a preset"),tx,compareY+36,tw,TO[palette],false);
        c.text(pending ? (ru?"ПАЛИТРА · ПРОСМОТР":"PALETTE · PREVIEW") : (ru?"ПАЛИТРА":"PALETTE"),1,paletteY,width,MUTED,true);
        c.text(pending ? (ru?"ЭФФЕКТЫ · ПРОСМОТР":"EFFECTS · PREVIEW") : (ru?"ЭФФЕКТЫ":"EFFECTS"),1,toggleY,width,MUTED,true);
        for (int id=0; id<rect.length; id++) {
            int[] r=rect[id];
            int x=r[0], y=r[1], w=r[2], h=r[3];
            boolean disabled=pending && id>=3 && id<=14 || id==16 && (pending||!undo)
                    || id>=17 && id<=20 && !pending;
            int bg=hover==id && !disabled ? 0xFF2B3457 : PANEL;
            if (id<3) {
                int a=StudioComparison.presetPalette(id);
                int primary=FROM[a], secondary=TO[a];
                boolean picked=pending ? draft==id : look==id;
                c.box(x,y,w,h,7,picked ? secondary : hover==id ? primary : 0xFF353C59);
                c.box(x+1,y+1,w-2,h-2,6,bg);
                if (width>=318) {
                    art(c,x,y,w,id,primary,secondary,time);
                    c.text(LOOKS[id],x+8,y+51,w-20,WHITE,true);
                    c.text((ru?RU:EN)[id],x+8,y+65,w-12,MUTED,false);
                } else {
                    c.box(x+5,y+8,w-10,3,1,secondary);
                    c.text(LOOKS[id],x+5,y+18,w-10,WHITE,true);
                    c.text(picked?(pending?"[B]":"[A]"):(ru?"Эскиз":"Sketch"),x+5,y+32,w-8,MUTED,false);
                }
                if (picked && width>=318) c.text(pending?"B":"A",x+w-13,y+51,12,secondary,true);
            } else if (id<8) {
                int i=id-3;
                c.box(x,y,w,h,5,palette==i ? FROM[i] : bg);
                if (palette==i) c.box(x+1,y+1,w-2,h-2,4,0xFF282341);
                c.box(x+7,y+7,8,8,4,FROM[i]);
                c.box(x+12,y+7,8,8,4,TO[i]);
                c.text((palette==i?">":"")+COLORS[i],x+23,y+7,w-25,WHITE,false);
            } else if (id<14) {
                int i=id-8;
                boolean on=(mask & (1<<i))!=0;
                c.box(x,y,w,h,5,bg);
                c.text((ru?SWITCHES:NAMES)[i],x+9,y+8,w-42,on ? WHITE : MUTED,false);
                c.box(x+w-30,y+7,22,11,5,on ? TO[palette] : 0xFF414764);
                c.box(x+w-(on ? 17 : 28),y+9,7,7,3,on ? 0xFF131D2A : WHITE);
            } else {
                boolean selected=id==17 && !after || id==18 && after;
                String label = switch(id) {
                    case 14 -> laptop ? (ru?"4 ГБ · активно":"4 GB · active") : (ru?"Включить 4 ГБ":"Use 4 GB mode");
                    case 15 -> ru?"Все эффекты":"All effects";
                    case 16 -> ru?"Отменить":"Undo";
                    case 17 -> ru?"A: сейчас":"A: current";
                    case 18 -> pending ? "B: "+LOOKS[draft] : (ru?"B: пресет":"B: preset");
                    case 19 -> ru?"Применить B":"Apply B";
                    case 20 -> ru?"Сбросить B":"Discard B";
                    default -> still ? (ru?"Эскизы: без движения":"Sketches: still") : (ru?"Эскизы: анимация":"Sketches: animated");
                };
                c.box(x,y,w,h,5,disabled ? PANEL : id==14 ? (laptop ? 0xFF16443F : 0xFF533DB6)
                        : selected || id==19 ? 0xFF444077 : bg);
                c.text(label,x+6,y+(h-8)/2,w-10,disabled ? 0xFF8991AE : WHITE,true);
            }
        }
    }

    // A schematic of the six switches, not a render of the game. No GPU resources or world edits.
    private static void sketch(Canvas c,int w,int top,int mask,int a,int b,float time) {
        float cx=w*0.56f, cy=top+30;
        c.line(5,top+45,w-3,top+45,1,0xFF39445D);
        c.box((int)cx-3,(int)cy-15,7,7,1,0xFFDDE6F1);
        c.box((int)cx-4,(int)cy-7,9,14,1,0xFF8EA1B8);
        c.line(cx-2,cy+7,cx-3,cy+14,2,WHITE);
        c.line(cx+2,cy+7,cx+4,cy+14,2,WHITE);
        if ((mask&1)!=0) ellipse(c,cx,cy-4,12,8,a);
        if ((mask&2)!=0) ellipse(c,cx,cy+12,Math.min(26,w*0.28f),4,b);
        if ((mask&4)!=0) {
            float prevX=6,prevY=cy+4;
            for (int i=1;i<=8;i++) {
                float nx=6+(cx-10)*i/8, ny=cy+4+(float)Math.sin(i*0.65+time)*4;
                c.line(prevX,prevY,nx,ny,1.5f,a); prevX=nx; prevY=ny;
            }
        }
        if ((mask&8)!=0) {
            float x=cx+16,y=cy-4;
            c.line(x-4,y,x+4,y,1.5f,b); c.line(x,y-5,x,y+5,1.5f,WHITE);
        }
        if ((mask&16)!=0) ellipse(c,cx,cy+15,16,2,a);
        if ((mask&32)!=0) for (int i=0;i<7;i++) {
            int x=5+i*13%Math.max(1,w-10);
            int y=top+5+(i*7)%23+(int)(Math.sin(time+i)*2);
            c.box(x,y,2,2,0,b);
        }
    }

    private static void ellipse(Canvas c,float x,float y,float rx,float ry,int color) {
        float px=x+rx,py=y;
        for (int i=1;i<=16;i++) {
            double a=Math.PI*i/8;
            float nx=x+rx*(float)Math.cos(a),ny=y+ry*(float)Math.sin(a);
            c.line(px,py,nx,ny,1,color); px=nx;py=ny;
        }
    }

    private static void art(Canvas c,int x,int y,int w,int style,int a,int b,float time) {
        float cx=x+w*0.5f,cy=y+26;
        for (int k=0;k<2;k++) {
            float px=0,py=0;
            int color=k==0 ? a : b;
            for (int i=0;i<=26;i++) {
                float t=i/26f;
                double u=t*Math.PI*2 + k*0.6 + time*0.38;
                float nx,ny;
                if (style==0) {
                    nx=x+9+t*(w-18);
                    ny=cy+(float)Math.sin(u*1.45+k*1.4)*9+(t-0.5f)*10;
                } else {
                    float dx=(float)Math.cos(u)*Math.min(33,w*0.29f);
                    nx=cx+dx;
                    ny=cy+(float)Math.sin(u)*(style==1 ? 8 : 4)+dx*(k==0 ? 1 : -1)*(style==1 ? 0.23f : 0.44f);
                }
                if (i>0) {
                    c.line(px,py,nx,ny,4.5f,(color & 0xFFFFFF)|0x23000000);
                    c.line(px,py,nx,ny,1.15f,color);
                }
                px=nx; py=ny;
            }
        }
        for (int i=0;i<(style==2 ? 15 : 7);i++) {
            float sx=i==0 ? cx : x+10+(i*37)%(w-20);
            float sy=i==0 ? cy : y+8+(i*23)%34;
            float len=i==0 ? (style==2 ? 10f : 5f) : 1.25f+0.8f*(float)Math.sin(time*2+i);
            c.line(sx-len*0.65f,sy,sx+len*0.65f,sy,1,i==0?WHITE:b);
            c.line(sx,sy-len,sx,sy+len,1,WHITE);
        }
    }
}
