package net.developer.chromavisuals.client;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

import java.util.HashMap;
import java.util.Map;

/**
 * Видно ли сущность на самом деле. Всё, что мод рисует поверх других игроков и мобов
 * (броня, полоски здоровья, цифры урона, списки рядом), показывается только через эту проверку:
 * никаких подсказок сквозь стены и про невидимок.
 *
 * Сущность видна, если от камеры до какой-нибудь её части (голова, тело, ноги, края хитбокса)
 * доходит луч, не задев непрозрачный блок. Стекло и другие прозрачные блоки не мешают, как и в игре.
 * Невидимок не видно никогда (кроме союзников по команде: их игра сама рисует полупрозрачными).
 */
public final class LegitVisibility {

    /** Высоты точек на теле, доля от высоты хитбокса: макушка, лицо, грудь, пояс, колени, ступни. */
    private static final double[] HEIGHTS = {0.95, 0.85, 0.65, 0.45, 0.25, 0.05};
    /** Насколько точки по краям отступают внутрь хитбокса. */
    private static final double INSET = 0.1;

    private static final Map<Integer, Boolean> CACHE = new HashMap<>();
    private static long cacheTick = Long.MIN_VALUE;
    private static Level cacheLevel;

    private LegitVisibility() {
    }

    /** Видит ли игрок эту сущность прямо сейчас. Только в потоке клиента. */
    public static boolean canSee(Entity target) {
        Minecraft mc = Minecraft.getInstance();
        if (target == null || mc.level == null || mc.player == null || target.level() != mc.level) {
            return false;
        }
        if (target == mc.player) {
            return true;
        }
        if (target.isRemoved() || target.isInvisibleTo(mc.player)) {
            return false;
        }
        long tick = mc.level.getGameTime();
        if (tick != cacheTick || mc.level != cacheLevel) {
            CACHE.clear();
            cacheTick = tick;
            cacheLevel = mc.level;
        }
        Boolean known = CACHE.get(target.getId());
        if (known != null) {
            return known;
        }
        boolean seen = trace(mc, target);
        CACHE.put(target.getId(), seen);
        return seen;
    }

    private static boolean trace(Minecraft mc, Entity target) {
        Vec3 eye = mc.gameRenderer.getMainCamera().position();
        if (eye.lengthSqr() == 0) {
            eye = mc.player.getEyePosition();
        }
        Level level = mc.level;
        AABB box = target.getBoundingBox();
        double h = box.getYsize();
        double cx = (box.minX + box.maxX) / 2;
        double cz = (box.minZ + box.maxZ) / 2;
        double x0 = box.minX + Math.min(INSET, box.getXsize() / 3);
        double x1 = box.maxX - Math.min(INSET, box.getXsize() / 3);
        double z0 = box.minZ + Math.min(INSET, box.getZsize() / 3);
        double z1 = box.maxZ - Math.min(INSET, box.getZsize() / 3);
        // сначала середина тела по высоте (чаще всего хватает одного-двух лучей), потом края
        for (double f : HEIGHTS) {
            if (clear(level, eye, new Vec3(cx, box.minY + h * f, cz))) {
                return true;
            }
        }
        for (double f : new double[]{0.9, 0.5, 0.1}) {
            double y = box.minY + h * f;
            if (clear(level, eye, new Vec3(x0, y, z0)) || clear(level, eye, new Vec3(x1, y, z0))
                    || clear(level, eye, new Vec3(x0, y, z1)) || clear(level, eye, new Vec3(x1, y, z1))) {
                return true;
            }
        }
        return false;
    }

    /** Луч не задел ни одного блока, который загораживает вид (стекло не загораживает). */
    private static boolean clear(Level level, Vec3 from, Vec3 to) {
        HitResult hit = level.clip(new ClipContext(from, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, CollisionContext.empty()));
        return hit.getType() == HitResult.Type.MISS;
    }
}
