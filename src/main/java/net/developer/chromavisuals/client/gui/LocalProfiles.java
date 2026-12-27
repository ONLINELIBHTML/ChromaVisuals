package net.developer.chromavisuals.client.gui;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.api.module.KeybindSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.ModuleGroup;
import net.developer.chromavisuals.api.module.ModuleManager;
import net.developer.chromavisuals.api.module.Setting;
import net.developer.chromavisuals.config.LegacyConfigIO;
import net.developer.chromavisuals.config.ModuleConfigStore;
import net.developer.chromavisuals.config.SafeJsonFile;

import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/** The same local profile format is used by the Profiles screen and Profile Hotkeys. */
final class LocalProfiles {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Type MAP_TYPE = new TypeToken<Map<String, Object>>() {}.getType();
    private static final int MAX_BYTES = 4 * 1024 * 1024;
    private LocalProfiles() {}

    record Summary(int enabled, int disabled, int settings, int keys) {}
    record ApplyResult(Map<String, Object> before, String error) {}
    record ReadResult(Map<String, Object> data, boolean backup) {}

    static String json(Map<String, Object> data) {
        return GSON.toJson(data);
    }

    static Map<String, Object> capture() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("modConfig", globals());
        Map<String, Object> modules = new LinkedHashMap<>();
        for (Module module : ModuleManager.all()) {
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("enabled", module.isEnabled());
            for (Setting setting : module.settings()) {
                if (!setting.portable()) continue;
                entry.put(setting.name(), setting.serialize());
            }
            entry.put("__key", module.keybind().serialize());
            modules.put(module.name(), entry);
        }
        data.put("modules", modules);
        return data;
    }

    private static Map<String, Object> globals() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("hudEnabled", ModConfig.hudEnabled);
        m.put("hudOpacity", ModConfig.hudOpacity);
        m.put("hudSyncAccent", ModConfig.hudSyncAccent);
        m.put("menuAccentR", ModConfig.menuAccentR);
        m.put("menuAccentG", ModConfig.menuAccentG);
        m.put("menuAccentB", ModConfig.menuAccentB);
        m.put("menuAnimationSpeed", ModConfig.menuAnimationSpeed);
        m.put("menuBackgroundDim", ModConfig.menuBackgroundDim);
        m.put("menuUiScale", ModConfig.menuUiScale);
        m.put("autoDeathWaypoint", ModConfig.autoDeathWaypoint);
        // Additional menu appearance fields; old profile files simply omit them.
        m.put("menuTheme", ModConfig.menuTheme);
        m.put("menuSize", ModConfig.menuSize);
        m.put("simpleSettings", ModConfig.simpleSettings);
        m.put("studioStillPreview", ModConfig.studioStillPreview);
        m.put("menuBgR", ModConfig.menuBgR);
        m.put("menuBgG", ModConfig.menuBgG);
        m.put("menuBgB", ModConfig.menuBgB);
        m.put("menuTextR", ModConfig.menuTextR);
        m.put("menuTextG", ModConfig.menuTextG);
        m.put("menuTextB", ModConfig.menuTextB);
        return m;
    }

    private static Map<String, Object> parseProfile(String text) throws IOException {
        Map<String, Object> data = GSON.fromJson(text, MAP_TYPE);
        if (data == null || !(data.get("modConfig") instanceof Map<?, ?>)
                && !(data.get("modules") instanceof Map<?, ?>)) {
            throw new IOException("Invalid profile");
        }
        validate(data);
        return data;
    }

    static Map<String, Object> read(Path file) throws IOException {
        if (Files.size(file) > MAX_BYTES) throw new IOException("Profile too large");
        try (var in = Files.newInputStream(file, LinkOption.NOFOLLOW_LINKS)) {
            byte[] bytes = in.readNBytes(MAX_BYTES + 1);
            if (bytes.length > MAX_BYTES) throw new IOException("Profile too large");
            return parseProfile(StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString());
        }
    }

    /** Read-only preview. Never rename/restore a file before the user reviews the backup. */
    static ReadResult readForPreview(Path file) throws IOException {
        try { return new ReadResult(read(file), false); }
        catch (IOException | RuntimeException primary) {
            // A missing primary is intentionally not recovered (e.g. a deleted profile).
            if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) throw primary;
            Path backup = file.resolveSibling(file.getFileName() + ".bak");
            if (!Files.isRegularFile(backup, LinkOption.NOFOLLOW_LINKS)) throw primary;
            try { return new ReadResult(read(backup), true); }
            catch (IOException | RuntimeException badBackup) { primary.addSuppressed(badBackup); throw primary; }
        }
    }

    /** Do not spoil a usable backup by rotating invalid profile-shaped data into it. */
    static boolean write(Path file, Map<String, Object> data) {
        return SafeJsonFile.write(file, json(data), text -> {
            try { parseProfile(text); return text.getBytes(StandardCharsets.UTF_8).length <= MAX_BYTES; }
            catch (IOException | RuntimeException invalid) { return false; }
        });
    }

    private static Map<?, ?> map(Object value) {
        return value instanceof Map<?, ?> m ? m : Map.of();
    }

    /** Ignore unknown fields for forward/backward compatibility, but reject bad types of known ones. */
    private static void validate(Map<String, Object> data) {
        if (data.containsKey("modConfig") && !(data.get("modConfig") instanceof Map<?, ?>)
                || data.containsKey("modules") && !(data.get("modules") instanceof Map<?, ?>))
            throw new IllegalArgumentException("Invalid profile structure");
        Map<?, ?> g = map(data.get("modConfig"));
        for (var e : globals().entrySet()) {
            Object v = g.get(e.getKey());
            if (v == null) continue;
            if (e.getValue() instanceof Boolean && !(v instanceof Boolean)
                    || e.getValue() instanceof Number && (!(v instanceof Number n) || !Double.isFinite(n.doubleValue()))) {
                throw new IllegalArgumentException("Invalid setting: " + e.getKey());
            }
        }
        Map<?, ?> modules = map(data.get("modules"));
        for (Module module : ModuleManager.all()) {
            Object rawModule = modules.get(module.name());
            if (rawModule != null && !(rawModule instanceof Map<?, ?>))
                throw new IllegalArgumentException("Invalid module entry");
            Map<?, ?> e = map(rawModule);
            Object on = e.get("enabled");
            if (on != null && !(on instanceof Boolean)) throw new IllegalArgumentException("Invalid module state");
            for (Setting setting : module.settings()) {
                if (!setting.portable()) continue;
                Object raw = e.get(setting.name());
                if (raw != null && (!(raw instanceof String text) || !validSerialized(setting, text)))
                    throw new IllegalArgumentException("Invalid module setting: " + setting.name());
            }
            Object key = e.get("__key");
            if (key != null && (!(key instanceof String text) || !validSerialized(module.keybind(), text)))
                throw new IllegalArgumentException("Invalid module key");
        }
    }

    /** Import preview must not silently claim to apply malformed serialized values. */
    static boolean validSerialized(Setting setting, String raw) {
        try {
            if (setting instanceof net.developer.chromavisuals.api.module.BooleanSetting)
                return "true".equalsIgnoreCase(raw) || "false".equalsIgnoreCase(raw);
            if (setting instanceof KeybindSetting) return KeybindSetting.isSupported(Integer.parseInt(raw));
            if (setting instanceof net.developer.chromavisuals.api.module.NumberSetting)
                return Float.isFinite(Float.parseFloat(raw));
            if (setting instanceof net.developer.chromavisuals.api.module.ProfileChoiceSetting) return true; // named, not numeric
            if (setting instanceof net.developer.chromavisuals.api.module.ModeSetting mode) {
                int index = Integer.parseInt(raw);
                return index >= 0 && index < mode.modes().length;
            }
            if (setting instanceof net.developer.chromavisuals.api.module.ColorSetting) {
                String[] channels = raw.split(",", -1);
                if (channels.length != 4 && (channels.length != 5 || !"c".equals(channels[4].trim()))) return false;
                for (int i=0; i<4; i++) Integer.parseInt(channels[i].trim());
            }
            return true;
        } catch (RuntimeException invalid) {
            return false;
        }
    }

    private static boolean same(Object a, Object b) {
        if (a instanceof Number x && b instanceof Number y) {
            return new java.math.BigDecimal(x.toString()).compareTo(new java.math.BigDecimal(y.toString())) == 0;
        }
        return Objects.equals(a, b);
    }

    /** Read-only comparison. Never deserialize a setting during preview. */
    static Summary describe(Map<String, Object> data) {
        int enabled = 0, disabled = 0, settings = 0, keys = 0;
        Map<?, ?> wanted = map(data.get("modConfig"));
        for (var e : globals().entrySet()) {
            Object v = wanted.get(e.getKey());
            if (v != null && !same(v, e.getValue())) settings++;
        }
        Map<?, ?> modules = map(data.get("modules"));
        for (Module module : ModuleManager.all()) {
            Map<?, ?> e = map(modules.get(module.name()));
            if (!(module instanceof ModuleGroup) && e.get("enabled") instanceof Boolean b && b != module.isEnabled()) {
                if (b) enabled++; else disabled++;
            }
            for (Setting setting : module.settings()) {
                if (!setting.portable()) continue;
                if (e.get(setting.name()) instanceof String s && !Objects.equals(s, setting.serialize())) {
                    if (setting instanceof KeybindSetting) keys++; else settings++;
                }
            }
            if (e.get("__key") instanceof String s && !Objects.equals(s, module.keybind().serialize())) keys++;
        }
        return new Summary(enabled, disabled, settings, keys);
    }

    /** Apply only known values; preserve keys when requested (including nested key settings). */
    private static void apply(Map<String, Object> data, boolean keepKeys) {
        Map<?, ?> g = map(data.get("modConfig"));
        if (g.get("hudEnabled") instanceof Boolean b) ModConfig.hudEnabled = b;
        if (g.get("hudOpacity") instanceof Number n) ModConfig.hudOpacity = n.floatValue();
        if (g.get("hudSyncAccent") instanceof Boolean b) ModConfig.hudSyncAccent = b;
        if (g.get("menuAccentR") instanceof Number n) ModConfig.menuAccentR = rgb(n);
        if (g.get("menuAccentG") instanceof Number n) ModConfig.menuAccentG = rgb(n);
        if (g.get("menuAccentB") instanceof Number n) ModConfig.menuAccentB = rgb(n);
        if (g.get("menuAnimationSpeed") instanceof Number n) ModConfig.menuAnimationSpeed = n.floatValue();
        if (g.get("menuBackgroundDim") instanceof Number n) ModConfig.menuBackgroundDim = rgb(n);
        if (g.get("menuUiScale") instanceof Number n) ModConfig.menuUiScale = n.floatValue();
        if (g.get("autoDeathWaypoint") instanceof Boolean b) ModConfig.autoDeathWaypoint = b;
        if (g.get("menuTheme") instanceof Number n) ModConfig.menuTheme = Math.clamp(n.intValue(), 0,
                net.developer.chromavisuals.client.gui.components.UiTheme.THEMES.length - 1);
        if (g.get("menuSize") instanceof Number n) ModConfig.menuSize = n.intValue();
        if (g.get("simpleSettings") instanceof Boolean b) ModConfig.simpleSettings = b;
        if (g.get("studioStillPreview") instanceof Boolean b) ModConfig.studioStillPreview = b;
        if (g.get("menuBgR") instanceof Number n) ModConfig.menuBgR = rgb(n);
        if (g.get("menuBgG") instanceof Number n) ModConfig.menuBgG = rgb(n);
        if (g.get("menuBgB") instanceof Number n) ModConfig.menuBgB = rgb(n);
        if (g.get("menuTextR") instanceof Number n) ModConfig.menuTextR = rgb(n);
        if (g.get("menuTextG") instanceof Number n) ModConfig.menuTextG = rgb(n);
        if (g.get("menuTextB") instanceof Number n) ModConfig.menuTextB = rgb(n);
        ModConfig.sanitize();

        Map<?, ?> modules = map(data.get("modules"));
        for (Module module : ModuleManager.all()) {
            Map<?, ?> entry = map(modules.get(module.name()));
            for (Setting setting : module.settings()) {
                if (!setting.portable()) continue;
                if (keepKeys && setting instanceof KeybindSetting) continue;
                if (entry.get(setting.name()) instanceof String s && !Objects.equals(s, setting.serialize())) {
                    setting.deserialize(s);
                }
            }
            if (!keepKeys && entry.get("__key") instanceof String s && !Objects.equals(s, module.keybind().serialize())) {
                module.keybind().deserialize(s);
            }
        }
        // Groups mirror parts. Toggling a group here would overwrite the saved state of its parts.
        for (Module module : ModuleManager.all()) {
            if (module instanceof ModuleGroup) continue;
            Map<?, ?> entry = map(modules.get(module.name()));
            if (entry.get("enabled") instanceof Boolean b) module.setEnabled(b);
        }
        ModuleManager.syncGroups();
    }

    private static int rgb(Number n) {
        return (int)Math.clamp(n.doubleValue(), 0d, 255d);
    }

    static ApplyResult applySafely(Map<String, Object> data, boolean keepKeys) {
        Map<String, Object> before;
        try {
            validate(data);
            before = capture();
        } catch (RuntimeException e) {
            return new ApplyResult(null, "Invalid profile");
        }
        boolean legacyAttempted = false, modulesAttempted = false;
        try {
            apply(data, keepKeys);
            // A profile affects these two config files, not waypoint/HUD-layout history.
            // The ordinary autosave deliberately tolerates IO errors, but Apply/Undo must not
            // report success when the new settings are not on disk.
            legacyAttempted = true;
            if (!LegacyConfigIO.saveChecked()) throw new IllegalStateException("legacy settings not saved");
            modulesAttempted = true;
            if (!ModuleConfigStore.saveChecked()) throw new IllegalStateException("module settings not saved");
            StudioPanel.invalidateHistory();
            return new ApplyResult(before, null);
        } catch (RuntimeException failure) {
            try {
                apply(before, false);
            } catch (RuntimeException rollback) {
                System.err.println("[ChromaVisuals] Profile apply/restore failed: " + failure + "; " + rollback);
                return new ApplyResult(null, "Profile failed; could not restore all settings");
            }
            // Independently attempt to restore each file that may have changed; a first
            // failure must not prevent recovery of a second file. No disk transaction or
            // rollback guarantee is claimed if the filesystem is still unavailable.
            boolean saved = true;
            if (legacyAttempted) saved &= tryRestore(LegacyConfigIO::saveChecked);
            if (modulesAttempted) saved &= tryRestore(ModuleConfigStore::saveChecked);
            if (!saved) return new ApplyResult(null, "Profile save failed; previous settings restored in memory, disk not verified");
            if (legacyAttempted || modulesAttempted)
                return new ApplyResult(null, "Profile save failed; previous settings restored");
            return new ApplyResult(null, "Profile failed; previous settings restored");
        }
    }

    private static boolean tryRestore(java.util.function.BooleanSupplier write){
        try{return write.getAsBoolean();}
        catch(RuntimeException ex){
            System.err.println("[ChromaVisuals] Could not persist restored profile settings: " + ex);
            return false;
        }
    }
}
