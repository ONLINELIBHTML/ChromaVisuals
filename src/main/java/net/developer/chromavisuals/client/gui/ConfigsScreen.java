package net.developer.chromavisuals.client.gui;

import net.developer.chromavisuals.client.ModFont;
import net.developer.chromavisuals.ModConfig;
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
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Full local profiles (distinct from the small visual Studio scene codes). */
public class ConfigsScreen extends MenuScreenBase {
    private final Screen parent;
    private final Path configsDir;
    private final List<String> profiles = new ArrayList<>();

    private int selected = -1;
    private String nameText = "";
    private TextField nameField;
    private Widgets.Button deleteButton, saveButton, applyButton, undoButton, keysButton;
    private boolean keepKeys = true;

    private Map<String, Object> preview, previous;
    private LocalProfiles.Summary summary;
    private String previewName;
    private boolean invalidProfile, previewBackup;

    private String status = "";
    private int statusColor = UiTheme.TEXT_DIM;
    private float statusTime;
    private long deleteArmedAt, saveArmedAt;
    private String deleteArmedName, saveArmedName;

    public ConfigsScreen(Screen parent) {
        super("Configs");
        this.parent = parent;
        this.configsDir = profilesDir();
        this.refreshProfiles();
    }

    private static String tr(String ru, String en) {
        return ModConfig.descriptionsRussian ? ru : en;
    }

    @Override
    protected int preferredWidth() { return 440; }

    @Override
    protected int preferredHeight() { return 400; }

    @Override
    protected void build() {
        this.addFixed(new Widgets.IconButton(Widgets.Icon.BACK, false, this::goBack),
                this.winX + 10, this.winY + 8, 24, 24);
        this.addFixed(new Widgets.IconButton(Widgets.Icon.CLOSE, true, this::onClose),
                this.winX + this.winW - 34, this.winY + 8, 24, 24);

        int x = this.winX + 16;
        int w = this.winW - 32;
        int y = this.winY + HEADER_H + 8;
        int saveW = Math.min(106, Math.max(76, w / 3));
        this.nameField = new TextField(tr("Имя профиля", "Profile name")).maxLength(40)
                .onChange(text -> { this.nameText = text; this.disarmSave(); })
                .onEnter(this::onSave);
        this.addField(this.nameField, x, y, w - saveW - 6, 26);
        this.nameField.setValue(this.nameText);
        this.saveButton = this.addFixed(new Widgets.Button(tr("Сохранить", "Save"), Widgets.Button.PRIMARY, this::onSave),
                x + w - saveW, y, saveW, 26);

        int listTop = y + 26 + 6;
        int buttonsY = this.winY + this.winH - 46;
        this.scroll.setBounds(x, listTop, w - 8, Math.max(18, buttonsY - 6 - listTop));

        int gap = 4, bw = (w - gap * 2) / 3;
        this.applyButton = this.addFixed(new Widgets.Button(tr("Применить", "Apply"), Widgets.Button.PRIMARY, this::onLoad),
                x, buttonsY, bw, 24);
        this.undoButton = this.addFixed(new Widgets.Button(tr("Отмена", "Undo"), Widgets.Button.NEUTRAL, this::onUndo),
                x + bw + gap, buttonsY, bw, 24);
        this.deleteButton = this.addFixed(new Widgets.Button(tr("Удалить", "Delete"), Widgets.Button.DANGER, this::onDelete),
                x + (bw + gap) * 2, buttonsY, bw, 24);
        this.applyButton.tooltip(tr("Применить выбранный профиль после предпросмотра", "Apply selected profile after preview"));
        this.undoButton.tooltip(tr("Вернуть состояние до последней загрузки в этом окне", "Restore the settings before the last load in this screen"));
        this.refreshPreview();
        this.fillList();
    }

    private String keyLabel() {
        return this.keepKeys ? tr("Клавиши: свои", "Keys: keep mine") : tr("Клавиши: из файла", "Keys: from profile");
    }

    private void fillList() {
        this.scroll.clear();
        int rowW = this.scroll.w - 3;
        int half = (rowW - 6) * 2 / 3;

        this.keysButton = new Widgets.Button(this.keyLabel(), Widgets.Button.NEUTRAL, () -> {
            this.keepKeys = !this.keepKeys;
            this.keysButton.setLabel(this.keyLabel());
        });
        this.keysButton.size(half, 23);
        this.keysButton.tooltip(tr("По умолчанию текущие назначения клавиш сохраняются", "Current keybinds are preserved by default"));
        this.scroll.add(this.keysButton, 0, 0);
        this.scroll.add(new Widgets.Button(tr("Обновить", "Refresh"), Widgets.Button.NEUTRAL, () -> {
            this.disarmDelete();
            this.refreshProfiles();
            this.refreshPreview();
            this.fillList();
        }).size(rowW - half - 6, 23), half + 6, 0);

        var card = new PreviewCard(rowW);
        this.scroll.add(card, 0, 28);
        int y = 28 + card.h + 6;
        if (this.profiles.isEmpty()) {
            this.scroll.add(new Widgets.TextBlock(this.font,
                    tr("Нет профилей. Введите имя и сохраните текущие настройки.",
                            "No local profiles. Enter a name and save the current settings."),
                    rowW, UiTheme.TEXT_FAINT), 0, y);
            return;
        }
        for (int i = 0; i < this.profiles.size(); i++) {
            ProfileRow row = new ProfileRow(i, this.profiles.get(i), rowW);
            this.scroll.add(row, 0, y);
            y += row.h + 5;
        }
    }

    private String selectedName() {
        return this.selected >= 0 && this.selected < this.profiles.size() ? this.profiles.get(this.selected) : null;
    }

    private static String displayName(String name) {
        return name == null ? "" : name.endsWith(".json") ? name.substring(0, name.length() - 5) : name;
    }

    private void refreshProfiles() {
        String old = this.selectedName();
        this.profiles.clear();
        for (String name : profileNames()) this.profiles.add(name + ".json");
        this.selected = old == null ? -1 : this.profiles.indexOf(old);
        if (this.selected < 0 && !this.profiles.isEmpty()) this.selected = 0;
    }

    private void refreshPreview() {
        this.preview = null;
        this.summary = null;
        this.invalidProfile = false;
        this.previewBackup = false;
        this.previewName = this.selectedName();
        if (this.previewName != null) {
            try {
                var candidate = LocalProfiles.readForPreview(safeProfile(this.configsDir.resolve(this.previewName)));
                this.preview = candidate.data();
                this.previewBackup = candidate.backup();
                this.summary = LocalProfiles.describe(this.preview);
            } catch (IOException | RuntimeException e) {
                this.preview = null;
                this.previewBackup = false;
                this.invalidProfile = true;
            }
        }
        if (this.applyButton != null) this.applyButton.enabled = this.preview != null;
        if (this.undoButton != null) this.undoButton.enabled = this.previous != null;
        if (this.deleteButton != null) this.deleteButton.enabled = this.previewName != null;
    }

    private String summaryLine() {
        if (this.invalidProfile) return tr("Неверный или недоступный файл", "Invalid or unreadable file");
        if (this.summary == null) return tr("Выберите профиль для просмотра", "Select a profile to preview");
        return tr("Вкл. ", "On ") + this.summary.enabled() + tr(" · Выкл. ", " · Off ") + this.summary.disabled()
                + tr(" · Настр. ", " · Values ") + this.summary.settings()
                + tr(" · Кл. ", " · Keys ") + (this.keepKeys ? 0 : this.summary.keys());
    }

    private void setStatus(String text, int color) {
        this.status = text;
        this.statusColor = color;
        this.statusTime = 5f;
    }

    private void goBack() {
        Minecraft.getInstance().setScreen(this.parent);
    }

    @Override
    protected void onEscape() { this.goBack(); }

    private static String sanitize(String raw) {
        String s = raw.trim();
        if (s.toLowerCase(Locale.ROOT).endsWith(".json")) s = s.substring(0, s.length() - 5);
        s = s.replaceAll("[^\\p{L}\\p{N} _.-]", "_");
        while (s.startsWith(".")) s = s.substring(1);
        if (s.length() > 40) s = s.substring(0, 40);
        return s.trim();
    }

    private void onSave() {
        String name = sanitize(this.nameText);
        if (name.isEmpty()) {
            this.setStatus(tr("Введите имя профиля", "Enter a profile name"), UiTheme.WARNING);
            return;
        }
        String fileName = name + ".json";
        Path file = this.configsDir.resolve(fileName);
        if (Files.isSymbolicLink(file)) {
            this.setStatus(tr("Ссылки на файлы не заменяются", "Linked profiles are not overwritten"), UiTheme.WARNING);
            return;
        }
        long now = System.nanoTime();
        if (Files.exists(file) && (!fileName.equals(this.saveArmedName) || now - this.saveArmedAt > 5_000_000_000L)) {
            this.saveArmedName = fileName;
            this.saveArmedAt = now;
            this.saveButton.setLabel(tr("Заменить?", "Overwrite?"));
            this.setStatus(tr("Профиль уже есть. Повторите сохранение для замены.", "Profile exists. Press Save again to replace it."), UiTheme.WARNING);
            return;
        }
        this.disarmSave();
        try {
            if (!LocalProfiles.write(file, LocalProfiles.capture())) {
                this.setStatus(tr("Не удалось сохранить профиль", "Could not save the profile"), UiTheme.DANGER);
                return;
            }
        } catch (RuntimeException e) {
            this.setStatus(tr("Не удалось сохранить профиль", "Could not save the profile"), UiTheme.DANGER);
            return;
        }

        this.nameText = name;
        this.nameField.setValue(name);
        this.refreshProfiles();
        this.selected = this.profiles.indexOf(fileName);
        this.disarmDelete();
        this.refreshPreview();
        this.fillList();
        this.setStatus(tr("Сохранён: ", "Saved: ") + name, UiTheme.SUCCESS);
    }

    private void onLoad() {
        String name = this.selectedName();
        if (name == null || this.preview == null) {
            this.setStatus(tr("Сначала выберите профиль", "Select a profile first"), UiTheme.WARNING);
            return;
        }
        LocalProfiles.ReadResult fresh;
        try {
            fresh = LocalProfiles.readForPreview(safeProfile(this.configsDir.resolve(name)));
        } catch (IOException | RuntimeException e) {
            this.refreshPreview();
            this.setStatus(tr("Файл недоступен. Настройки не изменены.", "File unreadable. Settings unchanged."), UiTheme.DANGER);
            return;
        }
        if (!name.equals(this.previewName) || fresh.backup() != this.previewBackup || !fresh.data().equals(this.preview)
                || !LocalProfiles.describe(fresh.data()).equals(this.summary)) {
            this.refreshPreview();
            this.setStatus(tr("Данные изменились, проверьте новый предпросмотр.", "Data changed. Review the updated preview."), UiTheme.WARNING);
            return;
        }
        var result = LocalProfiles.applySafely(fresh.data(), this.keepKeys);
        if (result.error() != null) {
            this.refreshPreview();
            this.setStatus(profileError(result.error()), UiTheme.DANGER);
            return;
        }
        this.previous = result.before();
        this.refreshPreview();
        this.setStatus((fresh.backup() ? tr("Применена копия: ", "Applied backup: ") : tr("Применён: ", "Applied: ")) + displayName(name)
                + (this.keepKeys ? tr(" · клавиши сохранены", " · keys kept") : ""), UiTheme.SUCCESS);
    }

    private static String profileError(String error) {
        return switch (error) {
            case "Profile failed; previous settings restored" ->
                    tr("Ошибка загрузки; прежние настройки восстановлены.", error);
            case "Profile failed; could not restore all settings" ->
                    tr("Ошибка загрузки; восстановлены не все настройки.", error);
            case "Profile save failed; previous settings restored" ->
                    tr("Ошибка записи; прежние настройки восстановлены.", error);
            case "Profile save failed; previous settings restored in memory, disk not verified" ->
                    tr("Ошибка записи; восстановлено в игре, диск не проверен.", error);
            default -> tr("Неверный профиль", error);
        };
    }

    private void onUndo() {
        if (this.previous == null) return;
        var result = LocalProfiles.applySafely(this.previous, false);
        if (result.error() == null) {
            this.previous = null;
            this.refreshPreview();
            this.setStatus(tr("Прежние настройки восстановлены", "Previous settings restored"), UiTheme.SUCCESS);
        } else {
            this.refreshPreview();
            this.setStatus(profileError(result.error()), UiTheme.DANGER);
        }
    }

    /** Public API kept for the Profile Hotkeys module. */
    public static Path profilesDir() {
        return FabricLoader.getInstance().getConfigDir().resolve("chromavisuals").resolve("configs");
    }

    private static Path safeProfile(Path file) throws IOException {
        Path root = profilesDir().toRealPath();
        Path real = file.toRealPath();
        if (!root.equals(real.getParent()) || !real.getFileName().toString().endsWith(".json"))
            throw new IOException("Profile outside local directory");
        return real;
    }

    public static List<String> profileNames() {
        List<String> names = new ArrayList<>();
        Path dir = profilesDir();
        if (Files.isDirectory(dir)) {
            try (var stream = Files.list(dir)) {
                stream.filter(Files::isRegularFile).map(p -> p.getFileName().toString())
                        .filter(n -> n.endsWith(".json"))
                        .map(n -> displayName(n))
                        .forEach(names::add);
            } catch (IOException ignored) {
                // The local folder may be unavailable.
            }
        }
        names.sort(String.CASE_INSENSITIVE_ORDER);
        return names;
    }

    /** Hotkeys retain existing behaviour: the saved keybinds are included. */
    public static String loadProfile(Path file) {
        try {
            return LocalProfiles.applySafely(LocalProfiles.read(safeProfile(file)), false).error();
        } catch (IOException | RuntimeException e) {
            return "Could not load the profile. Review it in Configs.";
        }
    }

    private void onDelete() {
        String name = this.selectedName();
        if (name == null) return;
        long now = System.nanoTime();
        if (!name.equals(this.deleteArmedName) || now - this.deleteArmedAt > 3_000_000_000L) {
            this.deleteArmedName = name;
            this.deleteArmedAt = now;
            this.deleteButton.setLabel(tr("Точно?", "Really?"));
            this.setStatus(tr("Нажмите удалить ещё раз.", "Press Delete again."), UiTheme.WARNING);
            return;
        }
        try {
            Files.deleteIfExists(this.configsDir.resolve(name));
            this.setStatus(tr("Удалён: ", "Deleted: ") + displayName(name), UiTheme.TEXT_DIM);
        } catch (IOException e) {
            this.setStatus(tr("Не удалось удалить файл", "Could not delete the file"), UiTheme.DANGER);
        }
        this.disarmDelete();
        this.disarmSave();
        this.refreshProfiles();
        this.refreshPreview();
        this.fillList();
    }

    private void disarmDelete() {
        this.deleteArmedAt = 0L;
        this.deleteArmedName = null;
        if (this.deleteButton != null) this.deleteButton.setLabel(tr("Удалить", "Delete"));
    }

    private void disarmSave() {
        this.saveArmedAt = 0L;
        this.saveArmedName = null;
        if (this.saveButton != null) this.saveButton.setLabel(tr("Сохранить", "Save"));
    }

    @Override
    protected void frameUpdate() {
        long now = System.nanoTime();
        if (this.deleteArmedName != null && now - this.deleteArmedAt > 3_000_000_000L) this.disarmDelete();
        if (this.saveArmedName != null && now - this.saveArmedAt > 5_000_000_000L) this.disarmSave();
    }

    @Override
    protected void drawChrome(GuiGraphicsExtractor g, int mouseX, int mouseY, float dt) {
        Font font = this.font;
        UiTheme.textFit(g, font, tr("Локальные профили", "Local profiles"),
                this.winX + 44, this.winY + 16, this.winW - 88, UiTheme.TEXT);
        UiTheme.fill(g, this.winX + 1, this.winY + HEADER_H, this.winX + this.winW - 1, this.winY + HEADER_H + 1, 0x1AFFFFFF);
        int fy = this.winY + this.winH - 16;
        if (this.statusTime > 0f) {
            this.statusTime -= dt;
            // Status messages are localized at construction and can include the exact saved name.
            UiTheme.textFitLiteral(g, font, this.status, this.winX + 16, fy, this.winW - 32, this.statusColor);
        } else {
            UiTheme.textFit(g, font, this.summaryLine(), this.winX + 16, fy, this.winW - 32, UiTheme.TEXT_FAINT);
        }
    }

    private final class PreviewCard extends UiElement {
        private PreviewCard(int width) { this.size(width, 62); }

        @Override
        public void render(GuiGraphicsExtractor g, Font font, float dt) {
            UiTheme.rrect(g, this.x, this.y, this.w, this.h, 6, UiTheme.CARD);
            UiTheme.rrectBorder(g, this.x, this.y, this.w, this.h, 6, UiTheme.BORDER);
            UiTheme.textFitLiteral(g, font, (previewBackup ? tr("КОПИЯ · ", "BACKUP · ") : tr("ПРЕДПРОСМОТР · ", "PREVIEW · ")) + displayName(previewName),
                    this.x + 8, this.y + 7, this.w - 16, previewBackup ? UiTheme.WARNING : UiTheme.TEXT);
            UiTheme.textFit(g, font, summaryLine(), this.x + 8, this.y + 21, this.w - 16,
                    invalidProfile ? UiTheme.WARNING : UiTheme.TEXT_DIM);
            UiTheme.textFit(g, font, summary != null && keepKeys
                            ? tr("Другие клавиши в файле: ", "Different keys in file: ") + summary.keys()
                            : tr("Выбор не меняет настройки", "Selection does not change settings"),
                    this.x + 8, this.y + 34, this.w - 16, UiTheme.TEXT_DIM);
            UiTheme.textFit(g, font, previewBackup
                            ? tr("Основной файл повреждён. Применить копию?", "Main unreadable. Apply uses this backup.")
                            : tr("Изменения только после Применить", "Changes only after Apply"),
                    this.x + 8, this.y + 47, this.w - 16, previewBackup ? UiTheme.WARNING : UiTheme.TEXT_FAINT);
        }
    }

    private final class ProfileRow extends UiElement {
        private final int index;
        private final String fileName;
        private final String info;

        private ProfileRow(int index, String fileName, int width) {
            this.index = index;
            this.fileName = fileName;
            this.size(width, 33);
            String date = "";
            try {
                Path file = ConfigsScreen.this.configsDir.resolve(fileName);
                date = new SimpleDateFormat("dd.MM.yyyy HH:mm").format(new Date(Files.getLastModifiedTime(file).toMillis()));
            } catch (IOException ignored) {}
            this.info = date;
        }

        @Override
        public void render(GuiGraphicsExtractor g, Font font, float dt) {
            boolean selected = this.index == ConfigsScreen.this.selected;
            int fill = UiTheme.lerpColor(UiTheme.CARD, UiTheme.CARD_HOVER, this.hoverAnim);
            if (selected) fill = UiTheme.lerpColor(fill, UiTheme.accent(), 0.14f);
            UiTheme.rrect(g, this.x, this.y, this.w, this.h, 6, fill);
            UiTheme.rrectBorder(g, this.x, this.y, this.w, this.h, 6,
                    selected ? UiTheme.accent() : UiTheme.lerpColor(UiTheme.BORDER, UiTheme.BORDER_STRONG, this.hoverAnim));
            String name = (selected ? "> " : "") + displayName(this.fileName);
            int infoW = ModFont.width(font, this.info);
            int ty = this.y + (this.h - font.lineHeight) / 2 + 1;
            if (this.w - infoW < 110) {
                UiTheme.textFitLiteral(g, font, name, this.x + 8, this.y + 5, this.w - 16, selected ? UiTheme.TEXT : UiTheme.TEXT_DIM);
                UiTheme.textFit(g, font, this.info, this.x + 8, this.y + 18, this.w - 16, UiTheme.TEXT_FAINT);
            } else {
                UiTheme.textFitLiteral(g, font, name, this.x + 8, ty, this.w - infoW - 26, selected ? UiTheme.TEXT : UiTheme.TEXT_DIM);
                UiTheme.text(g, font, this.info, this.x + this.w - 8 - infoW, ty, UiTheme.TEXT_FAINT);
            }
        }

        @Override
        public boolean mouseClicked(double mx, double my, int button) {
            if (button != 0) return false;
            playClick();
            ConfigsScreen.this.selected = this.index;
            ConfigsScreen.this.disarmDelete();
            ConfigsScreen.this.disarmSave();
            String name = displayName(this.fileName);
            ConfigsScreen.this.nameText = name;
            ConfigsScreen.this.nameField.setValue(name);
            ConfigsScreen.this.refreshPreview();
            ConfigsScreen.this.statusTime = 0f;
            return true;
        }
    }
}
