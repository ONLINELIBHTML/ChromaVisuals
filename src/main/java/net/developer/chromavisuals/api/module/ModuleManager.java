package net.developer.chromavisuals.api.module;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import net.developer.chromavisuals.client.ChromaEngine;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Locale;

/**
 * Центральный реестр модулей. Единственная точка, где хранится список
 * функций - GUI, конфиг, keybind-система и HUD берут данные отсюда.
 */
public final class ModuleManager {

    private static final List<Module> MODULES = new ArrayList<>();
    private static final long RETRY_NANOS = 1_000_000_000L, LOG_NANOS = 30_000_000_000L;
    private static final Map<Module, Fault> HUD_FAULTS = new IdentityHashMap<>();
    private static final Map<Module, Fault> TICK_FAULTS = new IdentityHashMap<>();
    private static final class Fault {
        long retryAt;
        long lastWarn;
        boolean warned;
    }

    private static boolean paused(Map<Module, Fault> faults, Module module, long now) {
        Fault state = faults.get(module);
        return state != null && state.retryAt != 0 && now - state.retryAt < 0;
    }

    private static void recovered(Map<Module, Fault> faults, Module module) {
        Fault state = faults.get(module);
        if (state != null) state.retryAt = 0;
    }

    private static void failed(Map<Module, Fault> faults, Module module, long now, String pass, RuntimeException failure) {
        Fault state = faults.computeIfAbsent(module, ignored -> new Fault());
        state.retryAt = now + RETRY_NANOS;
        if (!state.warned || now - state.lastWarn >= LOG_NANOS) {
            state.warned = true;
            state.lastWarn = now;
            System.err.println("[ChromaVisuals] " + pass + " failed in " + module.name() + "; retry in 1 s");
            failure.printStackTrace(System.err);
        }
    }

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
        long now = System.nanoTime();
        for (Module module : MODULES) {
            if (!module.isEnabled() || paused(TICK_FAULTS, module, now)) continue;
            long start = ChromaEngine.meter.running() ? System.nanoTime() : 0;
            try {
                module.onTick();
                recovered(TICK_FAULTS, module);
            } catch (RuntimeException failure) {
                failed(TICK_FAULTS, module, now, "Tick", failure);
            } finally {
                ChromaEngine.record(module, start);
            }
        }
    }

    public static void renderHudAll(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
        long now = System.nanoTime();
        for (Module module : MODULES) {
            if (!module.isEnabled() || paused(HUD_FAULTS, module, now)) continue;
            try {
                graphics.nextStratum();
                float scale = module instanceof HudDraggable d ? d.hudScale() : 1f;
                if (Float.isFinite(scale) && scale > 0f && scale != 1f && module instanceof HudDraggable d) {
                    // The editor's frame follows the actual edge-clamped draw position.
                    int hx = d.hudDrawX(), hy = d.hudDrawY();
                    var pose = graphics.pose();
                    pose.pushMatrix();
                    try {
                        pose.translate(hx, hy);
                        pose.scale(scale, scale);
                        pose.translate(-hx, -hy);
                        module.renderHud(graphics, deltaTracker);
                    } finally {
                        pose.popMatrix();
                    }
                } else {
                    module.renderHud(graphics, deltaTracker);
                }
                recovered(HUD_FAULTS, module);
            } catch (RuntimeException failure) {
                failed(HUD_FAULTS, module, now, "HUD", failure);
            }
        }
    }

    /** Вызывается при закрытии клиента: модули возвращают изменённые настройки игры. */
    public static void shutdownAll() {
        for (Module module : MODULES) {
            try {
                module.onClientStopping();
            } catch (RuntimeException failure) {
                System.err.println("[ChromaVisuals] Shutdown cleanup failed in " + module.name() + ": " + failure);
            }
        }
        HUD_FAULTS.clear();
        TICK_FAULTS.clear();
    }
}