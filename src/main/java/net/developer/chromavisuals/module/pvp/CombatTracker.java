package net.developer.chromavisuals.module.pvp;

import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Свои удары игрока: комбо, дистанция удара, последние цели и убийства.
 * Только то, что игрок сделал сам, - никакой информации о других игроках сверх видимого.
 */
public final class CombatTracker {

    public interface KillListener {
        void onKill(LivingEntity victim);
    }

    public interface HitListener {
        void onHit(LivingEntity target, boolean crit);
    }

    private static final List<KillListener> KILL_LISTENERS = new ArrayList<>();
    private static final List<HitListener> HIT_LISTENERS = new ArrayList<>();
    private static final Map<Integer, Long> recentTargets = new HashMap<>();
    private static final Map<Integer, LivingEntity> targetRefs = new HashMap<>();

    private static int combo;
    private static int bestCombo;
    private static long lastHitAt;
    private static double lastReach = -1;
    private static long lastReachAt;
    private static int lastHurtTime;
    private static boolean registered;
    private static final CombatContext context = new CombatContext();

    private CombatTracker() {
    }

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            context.clear();
            resetSession();
        });
        AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            if (level.isClientSide() && player == Minecraft.getInstance().player && entity instanceof LivingEntity living) {
                syncContext(Minecraft.getInstance());
                onAttack((LocalPlayer) player, living);
            }
            return InteractionResult.PASS;
        });
    }

    public static void onKill(KillListener l) {
        KILL_LISTENERS.add(l);
    }

    public static void onHit(HitListener l) {
        HIT_LISTENERS.add(l);
    }

    private static void onAttack(LocalPlayer player, LivingEntity target) {
        long now = System.currentTimeMillis();
        Vec3 eye = player.getEyePosition();
        AABB box = target.getBoundingBox();
        double cx = Math.max(box.minX, Math.min(eye.x, box.maxX));
        double cy = Math.max(box.minY, Math.min(eye.y, box.maxY));
        double cz = Math.max(box.minZ, Math.min(eye.z, box.maxZ));
        lastReach = eye.distanceTo(new Vec3(cx, cy, cz));
        lastReachAt = now;

        if (now - lastHitAt > 2500) {
            combo = 0;
        }
        combo++;
        bestCombo = Math.max(bestCombo, combo);
        lastHitAt = now;

        recentTargets.put(target.getId(), now);
        targetRefs.put(target.getId(), target);

        // Тот же признак крита, что и у игры: падаем, не на земле, не в воде и не на лестнице
        boolean crit = player.fallDistance > 0 && !player.onGround() && !player.onClimbable() && !player.isInWater()
                && !player.isPassenger() && player.getAttackStrengthScale(0.5f) > 0.9f;
        for (HitListener l : HIT_LISTENERS) {
            l.onHit(target, crit);
        }
    }

    private static void syncContext(Minecraft mc) {
        switch (context.update(mc.getConnection(), mc.level, mc.player)) {
            case SESSION -> resetSession();
            case WORLD -> clearTransient();
            case NONE -> {}
        }
    }

    public static void tick(Minecraft mc) {
        syncContext(mc);
        LocalPlayer player = mc.player;
        if (player == null) {
            return;
        }
        long now = System.currentTimeMillis();

        // Пропустили удар - комбо сбрасывается
        if (player.hurtTime > lastHurtTime && player.hurtTime > 0) {
            combo = 0;
        }
        lastHurtTime = player.hurtTime;
        if (now - lastHitAt > 2500) {
            combo = 0;
        }

        for (Iterator<Map.Entry<Integer, Long>> it = recentTargets.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Integer, Long> e = it.next();
            LivingEntity target = targetRefs.get(e.getKey());
            if (target == null || target.level() != mc.level || now - e.getValue() > 3000) {
                it.remove();
                targetRefs.remove(e.getKey());
            } else if (target.isDeadOrDying()) {
                for (KillListener l : KILL_LISTENERS) {
                    l.onKill(target);
                }
                it.remove();
                targetRefs.remove(e.getKey());
            } else if (target.isRemoved()) {
                it.remove();
                targetRefs.remove(e.getKey());
            }
        }
    }

    public static int combo() {
        return combo;
    }

    public static int bestCombo() {
        return bestCombo;
    }

    private static void clearTransient() {
        combo = 0;
        lastHitAt = lastReachAt = 0;
        lastReach = -1;
        lastHurtTime = 0;
        recentTargets.clear();
        targetRefs.clear();
    }

    public static void resetSession() {
        clearTransient();
        bestCombo = 0;
    }

    /** Дистанция последнего удара в блоках или -1. */
    public static double lastReach() {
        return lastReach;
    }

    public static long lastReachAt() {
        return lastReachAt;
    }
}
