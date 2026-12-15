package net.developer.chromavisuals.waypoint;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import net.developer.chromavisuals.config.SafeJsonFile;
import net.fabricmc.loader.api.FabricLoader;

import java.lang.reflect.Type;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Хранит все waypoint'ы в памяти и сохраняет их в
 * config/chromavisuals/waypoints.json. Телепортации нет - только
 * хранение, редактирование и отображение.
 */
public final class WaypointManager {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Type LIST_TYPE = new TypeToken<List<Waypoint>>() {
    }.getType();

    private static final List<Waypoint> WAYPOINTS = new ArrayList<>();

    private WaypointManager() {
    }

    private static Path filePath() {
        return FabricLoader.getInstance().getConfigDir().resolve("chromavisuals").resolve("waypoints.json");
    }

    public static List<Waypoint> all() {
        return WAYPOINTS;
    }

    public static Waypoint add(String name, double x, double y, double z, String dimension, int r, int g, int b) {
        Waypoint wp = new Waypoint(name, x, y, z, dimension, r, g, b);
        WAYPOINTS.add(wp);
        save();
        return wp;
    }

    public static void remove(Waypoint waypoint) {
        WAYPOINTS.remove(waypoint);
        save();
    }

    public static void rename(Waypoint waypoint, String newName) {
        waypoint.name = newName;
        save();
    }

    /** Выбирает точку для верхней плашки. Повторный выбор той же точки снимает выбор. */
    public static void toggleTracked(Waypoint waypoint) {
        boolean wasTracked = waypoint.tracked;

        for (Waypoint wp : WAYPOINTS) {
            wp.tracked = false;
        }

        waypoint.tracked = !wasTracked;
        save();
    }

    /** Текущая выбранная (и включённая) точка или null. */
    public static Waypoint tracked() {
        for (Waypoint wp : WAYPOINTS) {
            if (wp.tracked && wp.enabled) {
                return wp;
            }
        }

        return null;
    }

    /** Автоматический waypoint смерти - старый заменяется, чтобы список не рос бесконечно. */
    public static void setDeathWaypoint(double x, double y, double z, String dimension) {
        boolean replacedTracked = false;

        for (Waypoint wp : WAYPOINTS) {
            if (wp.isDeathWaypoint && wp.tracked) {
                replacedTracked = true;
            }
        }

        WAYPOINTS.removeIf(wp -> wp.isDeathWaypoint);

        Waypoint wp = new Waypoint("Death", x, y, z, dimension, 220, 40, 40);
        wp.isDeathWaypoint = true;
        wp.tracked = replacedTracked;
        WAYPOINTS.add(wp);
        save();
    }

    public static void save() {
        SafeJsonFile.write(filePath(), GSON.toJson(WAYPOINTS, LIST_TYPE));
    }

    public static void load() {
        List<Waypoint> loaded = SafeJsonFile.load(filePath(), text -> GSON.fromJson(text, LIST_TYPE));

        if (loaded == null) {
            return; // файла нет или он повреждён и резервной копии нет - остаётся текущий (пустой) список
        }

        WAYPOINTS.clear();

        for (Waypoint waypoint : loaded) {
            // В повреждённых файлах встречаются null-элементы и пустые поля - такие точки пропускаем/чиним
            if (waypoint == null) {
                continue;
            }

            if (waypoint.name == null) {
                waypoint.name = "Waypoint";
            }

            if (waypoint.dimension == null) {
                waypoint.dimension = "minecraft:overworld";
            }

            WAYPOINTS.add(waypoint);
        }
    }
}
