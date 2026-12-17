package net.developer.chromavisuals.module.assist;

import net.developer.chromavisuals.waypoint.WaypointManager;
import net.minecraft.client.Minecraft;

/**
 * Клиентское отслеживание смерти: позиция игрока после респавна сбрасывается
 * пакетом сервера раньше, чем удобно перехватывать миксином без риска
 * несовместимости с 26.1.2, поэтому используем простой и надёжный способ -
 * следим за HP на каждый тик и фиксируем последнюю известную позицию
 * ДО того, как она обнулится респавном.
 */
public final class DeathTracker {

    private static float lastHealth = 20.0f;
    private static double lastX, lastY, lastZ;
    private static String lastDimension = "";

    private static Double deathX, deathY, deathZ;
    private static String deathDimension;

    private DeathTracker() {
    }

    public static void tick() {
        var player = Minecraft.getInstance().player;
        var level = Minecraft.getInstance().level;

        if (player == null || level == null) {
            return;
        }

        float health = player.getHealth();
        boolean justDied = lastHealth > 0f && health <= 0f;

        if (justDied) {
            deathX = lastX;
            deathY = lastY;
            deathZ = lastZ;
            deathDimension = lastDimension;

            // запись в историю смертей блокнота
            if (net.developer.chromavisuals.module.qol.NotepadModule.logsDeaths()) {
                String cause = "";
                try {
                    cause = player.getCombatTracker().getDeathMessage().getString();
                } catch (Exception ignored) {
                    // на клиенте трекер урона бывает неполным
                }
                net.developer.chromavisuals.notepad.Notepad.logDeath(lastX, lastY, lastZ, lastDimension, cause, player.experienceLevel);
            }

            if (net.developer.chromavisuals.ModConfig.autoDeathWaypoint) {
                WaypointManager.setDeathWaypoint(lastX, lastY, lastZ, lastDimension);
            }
        }

        lastHealth = health;
        lastX = player.getX();
        lastY = player.getY();
        lastZ = player.getZ();
        lastDimension = level.dimension().identifier().toString();
    }

    public static boolean hasDeathPoint() {
        return deathX != null;
    }

    public static double x() {
        return deathX;
    }

    public static double y() {
        return deathY;
    }

    public static double z() {
        return deathZ;
    }

    public static String dimension() {
        return deathDimension;
    }
}
