package net.developer.chromavisuals.api.module;

import java.util.function.Consumer;

public class BooleanSetting extends Setting {

    private boolean value;
    private final Consumer<Boolean> listener;

    public BooleanSetting(String name, String description, boolean defaultValue) {
        this(name, description, defaultValue, null);
    }

    public BooleanSetting(String name, String description, boolean defaultValue, Consumer<Boolean> listener) {
        super(name, description);
        this.value = defaultValue;
        this.listener = listener;
    }

    public boolean get() {
        return this.value;
    }

    public void set(boolean value) {
        this.value = value;

        if (this.listener != null) {
            this.listener.accept(value);
        }
    }

    public void toggle() {
        this.set(!this.value);
    }

    @Override
    public String serialize() {
        return Boolean.toString(this.value);
    }

    @Override
    public void deserialize(String raw) {
        if ("true".equalsIgnoreCase(raw)) this.value = true;
        else if ("false".equalsIgnoreCase(raw)) this.value = false;
    }
}
