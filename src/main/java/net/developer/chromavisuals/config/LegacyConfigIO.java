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
        boolean simpleSettings = ModConfig.simpleSettings;
        boolean musicPulse = ModConfig.musicPulse;
        boolean autoProfile = ModConfig.autoProfile;
        boolean battery = ModConfig.battery;
        int dock = ModConfig.dock;
        String sceneBackup = ModConfig.sceneBackup;
        String[] sceneCodes = ModConfig.sceneCodes;
        java.util.List<String> recent = ModConfig.recent;
        int currentTab = ModConfig.currentTab;

        boolean hudEnabled = ModConfig.hudEnabled;
        float hudOpacity = ModConfig.hudOpacity;
        boolean hudSyncAccent = ModConfig.hudSyncAccent;
        boolean hudInMenu = ModConfig.hudInMenu;
        boolean previewInWorld = ModConfig.previewInWorld;
        boolean studioStillPreview = ModConfig.studioStillPreview;
        int hudRadius = ModConfig.hudRadius;
        boolean hudBorder = ModConfig.hudBorder;
        boolean hudShadow = ModConfig.hudShadow;
        boolean hudAccentStrip = ModConfig.hudAccentStrip;
        boolean hudShine = ModConfig.hudShine;
        int hudPanelR = ModConfig.hudPanelR;
        int hudPanelG = ModConfig.hudPanelG;
        int hudPanelB = ModConfig.hudPanelB;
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
        int menuTheme = ModConfig.menuTheme;
        int hudPreset = ModConfig.hudPreset;
        boolean hudRainbow = ModConfig.hudRainbow;
        int menuBgR = ModConfig.menuBgR;
        int menuBgG = ModConfig.menuBgG;
        int menuBgB = ModConfig.menuBgB;
        int menuTextR = ModConfig.menuTextR;
        int menuTextG = ModConfig.menuTextG;
        int menuTextB = ModConfig.menuTextB;

        boolean autoDeathWaypoint = ModConfig.autoDeathWaypoint;
    }

    private static Path filePath() {
        return FabricLoader.getInstance().getConfigDir().resolve("chromavisuals").resolve("legacy.json");
    }

    public static void save() {
        saveChecked();
    }

    /** Profile changes need to know whether the write actually succeeded. */
    public static boolean saveChecked() {
        return SafeJsonFile.write(filePath(), GSON.toJson(new Data()));
    }

    public static void load() {
        Data data = SafeJsonFile.load(filePath(), text -> GSON.fromJson(text, Data.class));

        if (data == null) {
            return; // файла нет или он повреждён и резервной копии нет - остаются значения по умолчанию
        }

        ModConfig.currentTab = data.currentTab;
        ModConfig.simpleSettings = data.simpleSettings;
        ModConfig.musicPulse = data.musicPulse;
        ModConfig.autoProfile = data.autoProfile;
        ModConfig.battery = data.battery;
        ModConfig.dock = Math.clamp(data.dock,0,2);
        ModConfig.sceneBackup = data.sceneBackup;
        if (data.sceneCodes != null && data.sceneCodes.length == 5) ModConfig.sceneCodes = data.sceneCodes;
        if (data.recent != null) ModConfig.recent = data.recent;

        ModConfig.hudEnabled = data.hudEnabled;
        ModConfig.hudOpacity = data.hudOpacity;
        ModConfig.hudSyncAccent = data.hudSyncAccent;
        ModConfig.hudInMenu = data.hudInMenu;
        ModConfig.previewInWorld = data.previewInWorld;
        ModConfig.studioStillPreview = data.studioStillPreview;
        ModConfig.hudRadius = Math.max(0, Math.min(10, data.hudRadius));
        ModConfig.hudBorder = data.hudBorder;
        ModConfig.hudShadow = data.hudShadow;
        ModConfig.hudAccentStrip = data.hudAccentStrip;
        ModConfig.hudShine = data.hudShine;
        ModConfig.hudPanelR = data.hudPanelR;
        ModConfig.hudPanelG = data.hudPanelG;
        ModConfig.hudPanelB = data.hudPanelB;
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
        ModConfig.menuTheme = Math.max(0, Math.min(net.developer.chromavisuals.client.gui.components.UiTheme.THEMES.length - 1, data.menuTheme));
        ModConfig.hudPreset = data.hudPreset;
        ModConfig.hudRainbow = data.hudRainbow;
        ModConfig.menuBgR = data.menuBgR;
        ModConfig.menuBgG = data.menuBgG;
        ModConfig.menuBgB = data.menuBgB;
        ModConfig.menuTextR = data.menuTextR;
        ModConfig.menuTextG = data.menuTextG;
        ModConfig.menuTextB = data.menuTextB;

        ModConfig.autoDeathWaypoint = data.autoDeathWaypoint;
    }
}
