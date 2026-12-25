package net.developer.chromavisuals.module.hud;

import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.HudDraggable;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.client.HudStyle;
import net.developer.chromavisuals.client.ModFont;
import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.EntityHitResult;

import java.util.Locale;

/**
 * Target HUD: панель с информацией о цели - на кого вы смотрите или кого недавно ударили.
 * Имя, расстояние, здоровье (с плавной анимацией), поглощение, броня и сравнение с вашим здоровьем.
 */
public class TargetHudModule extends Module implements HudDraggable {

    private final net.developer.chromavisuals.api.module.ModeSetting style = register(
            new net.developer.chromavisuals.api.module.ModeSetting("Style","Target health display",
                    new String[]{"Classic","Spectrum","Segments","Vitals"},1));
    private final NumberSetting x = register(new NumberSetting("X", "Horizontal position", 0, 4000, 1, 10, " px"));
    private final NumberSetting y = register(new NumberSetting("Y", "Vertical position", 0, 4000, 1, 120, " px"));
    private final NumberSetting width = register(new NumberSetting("Width", "Panel width", 120, 260, 2, 160, " px"));
    private final BooleanSetting showDistance = register(new BooleanSetting("Show Distance", "Distance to the target", true));
    private final BooleanSetting showArmor = register(new BooleanSetting("Show Armor", "Armor points of the target", true));
    private final BooleanSetting showCompare = register(new BooleanSetting(
            "Show Comparison", "Whether you are ahead or behind in health", true));
    private final BooleanSetting mobModel = register(new BooleanSetting("Mob Avatar", "Show the mob model as the avatar instead of a letter", true));
    private final BooleanSetting hearts = register(new BooleanSetting("Hearts", "A row of hearts like in vanilla under the health bar", true));
    private final BooleanSetting smooth = register(new BooleanSetting(
            "Smooth Health", "Use smooth health motion and Vitals damage echo; turn off for instant feedback", true));
    private final NumberSetting holdSeconds = register(new NumberSetting(
            "Hold Time", "How long to keep showing the target after you look away or stop hitting it", 0, 10, 1, 3, " s"));

    private LivingEntity lastTarget;
    private int lastSeenTick;
    private float shownHealth = -1f;
    private LivingEntity shownFor;
    private Object owner, world;
    private long lastFrame, damageUntil;
    private float damageEcho, previousHealth;
    private int hpTenths = -1, maxTenths = -1, shieldTenths = -1, metersTenths = -1, armorPoints = -1;
    private String hpText="", vitalHpText="", shieldText="", distanceText="", armorText="";
    private boolean previousRussian;
    private String clippedName = "", nameSource = "";
    private int nameWidth = -1;

    public TargetHudModule() {
        super("Target HUD", "Info panel about your target",
                Category.HUD, false);
        this.x.setVisible(false);
        this.y.setVisible(false);
    }

    @Override
    protected void onDisable() {
        resetTarget();
        owner=world=null;
    }

    private void resetTarget() {
        lastTarget=shownFor=null;
        shownHealth=-1;
        lastFrame=0;
        damageEcho=previousHealth=0;
        damageUntil=0;
    }

    private LivingEntity resolveTarget(Minecraft mc, LocalPlayer player) {
        int hold = Math.round(this.holdSeconds.get()) * 20;

        if (mc.hitResult instanceof EntityHitResult hit && hit.getEntity() instanceof LivingEntity living && living != player) {
            this.lastTarget = living;
            this.lastSeenTick = player.tickCount;
            return living;
        }

        if (this.lastTarget != null && this.lastTarget.isAlive() && !this.lastTarget.isRemoved()
                && player.tickCount - this.lastSeenTick <= hold) {
            return this.lastTarget;
        }

        this.lastTarget = null;
        LivingEntity hurt = player.getLastHurtMob();

        if (hurt != null && hurt.isAlive() && player.tickCount - player.getLastHurtMobTimestamp() <= hold) {
            return hurt;
        }

        return null;
    }

    private static int healthColor(float ratio) {
        ratio = Math.max(0f, Math.min(1f, ratio));
        int r = ratio < 0.5f ? 229 : Math.round(229 - (229 - 61) * ((ratio - 0.5f) / 0.5f));
        int g = ratio < 0.5f ? Math.round(72 + (200 - 72) * (ratio / 0.5f)) : 200 + Math.round(14 * ((ratio - 0.5f) / 0.5f));
        return 0xFF000000 | (r << 16) | (g << 8) | 0x4D;
    }

    @Override
    public void renderHud(GuiGraphicsExtractor g, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;

        if (player == null || mc.level == null) {
            if (owner!=null) onDisable();
            return;
        }
        if (owner!=player || world!=mc.level) {
            resetTarget();
            owner=player;
            world=mc.level;
        }
        if (mc.options.hideGui || !ModConfig.hudEnabled) return;

        LivingEntity target = this.resolveTarget(mc, player);
        boolean editing = mc.screen instanceof ChatScreen;

        if (target == null && !editing) {
            this.shownHealth = -1f;
            this.shownFor = null;
            this.lastFrame = 0;
            HudStyle.appear("target_hud",false);
            return;
        }

        Font font = mc.font;
        int px = hudX();
        int py = hudY();
        int w = hudWidth();
        int h = hudHeight();
        if (w<120 || h>HudViewport.logical(g.guiHeight(),hudScale())) return;

        String name = target == null ? "Target name" : target.getName().getString();
        float max = target == null ? 20f : Math.max(1f, nonNegative(target.getMaxHealth()));
        float health = target == null ? 14f : nonNegative(target.getHealth());
        float absorption = target == null ? 0f : nonNegative(target.getAbsorptionAmount());
        animate(target,health,max);
        refreshLabels(health,max,absorption,showDistance.get() && target!=null
                ? Math.sqrt(player.distanceToSqr(target)) : -1,
                target!=null ? target.getArmorValue() : 0);

        float appear = HudStyle.appear("target_hud", true);
        if (style.index()==3) {
            renderVitals(g,font,player,target,name,px,py,w,h,health,max,absorption,appear);
            return;
        }
        HudStyle.panel(g, px, py, w, h, appear);

        // Аватар: лицо скина для игроков, буква в круге для мобов
        int face = 24;
        int fx = px + 6;
        int fy = py + 6;
        drawAvatar(g,font,target,name,fx,fy,face);

        int tx = fx + face + 7;
        int right = px + w - 7;

        String distance = metersTenths>=0 ? distanceText : null;
        int distW = distance != null ? ModFont.width(font, distance) + 6 : 0;
        ModFont.drawBold(g, font, fitName(font,name,right-tx-distW), tx, py + 6, 0xFFFFFFFF, false);
        if (distance != null) {
            ModFont.draw(g, font, distance, right - ModFont.width(font, distance), py + 6, HudStyle.LABEL, false);
        }

        // Здоровье: пилюля + поглощение поверх тонкой линией
        int barX = tx;
        int barW = right - tx;
        int barY = py + 18;
        float frac = Math.min(1f, this.shownHealth / max);
        if (style.index() == 0) {
            HudStyle.bar(g,barX,barY,barW,5,frac,healthColor(frac),appear);
        } else {
            int steps = style.index()==1 ? 24 : 10;
            int end = barX+Math.round(barW*frac);
            UiTheme.rrect(g,barX,barY,barW,5,2,UiTheme.withAlpha(0x44FFFFFF,appear));
            for (int i=0;i<steps;i++) {
                int left=barX+barW*i/steps;
                int segmentEnd=Math.min(end,barX+barW*(i+1)/steps-(style.index()==2?1:0));
                int c=net.developer.chromavisuals.module.visuals.NeonStudioModule.spectrum(i/(float)(steps-1));
                if (segmentEnd>left) UiTheme.fill(g,left,barY,segmentEnd,barY+5,UiTheme.withAlpha(c,appear));
            }
        }
        if (absorption > 0f) {
            UiTheme.rrect(g, barX, barY - 2, Math.max(2, Math.round(barW * Math.min(1f, absorption / max))), 2, 1, 0xFFF5B83D);
        }

        int armorW = this.showArmor.get() && target!=null ? ModFont.width(font,armorText)+4 : 0;
        HudStyle.text(g,font,ModFont.head(font,hpText,right-tx-armorW),tx,py+26,0xFFE8E8F4,1f);
        if (armorW>0) {
            HudStyle.text(g,font,armorText,right-armorW+4,py+26,0xFF8FA3FF,1f);
        }

        int extra = 0;
        if (this.hearts.get()) {
            int hw = net.developer.chromavisuals.client.HeartRow.width(max, absorption);
            float hs = Math.min(1f, (px + w - 7 - (px + 7)) / (float) hw);
            net.developer.chromavisuals.client.HeartRow.draw(g, px + 7, py + 38, health, max, absorption, hs, appear);
            extra = 12;
        }

        if (this.showCompare.get() && target != null) {
            float mine = player.getHealth() + player.getAbsorptionAmount();
            float theirs = health + absorption;
            boolean ahead = mine >= theirs;
            String text = ahead ? "You are ahead" : "You are behind";
            HudStyle.text(g, font, text, px + 7, py + 40 + extra, ahead ? 0xFF3DD68C : 0xFFE5484D, 1f);
        }
    }

    private static float nonNegative(float v) {
        return Float.isFinite(v) ? Math.max(0,v) : 0;
    }

    private void animate(LivingEntity target,float health,float max) {
        long now=System.nanoTime();
        long dt=now-lastFrame;
        if (shownFor!=target || shownHealth<0 || lastFrame==0 || dt<0 || dt>500_000_000L || !smooth.get()) {
            shownFor=target;
            shownHealth=damageEcho=previousHealth=health;
            damageUntil=now;
        } else {
            float sec=dt/1.0e9f;
            shownHealth+=(health-shownHealth)*(1-(float)Math.exp(-16f*sec));
            if (health<previousHealth) {
                damageEcho=Math.max(damageEcho,previousHealth);
                damageUntil=now+160_000_000L;
            } else if (health>damageEcho) {
                damageEcho=health;
            }
            if (now-damageUntil>=0) {
                damageEcho+=(health-damageEcho)*(1-(float)Math.exp(-6f*sec));
            }
            if (Math.abs(health-damageEcho)<0.02f) damageEcho=health;
            if (Math.abs(health-shownHealth)<0.02f) shownHealth=health;
        }
        shownHealth=Math.min(max,shownHealth);
        damageEcho=Math.min(max,Math.max(health,damageEcho));
        previousHealth=health;
        lastFrame=now;
    }

    private void refreshLabels(float health,float max,float absorption,double distance,int armor) {
        boolean ru=ModConfig.descriptionsRussian;
        int hp=Math.round(health*10), mx=Math.round(max*10), ab=Math.round(absorption*10);
        int d=Double.isFinite(distance) && distance>=0 ? (int)Math.min(Integer.MAX_VALUE,Math.round(distance*10)) : -1;
        if (hpTenths!=hp || maxTenths!=mx || previousRussian!=ru) {
            hpText=decimal(hp)+(ru?" ОЗ":" HP");
            vitalHpText=(ru?"ОЗ ":"HP ")+decimal(hp)+"/"+decimal(mx);
            hpTenths=hp; maxTenths=mx;
        }
        if (shieldTenths!=ab || previousRussian!=ru) {
            shieldText=(ru?"Щит +":"Abs. +")+decimal(ab);
            shieldTenths=ab;
        }
        if (metersTenths!=d || previousRussian!=ru) {
            distanceText=d<0?"":decimal(d)+(ru?" м":"m");
            metersTenths=d;
        }
        if (armorPoints!=armor || previousRussian!=ru) {
            armorText=(ru?"Броня ":"Armor ")+armor;
            armorPoints=armor;
        }
        previousRussian=ru;
    }

    private static String decimal(int tenths) {
        return (tenths/10)+"."+(tenths%10);
    }

    private String fitName(Font font,String name,int available) {
        if (available<=0) return "";
        if (nameWidth==available && nameSource.equals(name)) return clippedName;
        nameWidth=available;
        nameSource=name;
        if (ModFont.widthBold(font,name)<=available) return clippedName=name;
        int end=name.length();
        while (end>0) {
            // Preserve surrogate pairs in truncated nicknames.
            end=name.offsetByCodePoints(end,-1);
            String part=name.substring(0,end)+"…";
            if (ModFont.widthBold(font,part)<=available) return clippedName=part;
        }
        return clippedName="";
    }

    private void drawAvatar(GuiGraphicsExtractor g,Font font,LivingEntity target,String name,int fx,int fy,int face) {
        if (target instanceof AbstractClientPlayer other) {
            PlayerFaceExtractor.extractRenderState(g, other.getSkin(), fx, fy, face);
        } else if (target != null && this.mobModel.get()) {
            // у мобов в рамке их модель, смотрит на зрителя
            UiTheme.rrect(g, fx, fy, face, face, 6, UiTheme.withAlpha(UiTheme.hudAccent(), 0.25f));
            net.developer.chromavisuals.client.render.EntityPreview.draw(g, fx, fy, fx + face, fy + face,
                    net.developer.chromavisuals.client.render.EntityPreview.fitSize(target, face, face), target, 25f, 0f, 0f, 1f);
        } else {
            UiTheme.rrect(g, fx, fy, face, face, 6, UiTheme.withAlpha(UiTheme.hudAccent(), 0.35f));
            String letter = name.isEmpty() ? "?" : name.substring(0, 1).toUpperCase(Locale.ROOT);
            ModFont.drawBold(g, font, letter, fx + (face - ModFont.widthBold(font, letter)) / 2, fy + (face - font.lineHeight) / 2 + 1,
                    0xFFFFFFFF, false);
        }

    }

    /**
     * The numeric health and solid marker show the current value immediately.
     * A separate hatched, fading echo represents the previous health after a loss.
     */
    private void renderVitals(GuiGraphicsExtractor g,Font font,LocalPlayer player,LivingEntity target,
                              String name,int px,int py,int w,int h,float health,float max,float absorption,float appear) {
        final int left=px+7,right=px+w-7,inner=right-left;
        final int paper=0xFFF7F9FF,muted=0xFFB4C0D4;
        boolean ru=ModConfig.descriptionsRussian;
        HudStyle.panel(g,px,py,w,h,appear);
        int cell=UiTheme.withAlpha(0xF0141B2A,appear*ModConfig.hudOpacity);
        UiTheme.rrectExact(g,left-2,py+4,inner+4,28,5,cell);
        drawAvatar(g,font,target,name,left,py+6,24);
        int tx=left+30;
        ModFont.drawBold(g,font,fitName(font,name,right-tx),tx,py+7,UiTheme.withAlpha(paper,appear),false);
        if (metersTenths>=0) {
            HudStyle.text(g,font,ModFont.head(font,distanceText,right-tx),tx,py+20,muted,appear);
        } else {
            HudStyle.text(g,font,ru?"Цель":"Target",tx,py+20,muted,appear);
        }

        UiTheme.rrectExact(g,left-2,py+34,inner+4,37,5,cell);
        float ratio=Math.max(0f,Math.min(1f,health/max));
        String status=ratio<=0 ? (ru?"НОЛЬ":"DOWN")
                : ratio<=0.25f ? (ru?"КРИТ":"CRIT")
                : ratio<=0.5f ? (ru?"МАЛО":"LOW")
                : ratio>=0.999f ? (ru?"ПОЛНО":"FULL") : (ru?"НОРМА":"LIVE");
        int stateColor=ratio<=0.25f ? 0xFFFFA6AF : ratio<=0.5f ? 0xFFFFDBA1 : 0xFFC9F8E5;
        int labelW=ModFont.width(font,status);
        int pillW=labelW+8;
        UiTheme.rrectExact(g,right-pillW,py+37,pillW,12,3,UiTheme.withAlpha(0xFF303C50,appear));
        HudStyle.text(g,font,status,right-labelW-4,py+39,stateColor,appear);
        HudStyle.text(g,font,ModFont.head(font,vitalHpText,inner-pillW-4),left,py+39,paper,appear);

        int railY=py+51;
        UiTheme.rrectExact(g,left,railY,inner,7,2,UiTheme.withAlpha(0xFF414D62,appear));
        int live=Math.round(inner*ratio),echo=Math.round(inner*Math.min(1f,damageEcho/max));
        if (echo>live) {
            g.fill(left+live,railY,left+echo,railY+7,UiTheme.withAlpha(0xFFB5BED0,appear*0.80f));
            for(int mark=live+2;mark<echo && mark<live+48;mark+=4)
                g.fill(left+mark,railY+1,left+mark+1,railY+6,UiTheme.withAlpha(0xFF4A566D,appear));
        }
        if (live>0) {
            int c=UiTheme.lerpColor(net.developer.chromavisuals.module.visuals.NeonStudioModule.spectrum(0.12f),0xFFE3FBEF,0.32f);
            int c2=UiTheme.lerpColor(net.developer.chromavisuals.module.visuals.NeonStudioModule.spectrum(0.9f),0xFFE3FBEF,0.30f);
            int cut=live/2;
            if (cut>0) g.fill(left,railY,left+cut,railY+7,UiTheme.withAlpha(c,appear));
            g.fill(left+cut,railY,left+live,railY+7,UiTheme.withAlpha(c2,appear));
            g.fill(left+live-1,railY,left+live,railY+7,UiTheme.withAlpha(paper,appear));
        }
        int marks=inner>=180?10:5;
        for (int k=1;k<marks;k++) {
            int mark=left+inner*k/marks;
            g.fill(mark,railY+5,mark+1,railY+7,UiTheme.withAlpha(0xDD131924,appear));
        }
        // A second, shorter rail signifies absorption; unlike the main rail, it never means HP.
        int absorb=Math.round(inner*Math.min(1f,absorption/max));
        g.fill(left,py+60,right,py+62,UiTheme.withAlpha(0xFF414D62,appear));
        if (absorb>0) g.fill(left,py+60,left+absorb,py+62,UiTheme.withAlpha(0xFFFFD17D,appear));
        int armorW=showArmor.get()?ModFont.width(font,armorText)+4:0;
        HudStyle.text(g,font,ModFont.head(font,shieldText,inner-armorW),left,py+63,0xFFF7D99B,appear);
        if (armorW>0) HudStyle.text(g,font,armorText,right-armorW+4,py+63,muted,appear);

        int row=py+76;
        if (hearts.get()) {
            int hw=net.developer.chromavisuals.client.HeartRow.width(max,absorption);
            float hs=Math.min(1f,inner/(float)Math.max(1,hw));
            net.developer.chromavisuals.client.HeartRow.draw(g,left,row,health,max,absorption,hs,appear);
            row+=12;
        }
        if (showCompare.get()) {
            float mine=nonNegative(player.getHealth())+nonNegative(player.getAbsorptionAmount());
            float theirs=health+absorption;
            int cmp=Float.compare(mine,theirs);
            String label=cmp>0?(ru?"+ Вы впереди":"+ You are ahead")
                    :cmp<0?(ru?"− Вы позади":"− You are behind"):(ru?"= Поровну":"= Equal health");
            UiTheme.rrectExact(g,left-2,row-1,inner+4,12,3,cell);
            HudStyle.text(g,font,ModFont.head(font,label,inner),left,row,paper,appear);
        }
    }

    // ---- HudDraggable ----
    @Override
    public String hudLabel() {
        return this.name();
    }

    @Override
    public int hudX() {
        int px=Math.round(this.x.get());
        return HudViewport.clampPosition(px,Minecraft.getInstance().getWindow().getGuiScaledWidth(),hudWidth(),hudScale());
    }

    @Override
    public int hudY() {
        int py=Math.round(this.y.get());
        return HudViewport.clampPosition(py,Minecraft.getInstance().getWindow().getGuiScaledHeight(),hudHeight(),hudScale());
    }

    @Override
    public int hudWidth() {
        int w=Math.round(this.width.get());
        return Math.min(w,HudViewport.logical(Minecraft.getInstance().getWindow().getGuiScaledWidth(),hudScale()));
    }

    @Override
    public int hudHeight() {
        if (style.index()==3) return 76+(this.hearts.get()?12:0)+(this.showCompare.get()?13:0);
        return (this.showCompare.get() ? 52 : 38) + (this.hearts.get() ? 12 : 0);
    }

    @Override
    public void setHudPosition(int newX, int newY) {
        this.x.set(newX);
        this.y.set(newY);
    }
}
