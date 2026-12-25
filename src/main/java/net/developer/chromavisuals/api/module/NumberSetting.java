package net.developer.chromavisuals.api.module;

import java.util.Locale;
import java.util.function.Consumer;

public class NumberSetting extends Setting {

    private final float min;
    private final float max;
    private final float step;
    private final String suffix;
    private float value;
    private final Consumer<Float> listener;

    public NumberSetting(String name, String description, float min, float max, float step, float defaultValue, String suffix) {
        this(name, description, min, max, step, defaultValue, suffix, null);
    }

    public NumberSetting(String name, String description, float min, float max, float step, float defaultValue,
                          String suffix, Consumer<Float> listener) {
        super(name, description);
        this.min = min;
        this.max = max;
        this.step = step;
        this.suffix = suffix == null ? "" : suffix;
        this.value = clamp(Float.isFinite(defaultValue) ? defaultValue : min);
        this.listener = listener;
    }

    private float clamp(float v) {
        return Math.max(this.min, Math.min(this.max, v));
    }

    public float get() {
        return this.value;
    }

    public void set(float value) {
        // Non-finite values must never reach render uniforms, geometry or sliders.
        if (!Float.isFinite(value)) return;
        this.value = clamp(value);

        if (this.listener != null) {
            this.listener.accept(this.value);
        }
    }

    public float min() {
        return this.min;
    }

    public float max() {
        return this.max;
    }

    public float step() {
        return this.step;
    }

    public String suffix() {
        return this.suffix;
    }

    @Override
    public String serialize() {
        return String.format(Locale.ROOT, "%.4f", this.value);
    }

    @Override
    public void deserialize(String raw) {
        if (raw == null) return;
        try {
            float parsed = Float.parseFloat(raw);
            if (Float.isFinite(parsed)) this.value = clamp(parsed);
        } catch (NumberFormatException ignored) {
            // Оставляем текущее значение, если конфиг повреждён.
        }
    }
}
