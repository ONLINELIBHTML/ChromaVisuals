package net.developer.chromavisuals.client;

import net.developer.chromavisuals.client.ModFont;
import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.Translations;
import net.developer.chromavisuals.module.assist.HudPanels;
import net.developer.chromavisuals.api.module.HudDraggable;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.ModuleManager;
import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * Режим перемещения HUD: пока открыт чат, все включённые элементы HUD
 * получают рамку и их можно перетащить левой кнопкой мыши. Состояние
 * мыши читается напрямую через GLFW, поэтому не нужно ни миксинов, ни
 * событий экрана. Позиция сохраняется при отпускании кнопки.
 */
public final class HudEditor {

    private static final double[] CURSOR_X = new double[1];
    private static final double[] CURSOR_Y = new double[1];
    private static final int[] WINDOW_W = new int[1];
    private static final int[] WINDOW_H = new int[1];

    private static final List<HudDraggable> ELEMENTS = new ArrayList<>();

    private static HudDraggable dragging;
    private static HudDraggable hovered;
    private static int grabOffsetX;
    private static int grabOffsetY;
    private static boolean wasDown;
    private static boolean wasRightDown;
    private static HudDraggable dropTarget;
    private static boolean snappedX;
    private static boolean snappedY;

    private static final int SNAP = 4;

    private HudEditor() {
    }

    public static void render(GuiGraphicsExtractor g, Minecraft mc) {
        if (!(mc.screen instanceof ChatScreen) || !ModConfig.hudEnabled) {
            if (dragging != null) {
                dragging = null;
                ChromaVisualsClient.saveAll();
            }

            wasDown = false;
            hovered = null;
            return;
        }

        collect();

        long handle = mc.getWindow().handle();
        int screenW = mc.getWindow().getGuiScaledWidth();
        int screenH = mc.getWindow().getGuiScaledHeight();

        GLFW.glfwGetCursorPos(handle, CURSOR_X, CURSOR_Y);
        GLFW.glfwGetWindowSize(handle, WINDOW_W, WINDOW_H);

        int mouseX = (int) (CURSOR_X[0] * screenW / Math.max(1, WINDOW_W[0]));
        int mouseY = (int) (CURSOR_Y[0] * screenH / Math.max(1, WINDOW_H[0]));

        boolean down = GLFW.glfwGetMouseButton(handle, GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
        boolean rightDown = GLFW.glfwGetMouseButton(handle, GLFW.GLFW_MOUSE_BUTTON_RIGHT) == GLFW.GLFW_PRESS;

        hovered = null;
        for (int i = ELEMENTS.size() - 1; i >= 0; i--) {
            HudDraggable element = ELEMENTS.get(i);

            if (mouseX >= element.hudX() && mouseX < element.hudX() + sw(element)
                    && mouseY >= element.hudY() && mouseY < element.hudY() + sh(element)) {
                hovered = element;
                break;
            }
        }

        // Рука Custom Hand: тащится мышью, колёсико меняет дальность
        boolean handUsed = HandEditor.update(g, mouseX, mouseY, screenW, screenH, down, down && !wasDown,
                rightDown && !wasRightDown, hovered == null && dragging == null);
        if (handUsed) {
            hovered = null;
        }

        // ПКМ по строке общей панели выносит функцию в отдельную панель,
        // ПКМ по отдельной панели возвращает её в группу 1
        if (rightDown && !wasRightDown && !handUsed && dragging == null && hovered != null) {
            net.developer.chromavisuals.module.assist.AssistModule owner = HudPanels.ownerAt(hovered, mouseX, mouseY);
            if (owner != null) {
                if (HudPanels.isGroup(hovered)) {
                    int nx = hovered.hudX() + sw(hovered) + 8;
                    if (nx + 60 > screenW) {
                        nx = Math.max(0, hovered.hudX() - 90);
                    }
                    HudPanels.detach(owner, nx, Math.max(0, Math.min(screenH - 12, mouseY - 6)));
                } else {
                    HudPanels.attach(owner, 1);
                }
                ChromaVisualsClient.saveAll();
            }
        }
        wasRightDown = rightDown;

        if (down && !wasDown && !handUsed && hovered != null) {
            dragging = hovered;
            grabOffsetX = mouseX - hovered.hudX();
            grabOffsetY = mouseY - hovered.hudY();
        }

        if (dragging != null) {
            if (down) {
                int nx = mouseX - grabOffsetX;
                int ny = mouseY - grabOffsetY;

                // Примагничивание центра элемента к центровочным линиям экрана
                snappedX = Math.abs(nx + sw(dragging) / 2 - screenW / 2) <= SNAP;
                snappedY = Math.abs(ny + sh(dragging) / 2 - screenH / 2) <= SNAP;

                if (snappedX) {
                    nx = screenW / 2 - sw(dragging) / 2;
                }

                if (snappedY) {
                    ny = screenH / 2 - sh(dragging) / 2;
                }

                nx = Math.max(0, Math.min(screenW - sw(dragging), nx));
                ny = Math.max(0, Math.min(screenH - sh(dragging), ny));
                dragging.setHudPosition(nx, ny);
                dropTarget = findDropTarget(mouseX, mouseY);
            } else {
                // Отпустили отдельную панель на общую - функция переходит в эту группу
                HudDraggable target = findDropTarget(mouseX, mouseY);
                if (target != null) {
                    var owner = HudPanels.ownerAt(dragging, mouseX, mouseY);
                    if (owner != null) {
                        HudPanels.attach(owner, HudPanels.groupOf(target));
                    }
                }
                dropTarget = null;
                dragging = null;
                snappedX = false;
                snappedY = false;
                ChromaVisualsClient.saveAll();
            }
        }

        wasDown = down;

        drawGuides(g, screenW, screenH);

        Font font = mc.font;

        for (HudDraggable element : ELEMENTS) {
            int color;

            if (element == dropTarget) {
                color = 0xFF55FF88;
            } else if (element == dragging) {
                color = UiTheme.accentLight();
            } else if (element == hovered) {
                color = 0xFFFFFFFF;
            } else {
                color = UiTheme.accent();
            }

            drawFrame(g, font, element, color);
        }

        // Подсветка строки, которую вынесет ПКМ
        if (dragging == null && hovered != null && HudPanels.isGroup(hovered)) {
            var owner = HudPanels.ownerAt(hovered, mouseX, mouseY);
            int[] line = owner == null ? null : HudPanels.lineBounds(hovered, owner);
            if (line != null) {
                g.fill(hovered.hudX(), line[0], hovered.hudX() + sw(hovered), line[0] + line[1], 0x33FFFFFF);
            }
        }

        String hint = Translations.ui("HUD edit mode: drag to move, mouse wheel over an element to resize");
        ModFont.draw(g, font, hint, screenW / 2 - ModFont.width(font, hint) / 2, 24, 0xFFE8E8F4, true);
        String hint2 = Translations.ui("Right click a line: split it off. Drag a panel onto a group: merge");
        ModFont.draw(g, font, hint2, screenW / 2 - ModFont.width(font, hint2) / 2, 36, 0xFFB8B8C8, true);
    }

    private static int sw(HudDraggable e) {
        return Math.round(e.hudWidth() * e.hudScale());
    }

    private static int sh(HudDraggable e) {
        return Math.round(e.hudHeight() * e.hudScale());
    }

    /** Колёсико над элементом в режиме редактирования меняет его размер. true, если прокрутку забрали. */
    public static boolean scroll(double amount) {
        Minecraft mc = Minecraft.getInstance();
        if (!(mc.screen instanceof ChatScreen) || amount == 0) {
            return false;
        }
        if (hovered == null) {
            return HandEditor.scroll(amount);
        }
        float step = amount > 0 ? 0.1f : -0.1f;
        hovered.setHudScale(Math.round((hovered.hudScale() + step) * 10f) / 10f);
        ChromaVisualsClient.saveAll();
        return true;
    }

    /** Общая панель под курсором, на которую можно бросить отдельную панель информации. */
    private static HudDraggable findDropTarget(int mouseX, int mouseY) {
        if (dragging == null || HudPanels.isGroup(dragging) || HudPanels.ownerAt(dragging, mouseX, mouseY) == null) {
            return null;
        }
        for (int i = ELEMENTS.size() - 1; i >= 0; i--) {
            HudDraggable element = ELEMENTS.get(i);
            if (element != dragging && HudPanels.isGroup(element)
                    && mouseX >= element.hudX() && mouseX < element.hudX() + sw(element)
                    && mouseY >= element.hudY() - 4 && mouseY < element.hudY() + sh(element) + 4) {
                return element;
            }
        }
        return null;
    }

    private static void drawGuides(GuiGraphicsExtractor g, int screenW, int screenH) {
        int normal = UiTheme.withAlpha(UiTheme.accentLight(), 0.35f);
        int active = UiTheme.withAlpha(0xFFFFFFFF, 0.95f);
        int cx = screenW / 2;
        int cy = screenH / 2;

        g.fill(cx, 0, cx + 1, screenH, snappedX ? active : normal);
        g.fill(0, cy, screenW, cy + 1, snappedY ? active : normal);
    }

    private static void collect() {
        ELEMENTS.clear();
        ELEMENTS.addAll(HudPanels.draggables());

        for (Module module : ModuleManager.all()) {
            if (module.isEnabled() && module instanceof HudDraggable draggable) {
                ELEMENTS.add(draggable);
            }
        }
    }

    private static void drawFrame(GuiGraphicsExtractor g, Font font, HudDraggable element, int color) {
        int x = element.hudX() - 2;
        int y = element.hudY() - 2;
        int w = sw(element) + 4;
        int h = sh(element) + 4;

        g.fill(x, y, x + w, y + 1, color);
        g.fill(x, y + h - 1, x + w, y + h, color);
        g.fill(x, y, x + 1, y + h, color);
        g.fill(x + w - 1, y, x + w, y + h, color);

        String label = element.hudLabel();
        float scale = element.hudScale();
        if (Math.abs(scale - 1f) > 0.01f) {
            label += "  " + Math.round(scale * 100) + "%";
        }
        int labelY = y > font.lineHeight + 3 ? y - font.lineHeight - 2 : y + h + 2;

        ModFont.draw(g, font, label, x, labelY, color, true);
    }
}