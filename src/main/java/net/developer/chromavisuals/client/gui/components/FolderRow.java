package net.developer.chromavisuals.client.gui.components;

import net.developer.chromavisuals.api.module.FolderSetting;
import net.developer.chromavisuals.client.ModFont;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Util;
import org.lwjgl.util.tinyfd.TinyFileDialogs;

/**
 * Строка "папка сохранения": название, текущий путь и кнопки "Выбрать" (окно
 * выбора папки системы) и "Открыть". ПКМ по строке возвращает папку по умолчанию.
 */
public final class FolderRow extends UiElement {

    private static final int BTN_W = 62;
    private final FolderSetting setting;

    public FolderRow(FolderSetting setting, int width) {
        this.setting = setting;
        this.size(width, 40);
    }

    private int chooseX() {
        return this.x + this.w - 8 - BTN_W * 2 - 4;
    }

    private int openX() {
        return this.x + this.w - 8 - BTN_W;
    }

    private int btnY() {
        return this.y + 20;
    }

    @Override
    public void render(GuiGraphicsExtractor g, Font font, float dt) {
        if (this.hoverAnim > 0.01f) {
            UiTheme.rrect(g, this.x, this.y, this.w, this.h, 6, UiTheme.withAlpha(0xFFFFFFFF, 0.04f * this.hoverAnim));
        }
        UiTheme.text(g, font, this.setting.name(), this.x + 10, this.y + 5, UiTheme.TEXT);
        String path = this.setting.folder().toAbsolutePath().toString();
        int maxW = this.chooseX() - 8 - (this.x + 10);
        // путь не переводится, показываем его конец: начало обычно одинаковое
        String shown = path;
        while (shown.length() > 4 && ModFont.width(font, shown) > maxW) {
            shown = shown.substring(1);
        }
        if (!shown.equals(path)) {
            shown = "…" + shown;
        }
        ModFont.draw(g, font, shown, this.x + 10, this.y + 25, UiTheme.TEXT_FAINT, false);
        this.button(g, font, "Choose…", this.chooseX());
        this.button(g, font, "Open", this.openX());
    }

    private void button(GuiGraphicsExtractor g, Font font, String label, int bx) {
        boolean over = this.hovered && this.mouseX >= bx && this.mouseX < bx + BTN_W
                && this.mouseY >= this.btnY() && this.mouseY < this.btnY() + 16;
        UiTheme.rrect(g, bx, this.btnY(), BTN_W, 16, 4, over ? UiTheme.withAlpha(UiTheme.accent(), 0.45f)
                : UiTheme.withAlpha(UiTheme.accent(), 0.22f));
        UiTheme.textCentered(g, font, label, bx + BTN_W / 2, this.btnY() + 4, UiTheme.TEXT);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button == 1) {
            playClick();
            this.setting.set("");
            return true;
        }
        if (button != 0 || my < this.btnY() || my >= this.btnY() + 16) {
            return false;
        }
        if (mx >= this.chooseX() && mx < this.chooseX() + BTN_W) {
            playClick();
            String picked = TinyFileDialogs.tinyfd_selectFolderDialog(this.setting.name(),
                    this.setting.folder().toAbsolutePath().toString());
            if (picked != null && !picked.isBlank()) {
                this.setting.set(picked);
            }
            return true;
        }
        if (mx >= this.openX() && mx < this.openX() + BTN_W) {
            playClick();
            Util.getPlatform().openPath(this.setting.folder());
            return true;
        }
        return false;
    }
}
