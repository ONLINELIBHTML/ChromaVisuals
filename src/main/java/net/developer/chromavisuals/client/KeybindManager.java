package net.developer.chromavisuals.client;

import net.developer.chromavisuals.api.module.KeybindSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.ModuleManager;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

import java.util.HashSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * Отдельные KeyMapping под каждый модуль регистрировать нельзя - Minecraft
 * не позволяет добавлять KeyMapping после старта игры, а keybind модуля
 * меняется в рантайме через GUI. Поэтому опрашиваем сырое состояние клавиши
 * GLFW каждый клиентский тик. Debounce через Set - зажатая клавиша
 * срабатывает один раз.
 */
public final class KeybindManager {

    private static final Map<Module, Integer> HELD = new HashMap<>();
    /** Клавиши, нажатые с прошлого тика (даже если уже отпущены). */
    private static final Set<Integer> PRESSED = new HashSet<>();

    public static void pressed(int key) {
        if (KeybindSetting.isSupported(key) && key != KeybindSetting.NONE) PRESSED.add(key);
    }

    private KeybindManager() {
    }

    /** Release activation modes on disconnect, GUI entry or loss of focus. */
    public static void clear() {
        if (!HELD.isEmpty()) {
            var heldKeys = java.util.List.copyOf(HELD.keySet());
            HELD.clear();
            for (Module held : heldKeys) {
                try {
                    if (held.hasActivationKey()) held.onActivationKey(false);
                } catch (RuntimeException e) {
                    System.err.println("[ChromaVisuals] Could not release activation key: " + held.name() + ": " + e);
                }
            }
        }
        PRESSED.clear();
    }

    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null || !mc.isWindowActive()) {
            clear();
            return;
        }
        long handle = mc.getWindow().handle();

        for (Module module : ModuleManager.all()) {
            KeybindSetting keybind = module.keybind();
            int key = keybind.key();
            Integer heldKey = HELD.get(module);
            // The user can clear/rebind a held activation key from a profile or GUI.
            if (heldKey != null && heldKey != key) {
                HELD.remove(module);
                if (module.hasActivationKey()) module.onActivationKey(false);
                heldKey = null;
            }
            if (!keybind.isBound() || !KeybindSetting.isSupported(key)) continue;

            boolean tapped = PRESSED.contains(key);
            boolean down = tapped || isDown(mc, handle, key);

            if (module.hasActivationKey()) {
                if (!module.isEnabled()) {
                    if (HELD.remove(module) != null) module.onActivationKey(false);
                    continue;
                }
                if (down && heldKey == null) {
                    HELD.put(module, key);
                    module.onActivationKey(true);
                } else if (!down && HELD.remove(module) != null) {
                    module.onActivationKey(false);
                }
                continue;
            }
            if (down && heldKey == null) {
                HELD.put(module, key);
                module.toggle();
            } else if (!down) {
                HELD.remove(module);
            }
            if (tapped && !isDown(mc, handle, key)) HELD.remove(module);
        }
        PRESSED.clear();
    }

    private static boolean isDown(Minecraft mc, long handle, int keyCode) {
        if (keyCode < 0 || !KeybindSetting.isSupported(keyCode)) {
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