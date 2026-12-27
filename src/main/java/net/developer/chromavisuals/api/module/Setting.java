package net.developer.chromavisuals.api.module;

import net.developer.chromavisuals.Translations;

/**
 * Базовый класс любой настройки модуля. Каждая настройка умеет
 * сериализоваться в строку и обратно - этого достаточно для плоского
 * JSON-конфига (module -> settingName -> stringValue) и не тянет
 * generic-ад в остальной код GUI.
 */
public abstract class Setting {

    private final String name;
    private final String description;
    private boolean visible = true;

    protected Setting(String name, String description) {
        this.name = name;
        this.description = description;
    }

    public String name() {
        return this.name;
    }

    public String description() {
        return Translations.description(this.description);
    }

    public boolean isVisible() {
        return this.visible;
    }

    public void setVisible(boolean visible) {
        this.visible = visible;
    }

    /** Сериализация значения в строку для конфига. */
    /**
     * Ordinary preferences may be saved/exported. Device-local permissions or secrets can
     * opt out; generic config/profile serialization must never read or apply those values.
     */
    public boolean portable() { return true; }

    public abstract String serialize();

    /** Загрузка значения из строки конфига. Некорректные значения игнорируются. */
    public abstract void deserialize(String raw);
}
