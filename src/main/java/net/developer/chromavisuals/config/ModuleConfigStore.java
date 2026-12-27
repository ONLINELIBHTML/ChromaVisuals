package net.developer.chromavisuals.config;

import net.developer.chromavisuals.Translations;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import net.developer.chromavisuals.api.module.KeybindSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.ModuleManager;
import net.developer.chromavisuals.api.module.Setting;
import net.fabricmc.loader.api.FabricLoader;

import java.lang.reflect.Type;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Сохраняет/загружает состояние всех зарегистрированных модулей
 * (enabled + значение каждой настройки + keybind) в
 * config/chromavisuals/modules.json.
 *
 * Формат: moduleName -> { "enabled": "true"/"false", "<settingName>": "<serialized>", "__key": "<code>" }
 * Плоские строки, чтобы не тащить generic-адаптеры Gson под каждый тип настройки -
 * сериализацией уже занимается сам Setting.
 */
public final class ModuleConfigStore {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Type MAP_TYPE = new TypeToken<Map<String, Map<String, String>>>() {
    }.getType();

    private ModuleConfigStore() {
    }

    private static Path filePath() {
        return FabricLoader.getInstance().getConfigDir().resolve("chromavisuals").resolve("modules.json");
    }

    public static void save() {
        saveChecked();
    }

    /** Profile changes need to know whether the write actually succeeded. */
    public static boolean saveChecked() {
        Map<String, Map<String, String>> data = new LinkedHashMap<>();

        for (Module module : ModuleManager.all()) {
            Map<String, String> entry = new LinkedHashMap<>();
            entry.put("enabled", Boolean.toString(module.isEnabled()));

            for (Setting setting : module.settings()) {
                if (!setting.portable()) continue;
                entry.put(setting.name(), setting.serialize());
            }

            KeybindSetting keybind = module.keybind();
            if (keybind != null) {
                entry.put("__key", keybind.serialize());
            }

            data.put(module.name(), entry);
        }

        return SafeJsonFile.write(filePath(), GSON.toJson(data, MAP_TYPE));
    }

    public static void load() {
        Map<String, Map<String, String>> data = SafeJsonFile.load(filePath(), text -> GSON.fromJson(text, MAP_TYPE));

        if (data == null) {
            return;
        }

        for (Module module : ModuleManager.all()) {
            try {
                applyEntry(module, data);
            } catch (RuntimeException e) {
                System.err.println("[ChromaVisuals] Could not restore settings of " + module.name() + ": " + e);
            }
        }
        ModuleManager.syncGroups();
    }

    private static void applyEntry(Module module, Map<String, Map<String, String>> data) {
        Map<String, String> entry = data.get(module.name());

        if (entry == null && Translations.legacyName(module.name()) != null) {
            entry = data.get(Translations.legacyName(module.name())); // файл из версии с русскими названиями
        }

        if (entry == null && "Chat Notify".equals(module.name())) {
            entry = data.get("Chat Mentions"); // старое название
        }

        if (entry == null) {
            return;
        }

        // Restore settings before enabling: onEnable must see the configured mode/limits.
        String enabledRaw = entry.get("enabled");
        for (Setting setting : module.settings()) {
            if (!setting.portable()) continue;
            String raw = entry.get(setting.name());

            if (raw == null && Translations.legacyName(setting.name()) != null) {
                raw = entry.get(Translations.legacyName(setting.name()));
            }

            if (raw != null) {
                setting.deserialize(raw);
            }
        }

        KeybindSetting keybind = module.keybind();
        String keyRaw = entry.get("__key");

        if (keybind != null && keyRaw != null) {
            keybind.deserialize(keyRaw);
        }
        // Group switches mirror their parts; malformed booleans must not disable a valid module.
        if (!(module instanceof net.developer.chromavisuals.api.module.ModuleGroup)) {
            if ("true".equalsIgnoreCase(enabledRaw)) module.setEnabled(true);
            else if ("false".equalsIgnoreCase(enabledRaw)) module.setEnabled(false);
        }
    }

    /** Используется отдельно кэшем ModConfig (legacy-поля Fog/Camera/старый HUD/тема меню). */
    public static Map<String, Object> newFlatMap() {
        return new HashMap<>();
    }
}
