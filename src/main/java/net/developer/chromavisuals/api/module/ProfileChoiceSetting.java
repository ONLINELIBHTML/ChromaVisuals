package net.developer.chromavisuals.api.module;

import net.developer.chromavisuals.client.gui.ConfigsScreen;

import java.util.ArrayList;
import java.util.List;

/**
 * Выбор сохранённого профиля настроек (выпадающий список). Хранит имя профиля, а не номер,
 * поэтому появление новых профилей не сбивает выбор. Список обновляется через {@link #refresh()}.
 */
public class ProfileChoiceSetting extends ModeSetting {

    public static final String NONE = "-";

    private String selected = NONE;

    public ProfileChoiceSetting(String name, String description) {
        super(name, description, new String[]{NONE}, 0);
    }

    public void refresh() {
        List<String> names = new ArrayList<>();
        names.add(NONE);
        names.addAll(ConfigsScreen.profileNames());
        int idx = Math.max(0, names.indexOf(this.selected));
        this.replaceModes(names.toArray(new String[0]), idx);
    }

    /** Имя выбранного профиля или null. */
    public String profile() {
        // A removed/malformed saved name is retained for the dropdown to recover later,
        // but it must never become a filesystem path unless it is in the current local catalog.
        return this.index() > 0 && this.selected.equals(this.get()) ? this.selected : null;
    }

    @Override
    public void setIndex(int index) {
        super.setIndex(index);
        this.selected = this.get();
    }

    @Override
    public String serialize() {
        return this.selected;
    }

    @Override
    public void deserialize(String raw) {
        // "\u2014" - так "нет профиля" хранилось в старых конфигах
        this.selected = raw == null || raw.isBlank() || raw.equals("\u2014") ? NONE : raw;
        this.refresh();
    }
}
