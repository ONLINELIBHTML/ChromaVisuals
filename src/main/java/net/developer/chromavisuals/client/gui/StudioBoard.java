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
    private final int width, columns, paletteCols, paletteY, toggleY;
    private final int[][] rect = new int[17][4];

    public StudioBoard(int width) {
        this.width = width;
        columns = width < 318 ? 1 : 3;
        paletteCols = width < 360 ? 3 : 5;
        paletteY = 29 + 3 / columns * 88 + 5;
        toggleY = paletteY + (paletteCols == 5 ? 52 : 80);
        for (int i=0; i<3; i++) cell(i, i, columns, 29, 88);
        for (int i=0; i<5; i++) cell(i+3, i, paletteCols, paletteY+15, 28);
        for (int i=0; i<6; i++) cell(i+8,i,width < 318 ? 1 : 2,toggleY+15,31);
        cell(14,0,2,height()-32,32);
        cell(15,1,2,height()-32,32);
        rect[16] = new int[]{width-72,0,72,21};
    }

    public int height() { return toggleY+15+(width < 318 ? 6 : 3)*31+40; }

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

    public void draw(Canvas c,boolean ru,int look,int palette,int mask,boolean undo,boolean laptop,int hover,float time) {
        c.text(ru?"Студия эффектов":"Effects studio",1,6,width-80,WHITE,true);
        c.text(ru?"ПАЛИТРА":"PALETTE",1,paletteY,width,MUTED,true);
        c.text(ru?"ЭФФЕКТЫ":"EFFECTS",1,toggleY,width,MUTED,true);
        for (int id=0; id<rect.length; id++) {
            int[] r=rect[id];
            int x=r[0], y=r[1], w=r[2], h=r[3];
            int bg = hover == id ? 0xFF2B3457 : PANEL;
            if (id < 3) {
                int a = id==0 ? 2 : id==1 ? 0 : 3;
                int primary = FROM[a], secondary = TO[a];
                c.box(x,y,w,h,7,look==id ? secondary : hover==id ? primary : 0xFF353C59);
                c.box(x+1,y+1,w-2,h-2,6,hover==id ? bg : 0xFF11152B);
                art(c,x,y,w,id,primary,secondary,time);
                c.text(LOOKS[id],x+10,y+51,w-20,WHITE,true);
                c.text((ru?RU:EN)[id],x+10,y+65,w-16,MUTED,false);
                if (look==id) c.box(x+w-16,y+53,6,6,3,secondary);
            } else if (id<8) {
                int i=id-3;
                c.box(x,y,w,h,5,palette==i ? FROM[i] : bg);
                if (palette==i) c.box(x+1,y+1,w-2,h-2,4,0xFF282341);
                c.box(x+7,y+7,8,8,4,FROM[i]);
                c.box(x+12,y+7,8,8,4,TO[i]);
                c.text(COLORS[i],x+25,y+7,w-28,WHITE,false);
            } else if (id<14) {
                int i=id-8;
                boolean on=(mask & (1<<i))!=0;
                c.box(x,y,w,h,5,bg);
                c.text((ru?SWITCHES:NAMES)[i],x+9,y+8,w-42,on ? WHITE : MUTED,false);
                c.box(x+w-30,y+7,22,11,5,on ? TO[palette] : 0xFF414764);
                c.box(x+w-(on ? 17 : 28),y+9,7,7,3,on ? 0xFF131D2A : WHITE);
            } else {
                String label = switch(id) {
                    case 14 -> laptop ? (ru?"4 ГБ  •  активно":"4 GB  •  active") : (ru?"Включить 4 ГБ":"Use 4 GB mode");
                    case 15 -> ru?"Все эффекты":"All effects";
                    default -> ru?"Отменить":"Undo";
                };
                c.box(x,y,w,h,5,id==14 ? (laptop ? 0xFF16443F : 0xFF533DB6) : bg);
                c.text(label,x+10,y+(h-8)/2,w-14,id==16 && !undo ? 0xFF777F9F : WHITE,true);
            }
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
