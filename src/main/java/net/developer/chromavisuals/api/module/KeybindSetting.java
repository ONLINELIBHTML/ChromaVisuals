package net.developer.chromavisuals.api.module;

/**
 * Настраиваемый keybind модуля. NONE = -1 (клавиша не назначена).
 * Опрашивается в {@link net.developer.chromavisuals.client.KeybindManager}
 * через сырое состояние клавиши GLFW на каждый клиентский тик - так
 * не нужно регистрировать новый KeyMapping на каждое изменение (Minecraft
 * не позволяет регистрировать KeyMapping после старта игры).
 */
public class KeybindSetting extends Setting {

    public static final int NONE = -1;

    private final int defaultKey;
    private int key;

    public KeybindSetting(String name, int defaultKey) {
        super(name, "Key that toggles the feature");
        this.defaultKey = defaultKey;
        this.key = defaultKey;
    }

    public int key() {
        return this.key;
    }

    public void setKey(int key) {
        this.key = key;
    }

    public void clear() {
        this.key = NONE;
    }

    public void resetToDefault() {
        this.key = this.defaultKey;
    }

    public boolean isBound() {
        return this.key != NONE;
    }

    @Override
    public String serialize() {
        return Integer.toString(this.key);
    }

    @Override
    public void deserialize(String raw) {
        try {
            this.key = Integer.parseInt(raw);
        } catch (NumberFormatException ignored) {
            // Оставляем текущее значение.
        }
    }
}
