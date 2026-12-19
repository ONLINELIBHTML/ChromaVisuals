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

    /**
     * Где элемент нарисован на самом деле. Панели прижимаются к краю, если не влезают
     * в экран (другое разрешение, увеличенный масштаб), и рамка редактора должна быть там же.
     */
    default int hudDrawX() {
        return this.hudX();
    }

    default int hudDrawY() {
        return this.hudY();
    }

    /** Ключ для сохранения масштаба. */
    default String hudId() {
        return "module:" + this.hudLabel();
    }

    /** Масштаб элемента, меняется колёсиком мыши в режиме редактирования HUD. */
    default float hudScale() {
        return net.developer.chromavisuals.config.HudLayout.scale(this.hudId());
    }

    default void setHudScale(float scale) {
        net.developer.chromavisuals.config.HudLayout.setScale(this.hudId(), scale);
    }
}