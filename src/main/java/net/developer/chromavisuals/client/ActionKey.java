package net.developer.chromavisuals.client;

import net.developer.chromavisuals.api.module.KeybindSetting;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

import java.util.IdentityHashMap;
import java.util.Map;

/**
 * Клавиши-действия внутри модулей (например "поставить точку линейки").
 * {@link #pressed} возвращает true один раз в момент нажатия; пока открыт любой экран - false.
 */
public final class ActionKey {

    private static final Map<KeybindSetting, Boolean> HELD = new IdentityHashMap<>();

    private ActionKey() {
    }

    public static boolean pressed(KeybindSetting key) {
        Minecraft mc = Minecraft.getInstance();
        boolean down = mc.screen == null && isDown(mc, key.key());
        Boolean was = HELD.put(key, down);
        return down && (was == null || !was);
    }

    /** Зажата ли клавиша прямо сейчас (без учёта открытых экранов). */
    public static boolean isDown(Minecraft mc, int keyCode) {
        if (keyCode < 0) {
            return false;
        }
        if (keyCode == 1000) {
            return mc.options.keyAttack.isDown();
        }
        if (keyCode == 1001) {
            return mc.options.keyUse.isDown();
        }
        // 1002+ - средняя и боковые кнопки мыши (1000 + номер кнопки GLFW)
        if (keyCode >= 1002 && keyCode <= 1007) {
            return GLFW.glfwGetMouseButton(mc.getWindow().handle(), keyCode - 1000) == GLFW.GLFW_PRESS;
        }

        return GLFW.glfwGetKey(mc.getWindow().handle(), keyCode) == GLFW.GLFW_PRESS;
    }

    /** Зажат ли Alt (левый или правый). */
    public static boolean altDown(Minecraft mc) {
        return isDown(mc, GLFW.GLFW_KEY_LEFT_ALT) || isDown(mc, GLFW.GLFW_KEY_RIGHT_ALT);
    }
}
