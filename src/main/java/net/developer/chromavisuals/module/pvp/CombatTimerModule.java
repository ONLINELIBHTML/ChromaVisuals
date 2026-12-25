package net.developer.chromavisuals.module.pvp;

import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.module.assist.AssistModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.damagesource.DamageSource;

import java.util.Locale;

/** Сколько ещё вы «в бою» после удара: на многих серверах в это время нельзя выходить. */
public class CombatTimerModule extends AssistModule {

    private final NumberSetting length = register(new NumberSetting("Length", "Combat time on your server", 5, 60, 1, 15, "s"));

    private long lastCombat;
    private int lastHurtTime;
    private Object world, owner;

    public CombatTimerModule() {
        super("Combat Timer", "How long you are still in combat", Category.PVP, false);
        CombatTracker.onHit((target, crit) -> {
            if (!this.isEnabled()) return;
            syncWorld();
            this.lastCombat = System.currentTimeMillis();
        });
    }

    private void syncWorld() {
        Minecraft mc = Minecraft.getInstance();
        if (world != mc.level || owner != mc.player) {
            world = mc.level;
            owner = mc.player;
            lastCombat = 0;
            lastHurtTime = 0;
        }
    }

    @Override protected void onDisable() {
        world = owner = null;
        lastCombat = 0;
        lastHurtTime = 0;
    }

    @Override
    public void onTick() {
        syncWorld();
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null) {
            return;
        }
        if (p.hurtTime > this.lastHurtTime) {
            DamageSource src = p.getLastDamageSource();
            if (src != null && src.getEntity() != null && src.getEntity() != p) {
                this.lastCombat = System.currentTimeMillis();
            }
        }
        this.lastHurtTime = p.hurtTime;
        if (p.isDeadOrDying()) {
            this.lastCombat = 0;
        }
    }

    @Override
    public String line() {
        syncWorld();
        long left = Math.round(this.length.get() * 1000) - (System.currentTimeMillis() - this.lastCombat);
        if (this.lastCombat == 0 || left <= 0) {
            return null;
        }
        return String.format(Locale.ROOT, "Combat: %.1fs", left / 1000f);
    }

    @Override
    public int color() {
        return 0xFFFF6B6B;
    }
}
