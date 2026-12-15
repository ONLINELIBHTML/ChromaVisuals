package net.developer.chromavisuals.api.module;

import java.util.function.Consumer;

public class ModeSetting extends Setting {

    private String[] modes;
    private int index;
    private final Consumer<Integer> listener;

    public ModeSetting(String name, String description, String[] modes, int defaultIndex) {
        this(name, description, modes, defaultIndex, null);
    }

    public ModeSetting(String name, String description, String[] modes, int defaultIndex, Consumer<Integer> listener) {
        super(name, description);
        this.modes = modes;
        this.index = clampIndex(defaultIndex);
        this.listener = listener;
    }

    private int clampIndex(int i) {
        if (this.modes.length == 0) {
            return 0;
        }
        return Math.max(0, Math.min(this.modes.length - 1, i));
    }

    /** Заменяет список вариантов (для списков, которые меняются: профили и т.п.). */
    protected void replaceModes(String[] modes, int index) {
        this.modes = modes;
        this.index = clampIndex(index);
    }

    public String[] modes() {
        return this.modes;
    }

    public int index() {
        return this.index;
    }

    public String get() {
        return this.modes[this.index];
    }

    public void setIndex(int index) {
        this.index = clampIndex(index);

        if (this.listener != null) {
            this.listener.accept(this.index);
        }
    }

    public void next() {
        this.setIndex((this.index + 1) % this.modes.length);
    }

    @Override
    public String serialize() {
        return Integer.toString(this.index);
    }

    @Override
    public void deserialize(String raw) {
        try {
            this.setIndex(Integer.parseInt(raw));
        } catch (NumberFormatException ignored) {
            // Оставляем текущее значение.
        }
    }
}
