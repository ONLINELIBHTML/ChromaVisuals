package net.developer.chromavisuals.client.gui;

import net.developer.chromavisuals.client.ModFont;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.api.module.KeybindSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.ModuleManager;
import net.developer.chromavisuals.api.module.Setting;
import net.developer.chromavisuals.client.ChromaVisualsClient;
import net.developer.chromavisuals.config.SafeJsonFile;
import net.developer.chromavisuals.client.gui.components.TextField;
import net.developer.chromavisuals.client.gui.components.UiElement;
import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.developer.chromavisuals.client.gui.components.Widgets;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

import java.io.IOException;
import java.io.Reader;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** Профили настроек: сохранить текущий набор, загрузить или удалить сохранённый. */
public class ConfigsScreen extends MenuScreenBase {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Type MAP_TYPE = new TypeToken<Map<String, Object>>() {
    }.getType();

    private final Screen parent;
    private final Path configsDir;
    private final List<String> profiles = new ArrayList<>();

    private int selected = -1;
    private String nameText = "";
    private TextField nameField;
    private Widgets.Button deleteButton;

    private String status = "";
    private int statusColor = UiTheme.TEXT_DIM;
    private float statusTime;

    private long deleteArmedAt;

    public ConfigsScreen(Screen parent) {
        super("Configs");
        this.parent = parent;
        this.configsDir = FabricLoader.getInstance().getConfigDir().resolve("chromavisuals").resolve("configs");
        this.refreshProfiles();
    }

    @Override
    protected int preferredWidth() {
        return 440;
    }

    @Override
    protected int preferredHeight() {
        return 400;
    }

    @Override
    protected void build() {
        this.addFixed(new Widgets.IconButton(Widgets.Icon.BACK, false, this::goBack),
                this.winX + 10, this.winY + 8, 24, 24);
        this.addFixed(new Widgets.IconButton(Widgets.Icon.CLOSE, true, this::onClose),
                this.winX + this.winW - 34, this.winY + 8, 24, 24);

        int x = this.winX + 16;
        int w = this.winW - 32;
        int y = this.winY + HEADER_H + 14;

        this.nameField = new TextField("Profile name").maxLength(40)
                .onChange(text -> this.nameText = text)
                .onEnter(this::onSave);
        this.addField(this.nameField, x, y, w - 104, 26);
        this.nameField.setValue(this.nameText);

        this.addFixed(new Widgets.Button("Save", Widgets.Button.PRIMARY, this::onSave), x + w - 96, y, 96, 26);

        int listTop = y + 26 + 12;
        int buttonsY = this.winY + this.winH - 24 - 28 - 14;
        int listH = buttonsY - 10 - listTop;

        this.scroll.setBounds(x, listTop, w - 8, Math.max(40, listH));

        int gap = 8;
        int bw = (w - gap * 2) / 3;
        this.addFixed(new Widgets.Button("Load", Widgets.Button.PRIMARY, this::onLoad), x, buttonsY, bw, 28);
        this.deleteButton = this.addFixed(new Widgets.Button("Delete", Widgets.Button.DANGER, this::onDelete),
                x + bw + gap, buttonsY, bw, 28);
        this.addFixed(new Widgets.Button("Refresh", Widgets.Button.NEUTRAL, () -> {
            this.refreshProfiles();
            this.fillList();
        }), x + (bw + gap) * 2, buttonsY, bw, 28);

        this.fillList();
    }

    private void fillList() {
        this.scroll.clear();
        int rowW = this.scroll.w - 8;

        if (this.profiles.isEmpty()) {
            this.scroll.add(new Widgets.TextBlock(this.font,
                    "No saved configs yet. Enter a name and press Save.", rowW, UiTheme.TEXT_FAINT), 0, 0);
            return;
        }

        int y = 0;
        for (int i = 0; i < this.profiles.size(); i++) {
            ProfileRow row = new ProfileRow(i, this.profiles.get(i), rowW);
            this.scroll.add(row, 0, y);
            y += row.h + 5;
        }
    }

    private void refreshProfiles() {
        String previous = this.selected >= 0 && this.selected < this.profiles.size() ? this.profiles.get(this.selected) : null;
        this.profiles.clear();

        if (Files.isDirectory(this.configsDir)) {
            try (var stream = Files.list(this.configsDir)) {
                stream.filter(p -> p.getFileName().toString().endsWith(".json"))
                        .map(p -> p.getFileName().toString())
                        .forEach(this.profiles::add);
            } catch (IOException ignored) {
                // Папка недоступна - показываем пустой список.
            }
        }

        this.profiles.sort(String.CASE_INSENSITIVE_ORDER);
        this.selected = previous != null ? this.profiles.indexOf(previous) : -1;

        if (this.selected < 0 && !this.profiles.isEmpty()) {
            this.selected = 0;
        }
    }

    private void setStatus(String text, int color) {
        this.status = text;
        this.statusColor = color;
        this.statusTime = 4f;
    }

    private void goBack() {
        Minecraft.getInstance().setScreen(this.parent);
    }

    @Override
    protected void onEscape() {
        this.goBack();
    }

    private static String sanitize(String raw) {
        String s = raw.trim();

        if (s.toLowerCase().endsWith(".json")) {
            s = s.substring(0, s.length() - 5);
        }

        s = s.replaceAll("[^\\p{L}\\p{N} _.-]", "_");

        while (s.startsWith(".")) {
            s = s.substring(1);
        }

        if (s.length() > 40) {
            s = s.substring(0, 40);
        }

        return s.trim();
    }

    private void onSave() {
        String name = sanitize(this.nameText);

        if (name.isEmpty()) {
            this.setStatus("Enter a profile name", UiTheme.WARNING);
            return;
        }

        Map<String, Object> data = new LinkedHashMap<>();

        Map<String, Object> modConfig = new LinkedHashMap<>();
        modConfig.put("hudEnabled", ModConfig.hudEnabled);
        modConfig.put("hudOpacity", ModConfig.hudOpacity);
        modConfig.put("hudSyncAccent", ModConfig.hudSyncAccent);
        modConfig.put("menuAccentR", ModConfig.menuAccentR);
        modConfig.put("menuAccentG", ModConfig.menuAccentG);
        modConfig.put("menuAccentB", ModConfig.menuAccentB);
        modConfig.put("menuAnimationSpeed", ModConfig.menuAnimationSpeed);
        modConfig.put("menuBackgroundDim", ModConfig.menuBackgroundDim);
        modConfig.put("menuUiScale", ModConfig.menuUiScale);
        modConfig.put("autoDeathWaypoint", ModConfig.autoDeathWaypoint);
        data.put("modConfig", modConfig);

        Map<String, Object> modules = new LinkedHashMap<>();
        for (Module module : ModuleManager.all()) {
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("enabled", module.isEnabled());

            for (Setting setting : module.settings()) {
                entry.put(setting.name(), setting.serialize());
            }

            entry.put("__key", module.keybind().serialize());
            modules.put(module.name(), entry);
        }
        data.put("modules", modules);

        Path file = this.configsDir.resolve(name + ".json");

        // Запись атомарная: профиль не может остаться наполовину записанным
        if (!SafeJsonFile.write(file, GSON.toJson(data))) {
            this.setStatus("Could not save the profile", UiTheme.DANGER);
            return;
        }

        this.nameText = name;
        this.nameField.setValue(name);
        this.refreshProfiles();
        this.selected = this.profiles.indexOf(name + ".json");
        this.fillList();
        this.setStatus("Saved: " + name, UiTheme.SUCCESS);
    }

    private void onLoad() {
        if (this.selected < 0 || this.selected >= this.profiles.size()) {
            this.setStatus("Select a profile in the list", UiTheme.WARNING);
            return;
        }

        String fileName = this.profiles.get(this.selected);
        String error = loadProfile(this.configsDir.resolve(fileName));
        if (error == null) {
            this.setStatus("Loaded: " + fileName.replace(".json", ""), UiTheme.SUCCESS);
        } else {
            this.setStatus(error, UiTheme.DANGER);
        }
    }

    /** Папка с сохранёнными профилями. */
    public static Path profilesDir() {
        return FabricLoader.getInstance().getConfigDir().resolve("chromavisuals").resolve("configs");
    }

    /** Имена сохранённых профилей (без .json), по алфавиту. */
    public static List<String> profileNames() {
        List<String> names = new ArrayList<>();
        Path dir = profilesDir();
        if (Files.isDirectory(dir)) {
            try (var stream = Files.list(dir)) {
                stream.map(p -> p.getFileName().toString())
                        .filter(n -> n.endsWith(".json"))
                        .map(n -> n.substring(0, n.length() - 5))
                        .forEach(names::add);
            } catch (IOException ignored) {
                // папка недоступна
            }
        }
        names.sort(String.CASE_INSENSITIVE_ORDER);
        return names;
    }

    /** Загружает профиль. Возвращает null при успехе или текст ошибки. */
    @SuppressWarnings("unchecked")
    public static String loadProfile(Path file) {
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            Map<String, Object> data = GSON.fromJson(reader, MAP_TYPE);

            if (data == null) {
                return "The profile file is empty";
            }

            Object mc = data.get("modConfig");
            if (mc instanceof Map<?, ?> raw) {
                Map<String, Object> m = (Map<String, Object>) raw;
                setIf(m, "hudEnabled", v -> ModConfig.hudEnabled = (Boolean) v);
                setIf(m, "hudOpacity", v -> ModConfig.hudOpacity = ((Number) v).floatValue());
                setIf(m, "hudSyncAccent", v -> ModConfig.hudSyncAccent = (Boolean) v);
                setIf(m, "menuAccentR", v -> ModConfig.menuAccentR = clampInt(((Number) v).intValue(), 0, 255));
                setIf(m, "menuAccentG", v -> ModConfig.menuAccentG = clampInt(((Number) v).intValue(), 0, 255));
                setIf(m, "menuAccentB", v -> ModConfig.menuAccentB = clampInt(((Number) v).intValue(), 0, 255));
                setIf(m, "menuAnimationSpeed", v -> ModConfig.menuAnimationSpeed = ((Number) v).floatValue());
                setIf(m, "menuBackgroundDim", v -> ModConfig.menuBackgroundDim = clampInt(((Number) v).intValue(), 0, 255));
                setIf(m, "menuUiScale", v -> ModConfig.menuUiScale = ((Number) v).floatValue());
                setIf(m, "autoDeathWaypoint", v -> ModConfig.autoDeathWaypoint = (Boolean) v);
            }

            Object mods = data.get("modules");
            if (mods instanceof Map<?, ?> rawMods) {
                Map<String, Object> modules = (Map<String, Object>) rawMods;

                for (Module module : ModuleManager.all()) {
                    Object entry = modules.get(module.name());

                    if (!(entry instanceof Map<?, ?> rawEntry)) {
                        continue;
                    }

                    Map<String, Object> e = (Map<String, Object>) rawEntry;
                    Object enabled = e.get("enabled");

                    if (enabled instanceof Boolean b) {
                        module.setEnabled(b);
                    }

                    for (Setting setting : module.settings()) {
                        Object value = e.get(setting.name());
                        if (value instanceof String s) {
                            setting.deserialize(s);
                        }
                    }

                    Object key = e.get("__key");
                    if (key instanceof String s) {
                        KeybindSetting keybind = module.keybind();
                        keybind.deserialize(s);
                    }
                }
            }

            ChromaVisualsClient.saveAll();
            return null;
        } catch (IOException | RuntimeException e) {
            return "Could not load the profile";
        }
    }

    private static int clampInt(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }

    private static void setIf(Map<String, Object> map, String key, Consumer<Object> consumer) {
        Object value = map.get(key);
        if (value != null) {
            consumer.accept(value);
        }
    }

    private void onDelete() {
        if (this.selected < 0 || this.selected >= this.profiles.size()) {
            this.setStatus("Select a profile in the list", UiTheme.WARNING);
            return;
        }

        long now = System.nanoTime();

        // Двухшаговое удаление: первый клик "взводит" кнопку, второй в течение 3 секунд удаляет
        if (this.deleteArmedAt == 0L || now - this.deleteArmedAt > 3_000_000_000L) {
            this.deleteArmedAt = now;
            this.deleteButton.setLabel("Really delete?");
            return;
        }

        String fileName = this.profiles.get(this.selected);

        try {
            Files.deleteIfExists(this.configsDir.resolve(fileName));
            this.setStatus("Deleted: " + fileName.replace(".json", ""), UiTheme.TEXT_DIM);
        } catch (IOException e) {
            this.setStatus("Could not delete the file", UiTheme.DANGER);
        }

        this.disarmDelete();
        this.refreshProfiles();
        this.fillList();
    }

    private void disarmDelete() {
        this.deleteArmedAt = 0L;

        if (this.deleteButton != null) {
            this.deleteButton.setLabel("Delete");
        }
    }

    @Override
    protected void frameUpdate() {
        if (this.deleteArmedAt != 0L && System.nanoTime() - this.deleteArmedAt > 3_000_000_000L) {
            this.disarmDelete();
        }
    }

    @Override
    protected void drawChrome(GuiGraphicsExtractor g, int mouseX, int mouseY, float dt) {
        Font font = this.font;
        UiTheme.textBold(g, font, "Configurations", this.winX + 44, this.winY + 16, UiTheme.TEXT);
        UiTheme.fill(g, this.winX + 1, this.winY + HEADER_H, this.winX + this.winW - 1, this.winY + HEADER_H + 1, 0x1AFFFFFF);

        int fy = this.winY + this.winH - 24;

        if (this.statusTime > 0f) {
            this.statusTime -= dt;
            UiTheme.textFit(g, font, this.status, this.winX + 16, fy, this.winW - 32, this.statusColor);
        } else {
            UiTheme.textFit(g, font, "Folder: config/chromavisuals/configs", this.winX + 16, fy, this.winW - 32,
                    UiTheme.TEXT_FAINT);
        }
    }

    private final class ProfileRow extends UiElement {
        private final int index;
        private final String fileName;
        private final String info;

        private ProfileRow(int index, String fileName, int width) {
            this.index = index;
            this.fileName = fileName;
            this.size(width, 36);

            String text = "";
            try {
                Path file = ConfigsScreen.this.configsDir.resolve(fileName);
                long modified = Files.getLastModifiedTime(file).toMillis();
                text = new SimpleDateFormat("dd.MM.yyyy HH:mm").format(new Date(modified));
            } catch (IOException ignored) {
                // Дата недоступна - просто не показываем.
            }
            this.info = text;
        }

        @Override
        public void render(GuiGraphicsExtractor g, Font font, float dt) {
            boolean selected = this.index == ConfigsScreen.this.selected;
            int fill = UiTheme.lerpColor(UiTheme.CARD, UiTheme.CARD_HOVER, this.hoverAnim);

            if (selected) {
                fill = UiTheme.lerpColor(fill, UiTheme.accent(), 0.14f);
            }

            UiTheme.rrect(g, this.x, this.y, this.w, this.h, 6, fill);
            UiTheme.rrectBorder(g, this.x, this.y, this.w, this.h, 6,
                    selected ? UiTheme.accent() : UiTheme.lerpColor(UiTheme.BORDER, UiTheme.BORDER_STRONG, this.hoverAnim));

            String name = this.fileName.endsWith(".json") ? this.fileName.substring(0, this.fileName.length() - 5) : this.fileName;
            int ty = this.y + (this.h - font.lineHeight) / 2 + 1;
            int infoW = ModFont.width(font, this.info);
            UiTheme.textFit(g, font, name, this.x + 12, ty, this.w - infoW - 36, selected ? UiTheme.TEXT : UiTheme.TEXT_DIM);
            UiTheme.text(g, font, this.info, this.x + this.w - 12 - infoW, ty, UiTheme.TEXT_FAINT);
        }

        @Override
        public boolean mouseClicked(double mx, double my, int button) {
            if (button != 0) {
                return false;
            }

            playClick();
            ConfigsScreen.this.selected = this.index;
            ConfigsScreen.this.disarmDelete();
            String name = this.fileName.endsWith(".json") ? this.fileName.substring(0, this.fileName.length() - 5) : this.fileName;
            ConfigsScreen.this.nameText = name;
            ConfigsScreen.this.nameField.setValue(name);
            return true;
        }
    }
}
