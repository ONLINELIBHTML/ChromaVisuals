package net.developer.chromavisuals.module.assist;

import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.module.qol.NotepadModule;
import net.developer.chromavisuals.notepad.Notepad;
import net.developer.chromavisuals.waypoint.WaypointManager;
import net.minecraft.client.Minecraft;

/** Read the position of the actual dead player before respawn, once per death. */
public final class DeathTracker {
    private static final DeathMemory MEMORY = new DeathMemory();

    private DeathTracker() {}

    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        var player = mc.player;
        var level = mc.level;
        if (player == null || level == null) return;
        var point = MEMORY.observe(mc.getConnection(), level.dimension().identifier().toString(),
                player.getHealth(), player.getX(), player.getY(), player.getZ());
        if (point == null) return;
        if (NotepadModule.logsDeaths()) {
            String cause = "";
            try {
                cause = player.getCombatTracker().getDeathMessage().getString();
            } catch (Exception ignored) {
                // A client's combat tracker may not have the cause.
            }
            Notepad.logDeath(point.x(), point.y(), point.z(), point.dimension(), cause, player.experienceLevel);
        }
        if (ModConfig.autoDeathWaypoint) {
            WaypointManager.setDeathWaypoint(point.x(), point.y(), point.z(), point.dimension());
        }
    }

    private static DeathMemory.Point point() {
        return MEMORY.current(Minecraft.getInstance().getConnection());
    }

    public static boolean hasDeathPoint() { return point() != null; }
    public static double x() { var p = point(); return p == null ? Double.NaN : p.x(); }
    public static double y() { var p = point(); return p == null ? Double.NaN : p.y(); }
    public static double z() { var p = point(); return p == null ? Double.NaN : p.z(); }
    public static String dimension() { var p = point(); return p == null ? null : p.dimension(); }
}
