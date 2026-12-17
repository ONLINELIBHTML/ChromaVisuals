package net.developer.chromavisuals.module.assist;

import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ModeSetting;
import net.developer.chromavisuals.api.module.Module;

import java.util.List;

/**
 * Базовый класс информационных модулей (строки текста в общей панели).
 * Категория может быть любой - панель собирает строки со всех включённых
 * AssistModule независимо от вкладки, в которой они лежат.
 */
public abstract class AssistModule extends Module {

    public static final String[] PANELS = {"Standalone", "Group 1", "Group 2", "Group 3", "Group 4"};

    /** В какой панели показывается функция: отдельно или в общей группе-столбике. */
    public final ModeSetting panel = register(new ModeSetting(
            "Panel", "Standalone: own panel. Group 1-4: shared column with others",
            PANELS, 1));

    /**
     * Строка с иконкой: ICON + id спрайта + ICON_END + текст. Панель рисует спрайт слева от текста.
     */
    public static final char ICON = '\u0001';
    public static final char ICON_END = '\u0002';

    /** Строка с иконкой предмета: ITEM + id предмета + ICON_END + текст. */
    public static final char ITEM = '\u0003';

    public static String withItem(net.minecraft.world.item.Item item, String text) {
        return ITEM + net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item).toString() + ICON_END + text;
    }

    public static String withIcon(net.minecraft.resources.Identifier sprite, String text) {
        return ICON + sprite.toString() + ICON_END + text;
    }

    protected AssistModule(String name, String description, boolean defaultEnabled) {
        this(name, description, Category.ASSIST, defaultEnabled);
    }

    protected AssistModule(String name, String description, Category category, boolean defaultEnabled) {
        super(name, description, category, defaultEnabled);
    }

    /** 0 - отдельная панель, 1...4 - номер общей группы. */
    public final int group() {
        return this.panel.index();
    }

    /** Одна строка текста. null - нечего показывать. */
    public String line() {
        return null;
    }

    /** Добавляет строки модуля в панель. Модули с несколькими строками переопределяют этот метод. */
    public void collectLines(List<String> out) {
        String text = this.line();

        if (text != null && !text.isEmpty()) {
            out.add(text);
        }
    }

    /** Цвет строк модуля в панели. */
    public int color() {
        // Современные стили: значение белое, метка приглушённая; Classic - прежний сиреневый
        return net.developer.chromavisuals.ModConfig.hudStyle == 2 ? 0xFFD8B4FE : 0xFFF4F5FA;
    }
}