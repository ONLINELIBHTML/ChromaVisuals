package net.developer.chromavisuals.module.assist;

import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.module.pvp.CombatTracker;
import net.fabricmc.fabric.api.event.client.player.ClientPlayerBlockBreakEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Locale;

/** Статистика текущей сессии: убийства, смерти, сломанные блоки, пройденный путь. */
public class SessionStatsModule extends AssistModule {

    private final BooleanSetting showKills = register(new BooleanSetting("Kills", "Mobs and players you finished off", true));
    private final BooleanSetting showDeaths = register(new BooleanSetting("Deaths", "How many times you died", true));
    private final BooleanSetting showBlocks = register(new BooleanSetting("Blocks Mined", "Blocks you broke", true));
    private final BooleanSetting showDistance = register(new BooleanSetting("Distance", "How far you traveled", true));
    private final BooleanSetting showCombo = register(new BooleanSetting("Best Combo", "Your longest hit streak", false));

    private int kills;
    private int playerKills;
    private int deaths;
    private int blocks;
    private double distance;
    private Vec3 lastPos;
    private boolean wasDead;
    private java.lang.ref.WeakReference<LocalPlayer> sampledPlayer = new java.lang.ref.WeakReference<>(null);
    private String sampledDimension;
    private java.lang.ref.WeakReference<Object> connection = new java.lang.ref.WeakReference<>(null);

    public SessionStatsModule() {
        super("Session Stats", "Kills, deaths and blocks this session", Category.PLAYER, false);
        CombatTracker.onKill(victim -> {
            if (!syncSession(Minecraft.getInstance())) return;
            this.kills++;
            if (victim instanceof Player) {
                this.playerKills++;
            }
        });
        ClientPlayerBlockBreakEvents.AFTER.register((level, player, pos, state) -> {
            if (syncSession(Minecraft.getInstance())) this.blocks++;
        });
        // Hits and mined blocks are already observed while hidden. Match that
        // behavior for distance/deaths, so enabling a panel doesn't change its totals.
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (!isEnabled()) onTick();
        });
    }

    private void reset() {
        this.kills = 0;
        this.playerKills = 0;
        this.deaths = 0;
        this.blocks = 0;
        this.distance = 0;
        this.lastPos = null;
        this.wasDead = false;
        this.sampledDimension = null;
    }

    private boolean syncSession(Minecraft mc) {
        Object current = mc.getConnection();
        if (current == null) return false;
        if (current != this.connection.get()) {
            this.connection = new java.lang.ref.WeakReference<>(current);
            this.reset();
        }
        return true;
    }

    @Override
    public void onTick() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || !syncSession(mc)) return;
        String dimension = p.level().dimension().identifier().toString();
        if (this.sampledPlayer.get() != p || !dimension.equals(this.sampledDimension)) {
            this.lastPos = null;
            this.sampledPlayer = new java.lang.ref.WeakReference<>(p);
            this.sampledDimension = dimension;
        }
        boolean dead = p.isDeadOrDying();
        if (dead && !this.wasDead) {
            this.deaths++;
        }
        this.wasDead = dead;

        Vec3 pos = p.position();
        if (this.lastPos != null) {
            double d = pos.distanceTo(this.lastPos);
            if (d < 20) { // телепорт не считаем
                this.distance += d;
            }
        }
        this.lastPos = pos;
    }

    @Override
    public void collectLines(List<String> out) {
        if (this.showKills.get()) {
            out.add("Kills: " + this.kills + (this.playerKills > 0 ? " (" + this.playerKills + " players)" : ""));
        }
        if (this.showDeaths.get()) {
            out.add("Deaths: " + this.deaths);
        }
        if (this.showBlocks.get()) {
            out.add("Mined: " + this.blocks);
        }
        if (this.showDistance.get()) {
            out.add(this.distance >= 1000
                    ? String.format(Locale.ROOT, "Traveled: %.2f km", this.distance / 1000)
                    : "Traveled: " + Math.round(this.distance) + " bl.");
        }
        if (this.showCombo.get()) {
            out.add("Best Combo: " + CombatTracker.bestCombo());
        }
    }
}
