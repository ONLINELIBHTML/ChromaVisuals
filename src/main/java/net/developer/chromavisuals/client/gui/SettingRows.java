package net.developer.chromavisuals.client.gui;

import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.ColorSetting;
import net.developer.chromavisuals.api.module.KeybindSetting;
import net.developer.chromavisuals.api.module.ModeSetting;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.api.module.Setting;
import net.developer.chromavisuals.api.module.TextSetting;
import net.developer.chromavisuals.client.gui.components.TextField;
import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.developer.chromavisuals.client.gui.components.UiElement;
import net.developer.chromavisuals.client.gui.components.Widgets;

/** Создаёт строку интерфейса подходящего типа для настройки модуля. */
public final class SettingRows {

    private SettingRows() {
    }

    public static UiElement create(Setting setting, int w) {
        UiElement row = null;

        if (setting instanceof BooleanSetting b) {
            row = new Widgets.ToggleRow(b.name(), "", b::get, b::set, w);
        } else if (setting instanceof NumberSetting n) {
            row = new Widgets.SliderRow(n.name(), n.min(), n.max(), n.step(), n.suffix(), n::get, n::set, w);
        } else if (setting instanceof ModeSetting m) {
            row = new Widgets.ModeRow(m.name(), m.modes(), m::index, m::setIndex, w);
        } else if (setting instanceof ColorSetting c) {
            row = new Widgets.ColorRow(c.name(), c, true, w);
        } else if (setting instanceof net.developer.chromavisuals.api.module.FolderSetting f) {
            row = new net.developer.chromavisuals.client.gui.components.FolderRow(f, w);
        } else if (setting instanceof TextSetting t) {
            TextField field = new TextField(t.hint()).maxLength(t.maxLength()).prefix(t.name());
            field.setValue(t.get());
            field.onChange(t::set);
            field.size(w, UiTheme.ROW_H);
            row = field;
        } else if (setting instanceof KeybindSetting k) {
            row = new Widgets.KeybindRow(k.name(), k, w);
        }

        if (row != null) {
            row.tooltip(setting instanceof net.developer.chromavisuals.api.module.FolderSetting
                    ? setting.description() + ". " + net.developer.chromavisuals.Translations.ui("Right click: back to the default folder")
                    : setting.description());
        }

        return row;
    }
}
