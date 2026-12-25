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
        this.defaultKey = isSupported(defaultKey) ? defaultKey : NONE;
        this.key = this.defaultKey;
    }

    public int key() {
        return this.key;
    }

    /** GLFW defined keys plus the mod's existing eight synthetic mouse-button codes. */
    public static boolean isSupported(int key) {
        return key == NONE || key >= 1000 && key <= 1007
                || key == 32 || key == 39 || key >= 44 && key <= 57
                || key == 59 || key == 61 || key >= 65 && key <= 93 || key == 96
                || key == 161 || key == 162 || key >= 256 && key <= 269
                || key >= 280 && key <= 284 || key >= 290 && key <= 314
                || key >= 320 && key <= 336 || key >= 340 && key <= 348;
    }

    public void setKey(int key) {
        if (isSupported(key)) this.key = key;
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
            this.setKey(Integer.parseInt(raw));
        } catch (NumberFormatException ignored) {
            // Оставляем текущее значение.
        }
    }
}
