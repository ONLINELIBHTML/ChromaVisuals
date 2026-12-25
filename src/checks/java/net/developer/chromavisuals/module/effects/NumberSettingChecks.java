package net.developer.chromavisuals.module.effects;

import net.developer.chromavisuals.api.module.NumberSetting;

public final class NumberSettingChecks {
    public static void main(String[] args) {
        int[] notified = {0};
        NumberSetting setting = new NumberSetting("Test", "Test", 0.1f, 2f, 0.05f, 0.85f, "",
                value -> notified[0]++);
        assert setting.get() == 0.85f;
        // Preserve configured defaults when an older config contains an invalid value.
        for (String invalid : new String[]{"NaN", "Infinity", "-Infinity", "1e999", "invalid", "", null}) {
            setting.deserialize(invalid);
            assert setting.get() == 0.85f;
        }
        setting.deserialize("1.3500");
        assert setting.get() == 1.35f && notified[0] == 0;
        assert setting.serialize().equals("1.3500");
        for (float invalid : new float[]{Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY}) {
            setting.set(invalid);
            assert setting.get() == 1.35f && notified[0] == 0;
        }
        setting.set(-100);
        assert setting.get() == setting.min() && notified[0] == 1;
        setting.set(100);
        assert setting.get() == setting.max() && notified[0] == 2;
        setting.deserialize("-1.2500");
        assert setting.get() == setting.min() && notified[0] == 2;
        setting.deserialize("1000.0000");
        assert setting.get() == setting.max() && notified[0] == 2;
        assert setting.suffix().isEmpty() && setting.step() == 0.05f;
        NumberSetting badDefault = new NumberSetting("Fallback", "Fallback", 1f, 10f, 1f, Float.NaN, "");
        assert badDefault.get() == badDefault.min() && Float.isFinite(badDefault.get());
    }
}
