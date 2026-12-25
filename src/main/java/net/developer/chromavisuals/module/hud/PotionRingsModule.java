package net.developer.chromavisuals.module.hud;

import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.HudDraggable;
import net.developer.chromavisuals.api.module.ModeSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.client.HudStyle;
import net.developer.chromavisuals.client.ModFont;
import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Панель зелий: у каждого эффекта - иконка внутри кольца-таймера цвета эффекта,
 * под ним оставшееся время. Кольцо убывает по мере действия. Может заменить стандартные значки.
 */
public class PotionRingsModule extends Module implements HudDraggable {

    public static PotionRingsModule INSTANCE;

    private static final int RING = 22;
    private static final int FRAMES = 32;
    private static final int COLS = 8;

    private final NumberSetting x = register(new NumberSetting("X", "Horizontal position", 0, 4000, 1, 6, " px"));
    private final NumberSetting y = register(new NumberSetting("Y", "Vertical position", 0, 4000, 1, 120, " px"));
    private final ModeSetting layout = register(new ModeSetting("Layout", "Effects in a row or in a column with names",
            new String[]{"Row", "Column"}, 0));
    private final BooleanSetting hideVanilla = register(new BooleanSetting("Hide Vanilla Icons",
            "Hide the standard effect icons in the top right corner", true));
    private final BooleanSetting blink = register(new BooleanSetting("Blink When Ending", "The ring blinks during the last 10 seconds", true));
    private final NumberSetting scale = register(new NumberSetting("Scale", "Size of the panel", 0.6f, 2f, 0.05f, 1f, "x"));

    private record Timer(int max,int last,int amp) {}
    private final Map<Holder<MobEffect>,Timer> timers=new HashMap<>();
    private Object world,owner;private int shownWidth=140,shownHeight=36;

    public PotionRingsModule() {
        super("Potion Rings", "Effects as shrinking rings", Category.HUD, false);
        INSTANCE = this;
        this.x.setVisible(false);
        this.y.setVisible(false);
    }

    @Override protected void onDisable(){timers.clear();owner=world=null;}
    /** Скрывать ли ванильные значки эффектов (проверяется заменой HUD-элемента). */
    public boolean hidesVanilla() {
        return this.isEnabled() && this.hideVanilla.get() && ModConfig.hudEnabled;
    }

    private List<MobEffectInstance> effects(Minecraft mc) {
        List<MobEffectInstance> list = new ArrayList<>();
        if (mc.player == null) {
            return list;
        }
        for (MobEffectInstance e : mc.player.getActiveEffects()) {
            if (e.showIcon()) {
                list.add(e);
            }
        }
        list.sort(Comparator.comparing((MobEffectInstance e) -> !e.getEffect().value().isBeneficial())
                .thenComparing(e -> e.getEffect().getRegisteredName()));
        return list;
    }

    private int cell() {
        return RING + 10;
    }

    @Override
    public void renderHud(GuiGraphicsExtractor g, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || !ModConfig.hudEnabled) {
            return;
        }

        if(world!=mc.level||owner!=mc.player){timers.clear();world=mc.level;owner=mc.player;}
        List<MobEffectInstance> list=this.effects(mc);
        timers.keySet().removeIf(h->!mc.player.hasEffect(h));
        boolean editing = mc.screen instanceof net.minecraft.client.gui.screens.ChatScreen;
        if (list.isEmpty() && !editing) {
            return;
        }

        Font font = mc.font;
        float s=scale.get();
        float combined=s*HudViewport.scale(hudScale());
        boolean column=layout.index()==1;
        int maxW=HudViewport.logical(g.guiWidth(),combined),maxH=HudViewport.logical(g.guiHeight(),combined);
        if(maxW<this.cell()||maxH<RING+14)return;
        int maxRows=column?Math.max(1,(maxH+3)/(RING+9)):Math.max(1,(maxW+3)/(this.cell()+3));
        int visible=Math.min(list.size(),maxRows);
        int contentW=column?this.cell():Math.max(1,visible)*(this.cell()+3)-3;
        if(column)for(int j=0;j<visible;j++){
            MobEffectInstance v=list.get(j);
            String nm=v.getEffect().value().getDisplayName().getString()+(v.getAmplifier()>0?" "+roman(v.getAmplifier()+1):"");
            contentW=Math.max(contentW,RING+28+Math.max(ModFont.width(font,nm),ModFont.width(font,v.isInfiniteDuration()?"∞":formatTime(v.getDuration()))));
        }
        shownWidth=Math.round(Math.min(contentW,maxW)*s);
        shownHeight=Math.round((column?Math.max(RING+14,visible*(RING+9)-3):RING+14)*s);
        int px=HudViewport.clampPosition(Math.round(x.get()),g.guiWidth(),shownWidth,hudScale());
        int py=HudViewport.clampPosition(Math.round(y.get()),g.guiHeight(),shownHeight,hudScale());

        g.pose().pushMatrix();
        g.pose().translate(px, py);
        g.pose().scale(s, s);


        if (list.isEmpty()) {
            HudStyle.island(g, 0, 0, this.cell(), RING + 14, 0.6f);
            UiTheme.textCentered(g, font, "FX", this.cell() / 2, (RING + 14) / 2 - 4, UiTheme.TEXT_FAINT);
        }

        int i = 0;
        for(MobEffectInstance e:list) {
            int dur=e.getDuration();
            Timer prior=timers.get(e.getEffect());
            int max=prior==null||prior.last<0||dur>prior.last+1||prior.amp!=e.getAmplifier()?dur:Math.max(prior.max,dur);
            timers.put(e.getEffect(),new Timer(max,dur,e.getAmplifier()));
            if(i>=visible)continue;
            float frac = e.isInfiniteDuration() ? 1f : Math.max(0f, Math.min(1f, dur / (float) Math.max(1, max)));

            String time = e.isInfiniteDuration() ? "∞" : formatTime(dur);
            String level = e.getAmplifier() > 0 ? roman(e.getAmplifier() + 1) : "";
            int color = 0xFF000000 | e.getEffect().value().getColor();

            int cx, cy, cw, ch;
            if (column) {
                String name = e.getEffect().value().getDisplayName().getString() + (level.isEmpty() ? "" : " " + level);
                cw=Math.min(maxW,RING+20+Math.max(ModFont.width(font,name),ModFont.width(font,time)));
                ch = RING + 6;
                cx = 0;
                cy = i * (ch + 3);
                HudStyle.island(g, cx, cy, cw, ch, 1f);
                this.ring(g, cx + 3, cy + 3, frac, color, e);
                ModFont.draw(g,font,ModFont.head(font,name,cw-RING-14),cx+RING+9,cy+5,UiTheme.TEXT,HudStyle.style()!=HudStyle.GLASS);
                ModFont.draw(g,font,ModFont.head(font,time,cw-RING-14),cx+RING+9,cy+15,UiTheme.withAlpha(color,1f),false);
            } else {
                cw = this.cell();
                ch = RING + 14;
                cx = i * (cw + 3);
                cy = 0;
                HudStyle.island(g, cx, cy, cw, ch, 1f);
                this.ring(g, cx + (cw - RING) / 2, cy + 2, frac, color, e);
                UiTheme.textCentered(g, font, time, cx + cw / 2, cy + RING + 3, UiTheme.TEXT);
                if (!level.isEmpty()) {
                    UiTheme.text(g, font, level, cx + cw - 3 - ModFont.width(font, level), cy + 2, color);
                }
            }
            i++;
        }
        g.pose().popMatrix();
    }

    private void ring(GuiGraphicsExtractor g, int x, int y, float frac, int color, MobEffectInstance e) {
        boolean ending = !e.isInfiniteDuration() && e.getDuration() < 200;
        float a = 1f;
        if (ending && this.blink.get()) {
            a = 0.45f + 0.55f * (float) (0.5 + 0.5 * Math.cos(System.currentTimeMillis() / 160.0));
        }

        int size = RING * Math.max(1, Math.min(4, UiTheme.deviceScale));
        Identifier tex = Identifier.fromNamespaceAndPath("chromavisuals", "textures/hud/rings_" + size + ".png");
        int texW = size * COLS;
        int texH = size * (FRAMES / COLS);

        // дорожка (полное кольцо, приглушённое)
        int full = FRAMES - 1;
        g.blit(RenderPipelines.GUI_TEXTURED, tex, x, y, (float) ((full % COLS) * size), (float) ((full / COLS) * size),
                RING, RING, size, size, texW, texH, UiTheme.withAlpha(0xFFFFFFFF, 0.12f));

        int frame = Math.max(0, Math.min(FRAMES - 1, Math.round(frac * FRAMES) - 1));
        if (frac > 0.01f) {
            g.blit(RenderPipelines.GUI_TEXTURED, tex, x, y, (float) ((frame % COLS) * size), (float) ((frame / COLS) * size),
                    RING, RING, size, size, texW, texH, UiTheme.withAlpha(color, a));
        }

        Identifier sprite = Gui.getMobEffectSprite(e.getEffect());
        g.blitSprite(RenderPipelines.GUI_TEXTURED, sprite, x + 5, y + 5, 12, 12, UiTheme.withAlpha(0xFFFFFFFF, Math.max(0.6f, a)));
    }

    private static String formatTime(int ticks) {
        int sec = ticks / 20;
        if (sec >= 3600) {
            return (sec / 3600) + "h";
        }
        return (sec / 60) + ":" + String.format("%02d", sec % 60);
    }

    private static String roman(int n) {
        String[] r = {"", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};
        return n >= 0 && n < r.length ? r[n] : Integer.toString(n);
    }

    // ---- HudDraggable ----

    @Override
    public String hudLabel() {
        return this.name();
    }

    @Override
    public int hudX() {
        return HudViewport.clampPosition(Math.round(x.get()),Minecraft.getInstance().getWindow().getGuiScaledWidth(),shownWidth,hudScale());
    }

    @Override
    public int hudY() {
        return HudViewport.clampPosition(Math.round(y.get()),Minecraft.getInstance().getWindow().getGuiScaledHeight(),shownHeight,hudScale());
    }

    @Override public int hudWidth(){return shownWidth;}
    @Override public int hudHeight(){return shownHeight;}

    @Override
    public void setHudPosition(int hx, int hy) {
        this.x.set(hx);
        this.y.set(hy);
    }
}
