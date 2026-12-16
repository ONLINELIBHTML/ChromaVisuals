package net.developer.chromavisuals.client;

import net.developer.chromavisuals.api.module.KeybindSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.ModuleManager;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

import java.util.HashSet;
import java.util.Set;

/**
 * Отдельные KeyMapping под каждый модуль регистрировать нельзя - Minecraft
 * не позволяет добавлять KeyMapping после старта игры, а keybind модуля
 * меняется в рантайме через GUI. Поэтому опрашиваем сырое состояние клавиши
 * GLFW каждый клиентский тик. Debounce через Set - зажатая клавиша
 * срабатывает один раз.
 */
public final class KeybindManager {

    private static final Set<Module> HELD = new HashSet<>();

    private KeybindManager() {
    }

    public static void tick() {
        Minecraft mc = Minecraft.getInstance();

        // Пока открыт любой GUI (в т.ч. меню и ввод в поиск) keybind'ы не срабатывают.
        if (mc.screen != null) {
            // Модули в режиме "удержание" не должны залипать включёнными, если открылся GUI
            for (Module held : HELD) {
                if (held.holdToActivate()) {
                    held.setEnabled(false);
                }
            }

            HELD.clear();
            return;
        }

        long handle = mc.getWindow().handle();

        for (Module module : ModuleManager.all()) {
            KeybindSetting keybind = module.keybind();

            if (!keybind.isBound()) {
                continue;
            }

            boolean down = isDown(mc, handle, keybind.key());

            if (down && !HELD.contains(module)) {
                HELD.add(module);

                if (module.holdToActivate()) {
                    module.setEnabled(true);
                } else {
                    module.toggle();
                }
            } else if (!down && HELD.remove(module) && module.holdToActivate()) {
                module.setEnabled(false);
            }
        }
    }

    private static boolean isDown(Minecraft mc, long handle, int keyCode) {
        if (keyCode < 0) {
            return false;
        }

        // Кнопки мыши кодируются как 1000 (ЛКМ) и 1001 (ПКМ).
        if (keyCode == 1000) {
            return mc.options.keyAttack.isDown();
        }

        if (keyCode == 1001) {
            return mc.options.keyUse.isDown();
        }

        // 1002+ - средняя и боковые кнопки мыши (1000 + номер кнопки GLFW)
        if (keyCode >= 1002 && keyCode <= 1007) {
            return GLFW.glfwGetMouseButton(handle, keyCode - 1000) == GLFW.GLFW_PRESS;
        }

        return GLFW.glfwGetKey(handle, keyCode) == GLFW.GLFW_PRESS;
    }
}