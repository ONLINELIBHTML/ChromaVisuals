package net.developer.chromavisuals;

/**
 * Глобальные настройки мода и меню. Настройки функций хранятся в самих
 * модулях (см. api.module.Module) и сохраняются через ModuleConfigStore.
 */
public class ModConfig {

    // Выбранная вкладка меню (индекс в Category.values())
    public static int currentTab = net.developer.chromavisuals.api.module.Category.STUDIO.ordinal();
    public static boolean simpleSettings = true;
    public static boolean musicPulse = true;
    public static boolean autoProfile;
    public static boolean battery;
    public static int dock;
    public static String sceneBackup;
    public static String[] sceneCodes = new String[5];
    public static java.util.List<String> recent = new java.util.ArrayList<>();

    public static boolean hudEnabled = true;
    /** true - цвета HUD подстраиваются под акцентный цвет меню. */
    public static boolean hudSyncAccent = true;
    /** Показывать HUD мода поверх размытого фона, пока открыто меню. */
    public static boolean hudInMenu = true;
    /** Превью визуалов: false - модель в меню, true - кнопка просмотра в мире. */
    public static boolean previewInWorld;
    /** Freeze Studio card/scene sketches only; never modify world effects. */
    public static boolean studioStillPreview;
    /** Вид всех панелей HUD: скругление, рамка, тень, цветная полоска, блик и цвет фона. */
    public static int hudRadius = 5;
    public static boolean hudBorder = true;
    public static boolean hudShadow = true;
    public static boolean hudAccentStrip = true;
    public static boolean hudShine = true;
    public static int hudPanelR = 11;
    public static int hudPanelG = 12;
    public static int hudPanelB = 20;
    /** true - описания функций показываются по-русски (остальное меню всегда на английском). */
    public static boolean descriptionsRussian = false;
    public static float hudOpacity = 1.0f;
    /** Стиль HUD: 0 - Glass (по умолчанию), 1 - Minimal, 2 - Classic. */
    public static int hudStyle = 0;
    public static final String[] HUD_STYLES = {"Glass", "Minimal", "Classic"};

    /** Имена избранных функций (вкладка Favorites в меню). */
    public static java.util.List<String> favorites = new java.util.ArrayList<>();

    public static int menuAccentR = 119;
    public static int menuAccentG = 0;
    public static int menuAccentB = 238;

    public static float menuAnimationSpeed = 1.0f;
    /** Тема окна меню (UiTheme.THEMES) и цвета темы Custom. */
    public static int menuTheme = 0;
    /** Последний выбранный пресет HUD и переливающийся акцент HUD. */
    public static int hudPreset = 0;
    public static boolean hudRainbow = false;
    public static int menuBgR = 20;
    public static int menuBgG = 23;
    public static int menuBgB = 36;
    public static int menuTextR = 241;
    public static int menuTextG = 243;
    public static int menuTextB = 250;
    public static int menuBackgroundDim = 153;
    public static float menuUiScale = 1.0f;
    /** Размер меню: 0 - Compact, 1 - Normal, 2 - Large, 3 - Game (как масштаб интерфейса игры). */
    public static int menuSize = 0;
    public static final String[] MENU_SIZES = {"Compact", "Normal", "Large", "Game GUI scale"};
    /** Эквивалентный масштаб интерфейса для каждого размера (0 - как в игре). */
    public static final float[] MENU_SIZE_SCALES = {2f, 2.5f, 3f, 0f};

    public static boolean autoDeathWaypoint = true;

    /** Приводит значения к допустимым диапазонам (на случай повреждённого файла конфига). */
    public static void sanitize() {
        if (currentTab < 0) {
            currentTab = 0;
        }

        hudOpacity = clamp(hudOpacity, 0.1f, 1.0f, 1.0f);
        hudStyle = Math.max(0, Math.min(HUD_STYLES.length - 1, hudStyle));
        if (favorites == null) {
            favorites = new java.util.ArrayList<>();
        }
        favorites.removeIf(java.util.Objects::isNull);
        menuAccentR = Math.max(0, Math.min(255, menuAccentR));
        menuAccentG = Math.max(0, Math.min(255, menuAccentG));
        menuAccentB = Math.max(0, Math.min(255, menuAccentB));
        menuAnimationSpeed = clamp(menuAnimationSpeed, 0.25f, 3.0f, 1.0f);
        menuBackgroundDim = Math.max(0, Math.min(255, menuBackgroundDim));
        menuUiScale = clamp(menuUiScale, 0.7f, 1.4f, 1.0f);
        menuSize = Math.max(0, Math.min(MENU_SIZES.length - 1, menuSize));
    }

    private static float clamp(float v, float min, float max, float fallback) {
        if (Float.isNaN(v) || Float.isInfinite(v)) {
            return fallback;
        }
        return Math.max(min, Math.min(max, v));
    }
}
