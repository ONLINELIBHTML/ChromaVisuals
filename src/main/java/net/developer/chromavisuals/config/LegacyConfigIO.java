package net.developer.chromavisuals.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.developer.chromavisuals.ModConfig;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Path;

/**
 * Сохраняет/загружает глобальные поля {@link ModConfig}
 * (HUD, тема меню, выбранная вкладка, авто-точка смерти).
 */
public final class LegacyConfigIO {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private LegacyConfigIO() {
    }

    /** Плоский снимок полей ModConfig - держим в 1:1 соответствии с полями. */
    private static final class Data {
        int currentTab = ModConfig.currentTab;

        boolean hudEnabled = ModConfig.hudEnabled;
        float hudOpacity = ModConfig.hudOpacity;
        boolean hudSyncAccent = ModConfig.hudSyncAccent;
        boolean hudInMenu = ModConfig.hudInMenu;
        int hudStyle = ModConfig.hudStyle;
        java.util.List<String> favorites = new java.util.ArrayList<>(ModConfig.favorites);
        boolean descriptionsRussian = ModConfig.descriptionsRussian;

        int menuAccentR = ModConfig.menuAccentR;
        int menuAccentG = ModConfig.menuAccentG;
        int menuAccentB = ModConfig.menuAccentB;
        float menuAnimationSpeed = ModConfig.menuAnimationSpeed;
        int menuBackgroundDim = ModConfig.menuBackgroundDim;
        float menuUiScale = ModConfig.menuUiScale;
        int menuSize = ModConfig.menuSize;

        boolean autoDeathWaypoint = ModConfig.autoDeathWaypoint;
    }

    private static Path filePath() {
        return FabricLoader.getInstance().getConfigDir().resolve("chromavisuals").resolve("legacy.json");
    }

    public static void save() {
        SafeJsonFile.write(filePath(), GSON.toJson(new Data()));
    }

    public static void load() {
        Data data = SafeJsonFile.load(filePath(), text -> GSON.fromJson(text, Data.class));

        if (data == null) {
            return; // файла нет или он повреждён и резервной копии нет - остаются значения по умолчанию
        }

        ModConfig.currentTab = data.currentTab;

        ModConfig.hudEnabled = data.hudEnabled;
        ModConfig.hudOpacity = data.hudOpacity;
        ModConfig.hudSyncAccent = data.hudSyncAccent;
        ModConfig.hudInMenu = data.hudInMenu;
        ModConfig.hudStyle = data.hudStyle;
        ModConfig.favorites = data.favorites != null ? new java.util.ArrayList<>(data.favorites) : new java.util.ArrayList<>();
        ModConfig.descriptionsRussian = data.descriptionsRussian;

        ModConfig.menuAccentR = data.menuAccentR;
        ModConfig.menuAccentG = data.menuAccentG;
        ModConfig.menuAccentB = data.menuAccentB;
        ModConfig.menuAnimationSpeed = data.menuAnimationSpeed;
        ModConfig.menuBackgroundDim = data.menuBackgroundDim;
        ModConfig.menuUiScale = data.menuUiScale;
        ModConfig.menuSize = data.menuSize;

        ModConfig.autoDeathWaypoint = data.autoDeathWaypoint;
    }
}
