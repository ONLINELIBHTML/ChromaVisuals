package net.developer.chromavisuals.client.gui;

import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.ModeSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.ModuleManager;
import net.developer.chromavisuals.api.module.Setting;
import net.developer.chromavisuals.client.gui.components.UiElement;
import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;

public final class StudioPanel extends UiElement implements StudioBoard.Canvas {
    private static final String[] TOGGLES = {"Aura", "Jump Halo", "Trails", "Impact Sparks", "Ground Aura", "Ambient Mist"};
    private static final String NEON = "Neon Studio";
    private static final Map<String,Module> modules = new HashMap<>();
    private static final Map<String,Setting> settings = new HashMap<>();
    private static final ArrayDeque<Runnable> history = new ArrayDeque<>();
    private static int look = -1;
    private static BooleanSetting motionSetting() {
        return (BooleanSetting)settings.get("Neon Studio/Color Flow");
    }
    private final StudioBoard board;
    private final StudioComparison comparison = new StudioComparison();
    private final Runnable browse;
    private GuiGraphicsExtractor g;
    private Font font;

    StudioPanel(int width,Runnable browse) {
        this.browse = browse;
        board = new StudioBoard(width);
        size(width,board.height());
        initModules();
    }

    private static void initModules() {
        if (modules.isEmpty()) {
            for (Module m : ModuleManager.all()) {
                modules.put(m.name(),m);
                for (Setting s : m.settings()) settings.put(m.name()+"/"+s.name(),s);
            }
        }
    }

    static final String[] PLACES = {"Solo","FunTime","HolyWorld","ReallyWorld","Other"};
    private static final String[] MODES = {"Neon Studio/Neon Palette","Neon Studio/Halo Style","Aura/Shape",
            "Trails/Style","Motion Art/Companion","Motion Art/Season","Neon Studio/Spark Shape","Aura/Aura Finish"};

    static int slot() {
        var data=net.minecraft.client.Minecraft.getInstance().getCurrentServer();
        return net.developer.chromavisuals.module.visuals.NeonPalette.slot(data==null?null:data.ip);
    }

    static String code() {
        int bits=0;
        for (int i=0;i<6;i++) if (on(i)) bits |= 1<<i;
        if (modules.get("Motion Art").isEnabled()) bits |= 64;
        if (modules.get("Dynamic Island").isEnabled()) bits |= 128;
        StringBuilder out=new StringBuilder(String.format("CV1-%02x%x",bits,ModConfig.menuTheme));
        for (String key : MODES) out.append(mode(key).index());
        return out.append(modules.get(NEON).isEnabled()?1:0).toString();
    }

    static boolean apply(String code) {
        if (!valid(code)) return false;
        int bits=Integer.parseInt(code.substring(4,6),16);
        Edit edit=new Edit();
        int previous=ModConfig.menuTheme;
        edit.undo.push(()->ModConfig.menuTheme=previous);
        ModConfig.menuTheme=Character.digit(code.charAt(6),16);
        for (int i=0;i<6;i++) edit.toggle(i,(bits & (1<<i))!=0);
        edit.enable("Motion Art",(bits&64)!=0);
        edit.enable("Dynamic Island",(bits&128)!=0);
        for (int i=0;i<MODES.length;i++) edit.set(MODES[i],code.charAt(7+i)-'0');
        edit.enable(NEON,code.endsWith("1"));
        edit.finish(-1);
        ModuleManager.syncGroups();
        return true;
    }

    private static boolean valid(String code) {
        return code!=null && code.matches("CV1-[0-9a-fA-F]{2}[0-9a-cA-C][0-4][0-4][0-6][0-4][0-2][0-4][0-3][0-2][01]");
    }

    public static void connection(boolean joined) {
        initModules();
        if (ModConfig.sceneBackup!=null) {
            apply(ModConfig.sceneBackup);
            ModConfig.sceneBackup=null;
        }
        if (joined && ModConfig.autoProfile && valid(ModConfig.sceneCodes[slot()])) {
            ModConfig.sceneBackup=code();
            apply(ModConfig.sceneCodes[slot()]);
        }
        history.clear();
    }

    private static ModeSetting mode(String key) { return (ModeSetting)settings.get(key); }
    private static boolean on(int i) {
        if (i==1 || i==3) return modules.get(NEON).isEnabled() && ((BooleanSetting)settings.get(NEON+"/"+TOGGLES[i])).get();
        return modules.get(TOGGLES[i]).isEnabled();
    }

    private static final class Edit {
        private final ArrayDeque<Runnable> undo = new ArrayDeque<>();

        void enable(String name, boolean value) {
            Module m=modules.get(name);
            boolean old=m.isEnabled();
            if (old == value) return;
            undo.push(() -> m.setEnabled(old));
            m.setEnabled(value);
        }

        void set(String key, int value) {
            ModeSetting m=mode(key);
            int old=m.index();
            if (old==value) return;
            undo.push(() -> m.setIndex(old));
            m.setIndex(value);
        }

        void flag(String key, boolean value) {
            BooleanSetting m=(BooleanSetting)settings.get(key);
            boolean old=m.get();
            if (old==value) return;
            undo.push(() -> m.set(old));
            m.set(value);
        }

        void toggle(int i,boolean value) {
            if (i==1 || i==3) {
                if (value) enable(NEON,true);
                flag(NEON+"/"+TOGGLES[i],value);
            } else enable(TOGGLES[i],value);
        }

        void preset(int id) {
            enable(NEON,true);
            flag(NEON+"/Neon Glass",true);
            set(NEON+"/Neon Palette",StudioComparison.presetPalette(id));
            set(NEON+"/Halo Style",id);
            set(NEON+"/Neon Detail",0);
            int mask = StudioComparison.presetMask(id);
            for (int i=0;i<6;i++) toggle(i,(mask & (1<<i))!=0);
            set("Aura/Aura Finish",id==2?2:1);
            set("Aura/Shape",id==2?3:2);
            set("Ground Aura/Style",id==2?6:1);
            set("Ground Aura/Color Mode",3);
            set("Trails/Style",id==0?0:2);
            set("Trails/Colors",4);
            set("Ambient Mist/Mist Type",7);
            set("Ambient Mist/Colors",4);
            enable("Glow Effects",true);
            set("Glow Effects/Shape",id==0?4:3);

        }

        void finish(int selected) {
            int previous=look;
            if (undo.isEmpty() && previous==selected) return;
            look=selected;
            history.push(() -> {
                undo.forEach(Runnable::run);
                look=previous;
            });
            if (history.size()>12) history.removeLast();
        }
    }

    @Override
    public boolean mouseClicked(double mx,double my,int button) {
        int id=board.hit(mx-x,my-y);
        if (button!=0 || id<0) return false;
        if (id<3) { comparison.select(id); return true; }
        if (id==17 || id==18) { comparison.side(id==18); return true; }
        if (id==19) {
            comparison.apply(selected -> {
                Edit edit=new Edit();
                edit.preset(selected);
                edit.finish(selected);
                ModuleManager.syncGroups();
            });
            return true;
        }
        if (id==20) { comparison.cancel(); return true; }
        if (id==21) { ModConfig.studioStillPreview=!ModConfig.studioStillPreview; return true; }
        if (id==15) { comparison.cancel(); browse.run(); return true; }
        // During comparison the palette and switch list are read-only sample values.
        if (comparison.draft()>=0) return true;
        if (id==16) {
            if (!history.isEmpty()) history.pop().run();
        } else {
            Edit change = new Edit();
            if (id<8) {
                change.enable(NEON,true);
                change.set(NEON+"/Neon Palette",id-3);
            } else if (id<14) change.toggle(id-8,!on(id-8));
            else {
                change.set("Optimization/Mode",5);
                change.flag("Optimization/Limit Visual FX",true);
                change.flag("Optimization/Skip Heavy Passes",true);
                change.flag("Optimization/Profile Limits",true);
                change.enable("Optimization",true);
            }
            change.finish(id==14?look:-1);
        }
        ModuleManager.syncGroups();
        return true;
    }

    @Override
    public void render(GuiGraphicsExtractor graphics,Font font,float dt) {
        this.g=graphics;
        this.font=font;
        int mask=0;
        for (int i=0;i<6;i++) if(on(i)) mask |= 1<<i;
        boolean laptop=modules.get("Optimization").isEnabled() && mode("Optimization/Mode").index()==5;
        float time = !ModConfig.studioStillPreview && motionSetting().get()
                ? (System.nanoTime()%1_000_000_000_000L)/1e9f : 0;
        int palette = mode(NEON+"/Neon Palette").index();
        int selected = look;
        if (look >= 0 && (mask != StudioComparison.presetMask(look) || palette != StudioComparison.presetPalette(look))) selected = -1;
        board.draw(this,ModConfig.descriptionsRussian,selected,palette,mask,
                !history.isEmpty(),laptop,hovered?board.hit(mouseX-x,mouseY-y):-1,time,comparison,ModConfig.studioStillPreview);
        this.g=null;
        this.font=null;
    }

    public void box(int a,int b,int w,int h,int r,int c) { UiTheme.rrect(g,x+a,y+b,w,h,r,c); }
    public void line(float a,float b,float u,float v,float weight,int c) { UiTheme.line(g,x+a,y+b,x+u,y+v,weight,c); }
    public void text(String s,int a,int b,int width,int color,boolean bold) {
        if (bold) UiTheme.textBold(g,font,UiTheme.fit(font,s,width),x+a,y+b,color);
        else UiTheme.textFit(g,font,s,x+a,y+b,width,color);
    }
}
