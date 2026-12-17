package net.developer.chromavisuals.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import net.fabricmc.loader.api.FabricLoader;

import java.lang.reflect.Type;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Положение перетаскиваемых панелей HUD (группы информационных строк и отдельные элементы).
 * Хранится в config/chromavisuals/hud_layout.json (запись атомарная, см. SafeJsonFile).
 */
public final class HudLayout {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Type TYPE = new TypeToken<Map<String, int[]>>() {
    }.getType();

    private static final Map<String, int[]> POSITIONS = new LinkedHashMap<>();

    private HudLayout() {
    }

    private static Path filePath() {
        return FabricLoader.getInstance().getConfigDir().resolve("chromavisuals").resolve("hud_layout.json");
    }

    /** Сохранённое положение панели или значение по умолчанию (оно тоже запоминается). */
    public static int[] get(String id, int defaultX, int defaultY) {
        return POSITIONS.computeIfAbsent(id, key -> new int[]{defaultX, defaultY});
    }

    public static void set(String id, int x, int y) {
        POSITIONS.put(id, new int[]{x, y});
    }

    /** Масштаб элемента (колёсико мыши в режиме редактирования HUD). Хранится как проценты. */
    public static float scale(String id) {
        int[] v = POSITIONS.get("scale:" + id);
        return v == null ? 1f : Math.max(0.5f, Math.min(3f, v[0] / 100f));
    }

    public static void setScale(String id, float scale) {
        int pct = Math.round(Math.max(0.5f, Math.min(3f, scale)) * 100f);
        if (pct == 100) {
            POSITIONS.remove("scale:" + id);
        } else {
            POSITIONS.put("scale:" + id, new int[]{pct, 0});
        }
    }

    public static void save() {
        SafeJsonFile.write(filePath(), GSON.toJson(POSITIONS, TYPE));
    }

    public static void load() {
        Map<String, int[]> loaded = SafeJsonFile.load(filePath(), text -> GSON.fromJson(text, TYPE));

        if (loaded == null) {
            return;
        }

        POSITIONS.clear();

        for (Map.Entry<String, int[]> entry : loaded.entrySet()) {
            int[] value = entry.getValue();

            // Пропускаем null и записи неверной длины - такие бывают в повреждённых файлах
            if (entry.getKey() != null && value != null && value.length == 2) {
                POSITIONS.put(entry.getKey(), value);
            }
        }
    }
}
