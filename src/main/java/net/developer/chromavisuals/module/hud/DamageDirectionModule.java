package net.developer.chromavisuals.module.hud;

import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ColorSetting;
import net.developer.chromavisuals.api.module.ModeSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3x2fStack;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Damage Direction: красная дуга вокруг прицела показывает, откуда прилетел удар.
 * Дуга поворачивается вместе с камерой и следует за атакующим, пока не погаснет.
 */
public class DamageDirectionModule extends Module {

    public static DamageDirectionModule INSTANCE;

    private final ModeSetting style = register(new ModeSetting("Style", "How the direction is shown",
            new String[]{"Arc", "Arrow", "Arc + Arrow"}, 2));
    private final ColorSetting color = register(new ColorSetting("Color", "Color of the indicator", 255, 50, 50, 230));
    private final NumberSetting radius = register(new NumberSetting("Radius", "Distance from the crosshair", 20, 120, 2, 46, " px"));
    private final NumberSetting thickness = register(new NumberSetting("Thickness", "Thickness of the arc", 1, 8, 0.5f, 3, " px"));
    private final NumberSetting width = register(new NumberSetting("Arc Width", "How wide the arc is", 20, 120, 5, 60, "°"));
    private final NumberSetting duration = register(new NumberSetting("Duration", "How long the indicator stays", 0.5f, 5f, 0.1f, 2f, " s"));
    private final BooleanSetting followAttacker = register(new BooleanSetting("Follow Attacker",
            "The indicator follows the attacker while it moves", true));
    private final BooleanSetting scaleByDamage = register(new BooleanSetting("Scale By Damage",
            "Bigger hits give a thicker and brighter arc", true));

    private static final class Hit {
        Vec3 pos;
        final Entity attacker;
        final long born;
        final float strength;

        Hit(Vec3 pos, Entity attacker, long born, float strength) {
            this.pos = pos;
            this.attacker = attacker;
            this.born = born;
            this.strength = strength;
        }
    }

    private final List<Hit> hits = new ArrayList<>();
    private float lastHealth = -1;
    private Object world, owner;

    public DamageDirectionModule() {
        super("Damage Direction", "Shows where a hit came from", Category.HUD, false);
        INSTANCE = this;
    }

    @Override
    protected void onDisable() {
        synchronized(hits){hits.clear();lastHealth=-1;world=owner=null;}
    }

    /** Вызывается миксином для любого существа; нас интересует только свой игрок. */
    public static void onDamage(LivingEntity entity, DamageSource source) {
        DamageDirectionModule m = INSTANCE;
        Minecraft mc = Minecraft.getInstance();
        if (m == null || !m.isEnabled() || entity != mc.player || source == null) {
            return;
        }
        Vec3 pos = source.getSourcePosition();
        if (pos == null) {
            return; // падение, голод, огонь - направления нет
        }
        Vec3 me = mc.player.position();
        if (pos.distanceToSqr(me) < 0.04) {
            return;
        }
        Entity attacker = source.getEntity() != null ? source.getEntity() : source.getDirectEntity();
        synchronized (m.hits) {
            if(m.world!=mc.level || m.owner!=mc.player){m.hits.clear();m.world=mc.level;m.owner=mc.player;m.lastHealth=-1;}
            float hp=mc.player.getHealth();
            float lost=m.lastHealth>0?Math.max(0,m.lastHealth-hp):2f;
            m.hits.add(new Hit(pos,attacker,System.nanoTime()/1_000_000L,Math.min(1f,0.35f+lost/8f)));
            if (m.hits.size() > 12) {
                m.hits.remove(0);
            }
        }
    }

    @Override
    public void onTick() {
        Minecraft mc = Minecraft.getInstance();
        synchronized (hits) {
            if(world!=mc.level||owner!=mc.player){hits.clear();world=mc.level;owner=mc.player;}
            lastHealth=mc.player!=null?mc.player.getHealth():-1;
            long now=System.nanoTime()/1_000_000L;
            hits.removeIf(h->now-h.born>=duration.get()*1000f);
            if(!followAttacker.get())return;
            for (Hit h : this.hits) {
                if (h.attacker != null && h.attacker.isAlive() && h.attacker.level() == (mc.level)) {
                    h.pos = h.attacker.position().add(0, h.attacker.getBbHeight() / 2, 0);
                }
            }
        }
    }

    @Override
    public void renderHud(GuiGraphicsExtractor g, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || !ModConfig.hudEnabled) {
            return;
        }
        Camera camera = mc.gameRenderer.getMainCamera();
        if (!camera.isInitialized()) {
            return;
        }
        long now = System.nanoTime()/1_000_000L;
        float life = this.duration.get() * 1000f;
        float cx = mc.getWindow().getGuiScaledWidth() / 2f;
        float cy = mc.getWindow().getGuiScaledHeight() / 2f;
        Vec3 eye = camera.position();
        float yaw = camera.yRot();

        synchronized (this.hits) {
            if(world!=mc.level||owner!=mc.player){hits.clear();return;}
            for (Iterator<Hit> it = this.hits.iterator(); it.hasNext(); ) {
                Hit h = it.next();
                float t = (now - h.born) / life;
                if (t < 0f || t >= 1f) {
                    it.remove();
                    continue;
                }
                double dx = h.pos.x - eye.x;
                double dz = h.pos.z - eye.z;
                if(dx*dx+dz*dz<0.0001)continue;
                float yawTo = (float) Math.toDegrees(Math.atan2(-dx, dz));
                float rel = (float) Math.toRadians(yawTo - yaw);
                // появление и затухание
                float fade = t < 0.08f ? t / 0.08f : (t > 0.55f ? 1f - (t - 0.55f) / 0.45f : 1f);
                float strength = this.scaleByDamage.get() ? h.strength : 0.8f;
                this.draw(g, cx, cy, rel, fade * (0.55f + 0.45f * strength), strength, t);
            }
        }
    }

    private void draw(GuiGraphicsExtractor g, float cx, float cy, float angle, float alphaMul, float strength, float t) {
        int base = this.color.argb();
        int a0 = (base >>> 24) & 0xFF;
        int rgb = base & 0xFFFFFF;
        float r = this.radius.get() + (1f - Math.min(1f, t * 6f)) * 6f; // лёгкий "удар" к центру в начале
        float thick = this.thickness.get() * (0.75f + 0.5f * strength);
        Matrix3x2fStack pose = g.pose();
        int mode = this.style.index();

        if (mode == 0 || mode == 2) {
            float span = (float) Math.toRadians(this.width.get());
            int segs = Math.max(8, Math.round(this.width.get() / 3f));
            float step = span / segs;
            float segLen = r * step + 1.2f;
            for (int i = 0; i < segs; i++) {
                float k = (i + 0.5f) / segs;              // 0..1 вдоль дуги
                float edge = 1f - Math.abs(k - 0.5f) * 2f; // 1 в центре, 0 на краях
                float a = a0 * alphaMul * (float) Math.pow(edge, 0.6);
                if (a < 2) {
                    continue;
                }
                float ang = angle - span / 2 + step * (i + 0.5f);
                float th = thick * (0.55f + 0.45f * edge);
                pose.pushMatrix();
                pose.translate(cx, cy);
                pose.rotate(ang);
                fill(g, -segLen / 2, -r - th, segLen / 2, -r, ((int) a << 24) | rgb);
                pose.popMatrix();
            }
        }
        if (mode == 1 || mode == 2) {
            float ar = r + (mode == 2 ? thick + 3 : 0);
            float size = 4f + 3f * strength;
            int a = Math.round(a0 * alphaMul);
            pose.pushMatrix();
            pose.translate(cx, cy);
            pose.rotate(angle);
            // треугольник "остриём" наружу из горизонтальных полосок
            int rows = Math.round(size * 2);
            for (int i = 0; i < rows; i++) {
                float y = -ar - i * 0.5f;
                float half = size * (1f - i / (float) rows);
                fill(g, -half, y - 0.5f, half, y, (a << 24) | rgb);
            }
            pose.popMatrix();
        }
    }

    private static void fill(GuiGraphicsExtractor g, float x1, float y1, float x2, float y2, int color) {
        // fill принимает целые; рисуем в масштабе ×4 для гладкости
        Matrix3x2fStack pose = g.pose();
        pose.pushMatrix();
        pose.scale(0.25f, 0.25f);
        g.fill(Math.round(x1 * 4), Math.round(y1 * 4), Math.round(x2 * 4), Math.round(y2 * 4), color);
        pose.popMatrix();
    }
}
