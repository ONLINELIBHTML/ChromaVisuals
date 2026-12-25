package net.developer.chromavisuals.module.visuals;

import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ColorSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.client.ModFont;
import net.developer.chromavisuals.client.WorldProjector;
import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Matrix3x2fStack;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Damage Numbers: цифры урона вылетают из существа, когда у него падает здоровье
 * (и зелёные - когда оно лечится). Работает по здоровью, которое игра и так синхронизирует.
 */
public class DamageNumbersModule extends Module {

    private final BooleanSetting onlyMine = register(new BooleanSetting("Only My Hits",
            "Show numbers only for mobs and players you hit yourself", true));
    private final BooleanSetting heals = register(new BooleanSetting("Show Healing", "Green numbers when health goes up", false));
    private final BooleanSetting hearts = register(new BooleanSetting("In Hearts", "Show damage in hearts (÷2) instead of health points", false));
    private final NumberSetting size = register(new NumberSetting("Size", "Text size", 0.5f, 3f, 0.1f, 1.2f, "x"));
    private final NumberSetting duration = register(new NumberSetting("Duration", "How long a number stays", 0.4f, 3f, 0.1f, 1.1f, " s"));
    private final ColorSetting damageColor = register(new ColorSetting("Damage Color", "Color of normal hits", 255, 214, 92, 255));
    private final ColorSetting bigColor = register(new ColorSetting("Big Hit Color", "Color of hits of 5 hearts or more", 255, 70, 70, 255));
    private final ColorSetting healColor = register(new ColorSetting("Heal Color", "Color of healing", 90, 230, 120, 255));

    private record Popup(LivingEntity source, double x, double y, double z, float amount, boolean heal, long born, float driftX) {
    }

    private final Map<LivingEntity, Float> health = new IdentityHashMap<>();
    private final Map<LivingEntity, Long> myHits = new IdentityHashMap<>();
    private Object owner, world;
    private final List<Popup> popups = new ArrayList<>();
    private final double[] proj = new double[3];

    public DamageNumbersModule() {
        super("Damage Numbers", "Floating damage numbers", Category.VISUALS, false);
        AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            Minecraft mc = Minecraft.getInstance();
            if (isEnabled() && level.isClientSide() && player == mc.player && level == mc.level
                    && entity instanceof LivingEntity living) {
                sync(mc);
                myHits.put(living, System.nanoTime());
            }
            return InteractionResult.PASS;
        });
    }

    @Override
    protected void onDisable() {
        reset();
    }

    private void reset() {
        health.clear(); myHits.clear(); popups.clear();
        owner = world = null;
    }

    private void sync(Minecraft mc) {
        if (mc.player != owner || mc.level != world) {
            reset(); owner = mc.player; world = mc.level;
        }
    }

    @Override
    public void onTick() {
        Minecraft mc = Minecraft.getInstance();
        sync(mc);
        if (mc.level == null || mc.player == null) return;

        long now = System.nanoTime();
        long life = (long)(duration.get() * 1e9);
        popups.removeIf(p -> now - p.born >= life || now - p.born < 0 || p.source.level() != mc.level);
        Map<LivingEntity, Float> seen = new IdentityHashMap<>();

        for (Entity e : mc.level.entitiesForRendering()) {
            if (!(e instanceof LivingEntity living) || e == mc.player || e.distanceToSqr(mc.player) > 40 * 40) {
                continue;
            }
            // цифры только над теми, кого видно: не сквозь блоки и не над невидимками
            if (!net.developer.chromavisuals.client.LegitVisibility.canSee(e)) {
                continue;
            }
            float hp = living.getHealth();
            if (!Float.isFinite(hp)) continue;
            seen.put(living, hp);
            Float before = this.health.get(living);
            if (before == null) {
                continue;
            }
            float delta = hp - before;
            if (Math.abs(delta) < 0.05f) {
                continue;
            }
            boolean heal = delta > 0;
            if (heal && !this.heals.get()) {
                continue;
            }
            if (!heal && this.onlyMine.get()) {
                Long hitAt = this.myHits.get(living);
                if (hitAt == null || now - hitAt < 0 || now - hitAt > 1_500_000_000L) {
                    continue;
                }
            }
            float drift = (java.util.concurrent.ThreadLocalRandom.current().nextFloat() - 0.5f) * 0.6f;
            this.popups.add(new Popup(living, e.getX(), e.getY() + e.getBbHeight() + 0.25, e.getZ(), Math.abs(delta), heal, now, drift));
        }

        this.health.clear();
        this.health.putAll(seen);
        this.myHits.entrySet().removeIf(e -> e.getKey().isRemoved() || now - e.getValue() > 3_000_000_000L);
        if (this.popups.size() > 64) {
            this.popups.subList(0, this.popups.size() - 64).clear();
        }
    }

    @Override
    public void renderHud(GuiGraphicsExtractor g, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.player != owner || mc.level != world || this.popups.isEmpty() || mc.options.hideGui || !ModConfig.hudEnabled || !WorldProjector.begin(mc)) {
            return;
        }

        Font font = mc.font;
        long now = System.nanoTime();
        float life = this.duration.get() * 1e9f;
        Matrix3x2fStack pose = g.pose();

        for (Iterator<Popup> it = this.popups.iterator(); it.hasNext(); ) {
            Popup p = it.next();
            float t = (now - p.born) / life;
            if (t < 0 || t >= 1f || p.source.level() != mc.level) {
                it.remove();
                continue;
            }

            if (!net.developer.chromavisuals.client.LegitVisibility.canSee(p.source)) continue;
            double rise = 0.9 * (1 - (1 - t) * (1 - t));
            if (!WorldProjector.project(p.x + p.driftX * t, p.y + rise, p.z, this.proj)) {
                continue;
            }

            float value = this.hearts.get() ? p.amount / 2f : p.amount;
            String text = (p.heal ? "+" : "") + (value == Math.round(value)
                    ? Integer.toString(Math.round(value))
                    : String.format(Locale.ROOT, "%.1f", value));

            int color = p.heal ? this.healColor.argb() : (p.amount >= 10f ? this.bigColor.argb() : this.damageColor.argb());
            float pop = t < 0.12f ? 0.6f + t / 0.12f * 0.6f : (t < 0.25f ? 1.2f - (t - 0.12f) / 0.13f * 0.2f : 1f);
            float distScale = (float) Math.max(0.45, Math.min(1.6, WorldProjector.pixelsPerBlock(this.proj[2]) / 40.0));
            float scale = this.size.get() * pop * distScale * (p.amount >= 10f ? 1.25f : 1f);
            float alpha = t > 0.7f ? 1f - (t - 0.7f) / 0.3f : 1f;

            int w = ModFont.widthBold(font, text);
            pose.pushMatrix();
            try {
                pose.translate((float) this.proj[0], (float) this.proj[1]);
                pose.scale(scale, scale);
                int dark = UiTheme.withAlpha(0xFF000000, alpha * 0.8f);
                ModFont.drawBold(g, font, text, -w / 2 + 1, -4 + 1, dark, false);
                ModFont.drawBold(g, font, text, -w / 2, -4, UiTheme.withAlpha(color, alpha), false);
            } finally {
                pose.popMatrix();
            }
        }
    }
}
