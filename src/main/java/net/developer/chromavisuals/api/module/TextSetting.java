package net.developer.chromavisuals.api.module;

/** Текстовая настройка (одна строка): ID приложения, подпись и т.п. */
public class TextSetting extends Setting {

    private final String defaultValue;
    private final String hint;
    private final int maxLength;
    private String value;

    public TextSetting(String name, String description, String defaultValue, String hint, int maxLength) {
        super(name, description);
        this.defaultValue = defaultValue == null ? "" : defaultValue;
        this.value = this.defaultValue;
        this.hint = hint == null ? "" : hint;
        this.maxLength = maxLength;
    }

    public String get() {
        return this.value;
    }

    public void set(String value) {
        String v = value == null ? "" : value;
        this.value = v.length() > this.maxLength ? v.substring(0, this.maxLength) : v;
    }

    public String hint() {
        return this.hint;
    }

    public int maxLength() {
        return this.maxLength;
    }

    public String defaultValue() {
        return this.defaultValue;
    }

    @Override
    public String serialize() {
        return this.value;
    }

    @Override
    public void deserialize(String raw) {
        this.set(raw == null ? this.defaultValue : raw);
    }
}
