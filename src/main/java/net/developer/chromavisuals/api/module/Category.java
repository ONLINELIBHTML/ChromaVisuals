package net.developer.chromavisuals.api.module;

/**
 * Категории функций. Порядок вкладок в меню задаётся отдельно (см. {@link #TABS});
 * у части категорий есть "родитель" - они не отдельные вкладки, а разделы внутри
 * вкладки родителя (например, Player/Entities/Blocks/Items внутри Info).
 * Порядок констант не меняем: номер вкладки хранится в конфиге.
 */
public enum Category {

    VISUALS("Visuals"),
    ASSIST("Info"),
    PVP("PvP"),
    OVERVIEW("Camera"),
    HUD("HUD"),
    WORLD("World"),
    PLAYER("Player", ASSIST),
    ENTITIES("Entities", ASSIST),
    BLOCKS("Blocks", ASSIST),
    ITEMS("Items", ASSIST),
    EFFECTS("Effects"),
    PERFORMANCE("Performance"),
    SETTINGS("Settings"),
    /** Не категория функций: вкладка со всеми включёнными функциями. */
    ACTIVE("Active"),
    /** Не категория функций: вкладка с избранными функциями. */
    FAVORITES("Favorites"),
    /** Инструменты для строителей (линейка, фигуры, превью блока...). */
    BUILD("Build"),
    /** Запись видео, скриншоты, Discord, музыка. */
    MEDIA("Media"),
    /** Чат: фильтры, упоминания, перевод, калькулятор... */
    CHAT("Chat"),
    /** Удобства: подсказки, инвентарь, кнопки меню, звук, режим стримера. */
    UTILITY("Utility"),
    STUDIO("Studio");

    /** Вкладки боковой панели по порядку. */
    public static final Category[] TABS = {
            STUDIO, ACTIVE, FAVORITES, VISUALS, EFFECTS, HUD, ASSIST, PVP, OVERVIEW, CHAT, WORLD, UTILITY, MEDIA, BUILD,
            PERFORMANCE, SETTINGS
    };

    private final String displayName;
    private final Category parent;

    Category(String displayName) {
        this(displayName, null);
    }

    Category(String displayName, Category parent) {
        this.displayName = displayName;
        this.parent = parent;
    }

    public String displayName() {
        return this.displayName;
    }

    /** Вкладка, в которой показывается категория (сама категория или её родитель). */
    public Category tab() {
        return this.parent != null ? this.parent : this;
    }
}
