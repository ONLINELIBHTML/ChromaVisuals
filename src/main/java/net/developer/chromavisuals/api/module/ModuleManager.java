package net.developer.chromavisuals.api.module;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import net.developer.chromavisuals.client.ChromaEngine;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Центральный реестр модулей. Единственная точка, где хранится список
 * функций - GUI, конфиг, keybind-система и HUD берут данные отсюда.
 */
public final class ModuleManager {

    private static final List<Module> MODULES = new ArrayList<>();

    private ModuleManager() {
    }

    public static void register(Module module) {
        MODULES.add(module);
    }

    public static List<Module> all() {
        return Collections.unmodifiableList(MODULES);
    }

    public static List<Module> byCategory(Category category) {
        List<Module> result = new ArrayList<>();

        for (Module module : MODULES) {
            if (!module.isHidden() && module.menuGroup() == null && module.category() == category) {
                result.add(module);
            }
        }

        return result;
    }

    /** Функции вкладки: её собственные и её разделов (например, Info + Player/Entities/Blocks/Items). */
    public static List<Module> byTab(Category tab) {
        List<Module> result = new ArrayList<>();

        for (Module module : MODULES) {
            if (!module.isHidden() && module.menuGroup() == null && module.category().tab() == tab) {
                result.add(module);
            }
        }

        return result;
    }

    /** Все включённые (не скрытые) функции. */
    public static List<Module> enabled() {
        List<Module> result = new ArrayList<>();

        for (Module module : MODULES) {
            if (!module.isHidden() && module.menuGroup() == null && module.isEnabled()) {
                result.add(module);
            }
        }

        return result;
    }

    /** Поиск по имени и описанию, регистронезависимый, используется строкой поиска в меню. */
    public static List<Module> search(String query) {
        String q = query.toLowerCase(Locale.ROOT).trim();

        if (q.isEmpty()) {
            return all();
        }

        List<Module> result = new ArrayList<>();

        for (Module module : MODULES) {
            if (!module.isHidden() && (module.name().toLowerCase(Locale.ROOT).contains(q)
                    || module.description().toLowerCase(Locale.ROOT).contains(q))) {
                // часть группы находится через свою группу
                Module shown = module.menuGroup() != null ? module.menuGroup() : module;
                if (!result.contains(shown)) {
                    result.add(shown);
                }
            }
        }

        return result;
    }

    /** Совпадение по настройке: функция и её настройка, у которой название или описание содержит запрос. */
    public record SettingMatch(Module module, Setting setting) {
    }

    /** Поиск по настройкам всех функций (название и описание настройки на текущем языке). */
    public static List<SettingMatch> searchSettings(String query) {
        String q = query.toLowerCase(Locale.ROOT).trim();
        List<SettingMatch> result = new ArrayList<>();
        if (q.length() < 2) {
            return result;
        }
        for (Module module : MODULES) {
            if (module.isHidden()) {
                continue;
            }
            for (Setting setting : module.settings()) {
                if (!setting.isVisible()) {
                    continue;
                }
                String desc = setting.description() == null ? "" : setting.description();
                if (setting.name().toLowerCase(Locale.ROOT).contains(q) || desc.toLowerCase(Locale.ROOT).contains(q)) {
                    result.add(new SettingMatch(module, setting));
                }
            }
        }
        return result;
    }

    /** Переключатели групп следуют за своими частями. */
    public static void syncGroups() {
        for (Module module : MODULES) {
            if (module instanceof ModuleGroup g) {
                g.sync();
            }
        }
    }

    public static void tickAll() {
        syncGroups();
        for (Module module : MODULES) {
            if (module.isEnabled()) {
                long start = ChromaEngine.meter.running() ? System.nanoTime() : 0;
                module.onTick();
                ChromaEngine.record(module,start);
            }
        }
    }

    public static void renderHudAll(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
        for (Module module : MODULES) {
            if (module.isEnabled()) {
                // свой слой на каждую функцию: так игра быстрее раскладывает элементы HUD
                graphics.nextStratum();
                float scale = module instanceof HudDraggable d ? d.hudScale() : 1f;
                if (scale != 1f) {
                    // масштаб из режима редактирования HUD: увеличиваем от левого верхнего угла элемента
                    HudDraggable d = (HudDraggable) module;
                    int hx = d.hudX();
                    int hy = d.hudY();
                    var pose = graphics.pose();
                    pose.pushMatrix();
                    pose.translate(hx, hy);
                    pose.scale(scale, scale);
                    pose.translate(-hx, -hy);
                    module.renderHud(graphics, deltaTracker);
                    pose.popMatrix();
                } else {
                    module.renderHud(graphics, deltaTracker);
                }
            }
        }
    }

    /** Вызывается при закрытии клиента: модули возвращают изменённые настройки игры. */
    public static void shutdownAll() {
        for (Module module : MODULES) {
            module.onClientStopping();
        }
    }
}