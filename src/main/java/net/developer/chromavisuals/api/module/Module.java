package net.developer.chromavisuals.api.module;

import net.developer.chromavisuals.Translations;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.List;

/**
 * Базовый класс любой функции мода. Наследники регистрируют свои
 * {@link Setting} через {@link #register(Setting)} - этого достаточно, чтобы
 * функция автоматически появилась карточкой в своей вкладке меню, получила
 * окно настроек (шестерёнка), keybind и сохранение в JSON-конфиге.
 */
public abstract class Module {

    private final String name;
    private final String description;
    private final Category category;
    private final List<Setting> settings = new ArrayList<>();
    private final KeybindSetting keybind;

    private boolean enabled;
    private ModuleGroup group;

    protected Module(String name, String description, Category category, boolean defaultEnabled) {
        this(name, description, category, defaultEnabled, KeybindSetting.NONE);
    }

    protected Module(String name, String description, Category category, boolean defaultEnabled, int defaultKey) {
        this.name = name;
        this.description = description;
        this.category = MenuLayout.place(name, category);
        this.enabled = defaultEnabled;
        // keybind есть у каждого модуля (по умолчанию NONE), назначается в окне настроек.
        this.keybind = new KeybindSetting(name + ".key", defaultKey);
    }

    protected final <T extends Setting> T register(T setting) {
        this.settings.add(setting);
        return setting;
    }

    public final String name() {
        return this.name;
    }

    public final String description() {
        return Translations.description(this.description);
    }

    public final Category category() {
        return this.category;
    }

    public final List<Setting> settings() {
        return this.settings;
    }

    /** Группа, в которую входит функция (её страница в меню), или null. */
    public final ModuleGroup menuGroup() {
        return this.group;
    }

    final void setGroup(ModuleGroup group) {
        this.group = group;
    }

    /** Скрытые функции не показываются в обычном меню (доступны только через секретное меню). */
    public boolean isHidden() {
        return false;
    }

    public final boolean hasSettings() {
        return !this.settings.isEmpty();
    }

    public final KeybindSetting keybind() {
        return this.keybind;
    }

    public final boolean isEnabled() {
        return this.enabled;
    }

    public final void setEnabled(boolean enabled) {
        if (this.enabled == enabled) {
            return;
        }

        this.enabled = enabled;

        if (enabled) {
            this.onEnable();
        } else {
            this.onDisable();
        }
    }

    /**
     * true - клавиша функции не включает и не выключает её, а только задействует,
     * и только когда функция включена в меню (например, Free Look).
     */
    public boolean hasActivationKey() {
        return false;
    }

    /** Клавиша задействования нажата (true) или отпущена (false). */
    public void onActivationKey(boolean down) {
    }

    public final void toggle() {
        this.setEnabled(!this.enabled);
    }

    /** Вызывается при включении модуля. */
    protected void onEnable() {
    }

    /** Вызывается при выключении модуля. */
    protected void onDisable() {
    }

    /** Вызывается при закрытии игры - модули, меняющие настройки игры, возвращают их обратно. */
    public void onClientStopping() {
    }

    /** Вызывается на каждый клиентский тик, только пока модуль включён. */
    public void onTick() {
    }

    /** Рисует HUD-элемент модуля, только пока модуль включён и hudEnabled=true. */
    public void renderHud(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
    }
}