package net.developer.chromavisuals.client;

import net.developer.chromavisuals.Translations;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.developer.chromavisuals.module.visuals.CustomHandModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.HumanoidArm;
import org.lwjgl.glfw.GLFW;

/**
 * Рука в режиме редактирования HUD (открыт чат): вокруг руки рамка, её можно
 * тащить мышью (сдвиг влево/вправо и вверх/вниз), колёсико меняет дальность,
 * Shift + колёсико размер, ПКМ возвращает руку на место.
 * Положение руки на экране считается той же проекцией, что и у игры.
 */
public final class HandEditor {

    private static boolean dragging;
    private static boolean hovered;
    private static float grabX;
    private static float grabY;

    private HandEditor() {
    }

    private static CustomHandModule module() {
        CustomHandModule m = CustomHandModule.INSTANCE;
        Minecraft mc = Minecraft.getInstance();
        if (m == null || !m.isEnabled() || mc.player == null || !mc.options.getCameraType().isFirstPerson()) {
            return null;
        }
        return m;
    }

    private static float side(Minecraft mc) {
        return mc.player.getMainArm() == HumanoidArm.RIGHT ? 1f : -1f;
    }

    private static double tanHalf(Minecraft mc) {
        return Math.tan(Math.toRadians(mc.options.fov().get()) / 2.0);
    }

    /** Центр руки и половина размера рамки в координатах экрана: {x, y, half}. */
    private static float[] screenBox(CustomHandModule m, int w, int h) {
        Minecraft mc = Minecraft.getInstance();
        float side = side(mc);
        float s = m.scaleSetting().get();
        double x = side * (0.56f + m.offsetX().get()) + 0.1f * side * s;
        double y = -0.52f + m.offsetY().get() + 0.32f * s;
        double depth = 0.72f + m.offsetZ().get();
        double t = tanHalf(mc);
        double aspect = w / (double) Math.max(1, h);
        float sx = (float) ((x / (depth * t * aspect) + 1) / 2 * w);
        float sy = (float) ((1 - y / (depth * t)) / 2 * h);
        float half = (float) (0.3f * s / (depth * t) * h / 2);
        return new float[]{sx, sy, half};
    }

    private static float clamp(NumberSetting setting, float v) {
        return Math.max(setting.min(), Math.min(setting.max(), v));
    }

    /**
     * Обработка мыши и рамка. free: под курсором нет элемента HUD.
     * Возвращает true, если рука забрала нажатие.
     */
    public static boolean update(GuiGraphicsExtractor g, int mouseX, int mouseY, int w, int h,
                                 boolean down, boolean pressed, boolean rightPressed, boolean free) {
        CustomHandModule m = module();
        if (m == null) {
            dragging = false;
            hovered = false;
            return false;
        }
        Minecraft mc = Minecraft.getInstance();
        float[] box = screenBox(m, w, h);
        float half = box[2];
        hovered = free && Math.abs(mouseX - box[0]) <= half && Math.abs(mouseY - box[1]) <= half;

        boolean used = false;
        if (pressed && hovered) {
            dragging = true;
            grabX = mouseX - box[0];
            grabY = mouseY - box[1];
            used = true;
        }
        if (rightPressed && hovered) {
            m.offsetX().set(0f);
            m.offsetY().set(0f);
            m.offsetZ().set(0f);
            m.scaleSetting().set(1f);
            ChromaVisualsClient.saveAll();
            used = true;
        }
        if (dragging) {
            if (down) {
                float side = side(mc);
                float s = m.scaleSetting().get();
                double depth = 0.72f + m.offsetZ().get();
                double t = tanHalf(mc);
                double aspect = w / (double) Math.max(1, h);
                double ndcX = (mouseX - grabX) / w * 2 - 1;
                double ndcY = 1 - (mouseY - grabY) / h * 2;
                double cx = ndcX * depth * t * aspect;
                double cy = ndcY * depth * t;
                m.offsetX().set(clamp(m.offsetX(), (float) (cx * side - 0.56f - 0.1f * s)));
                m.offsetY().set(clamp(m.offsetY(), (float) (cy + 0.52f - 0.32f * s)));
            } else {
                dragging = false;
                ChromaVisualsClient.saveAll();
            }
            used = true;
        }

        int color = dragging ? UiTheme.accentLight() : hovered ? 0xFFFFFFFF : UiTheme.accent();
        int x0 = Math.round(box[0] - half);
        int y0 = Math.round(box[1] - half);
        int x1 = Math.round(box[0] + half);
        int y1 = Math.min(h - 1, Math.round(box[1] + half));
        g.fill(x0, y0, x1, y0 + 1, color);
        g.fill(x0, y1 - 1, x1, y1, color);
        g.fill(x0, y0, x0 + 1, y1, color);
        g.fill(x1 - 1, y0, x1, y1, color);
        String label = "Custom Hand  " + Math.round(m.scaleSetting().get() * 100) + "%";
        ModFont.draw(g, mc.font, label, x0, Math.max(0, y0 - mc.font.lineHeight - 2), color, true);
        if (hovered || dragging) {
            String tip = Translations.ui("Drag: move. Wheel: distance. Shift + wheel: size. Right click: reset");
            int tw = ModFont.width(mc.font, tip);
            ModFont.draw(g, mc.font, tip, Math.max(2, Math.min(w - tw - 2, x0)), Math.max(0, y0 - 2 * mc.font.lineHeight - 4),
                    0xFFE8E8F4, true);
        }
        return used;
    }

    /** Колёсико над рукой: дальность, с Shift размер. true, если прокрутку забрали. */
    public static boolean scroll(double amount) {
        CustomHandModule m = module();
        if (m == null || (!hovered && !dragging) || amount == 0) {
            return false;
        }
        long handle = Minecraft.getInstance().getWindow().handle();
        boolean shift = GLFW.glfwGetKey(handle, GLFW.GLFW_KEY_LEFT_SHIFT) == GLFW.GLFW_PRESS
                || GLFW.glfwGetKey(handle, GLFW.GLFW_KEY_RIGHT_SHIFT) == GLFW.GLFW_PRESS;
        float dir = amount > 0 ? 1f : -1f;
        if (shift) {
            NumberSetting s = m.scaleSetting();
            s.set(clamp(s, Math.round((s.get() + 0.05f * dir) * 100f) / 100f));
        } else {
            NumberSetting z = m.offsetZ();
            z.set(clamp(z, Math.round((z.get() + 0.04f * dir) * 100f) / 100f));
        }
        ChromaVisualsClient.saveAll();
        return true;
    }
}
