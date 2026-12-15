package net.developer.chromavisuals.api.module;

/**
 * Элемент HUD, который можно перетаскивать мышью, пока открыт чат.
 * Позиция хранится в (скрытых) настройках модуля, поэтому сохраняется
 * в конфиге и в профилях.
 */
public interface HudDraggable {

    /** Подпись над рамкой в режиме перемещения. */
    String hudLabel();

    int hudX();

    int hudY();

    int hudWidth();

    int hudHeight();

    void setHudPosition(int x, int y);
}