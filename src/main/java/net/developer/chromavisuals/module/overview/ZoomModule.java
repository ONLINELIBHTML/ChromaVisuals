package net.developer.chromavisuals.module.overview;

import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

/**
 * Зум при зажатой клавише (по умолчанию C, меняется в настройках управления
 * Minecraft). Подменяет опцию FOV и возвращает её при отпускании.
 * Игра ограничивает FOV снизу 30°, поэтому и слайдер начинается с 30.
 */
public class ZoomModule extends Module {

    /** Заполняется в ChromaVisualsClient после регистрации клавиши. */
    public static KeyMapping zoomKey;

    private final NumberSetting zoomFov = register(new NumberSetting(
            "Field of View", "Field of view while zooming (lower means stronger zoom)", 30, 70, 1, 30, "°"));

    private final net.developer.chromavisuals.api.module.BooleanSetting hideHand = register(new net.developer.chromavisuals.api.module.BooleanSetting(
            "Hide Hand", "Hide your hand and held item while zooming", true));

    private Integer originalFov;
    private static boolean zooming;

    public ZoomModule() {
        super("Zoom", "Zoom in while holding C", Category.OVERVIEW, true);
        INSTANCE = this;
    }

    @Override
    public void onTick() {
        Minecraft mc = Minecraft.getInstance();

        if (zoomKey == null || mc.player == null) {
            return;
        }

        boolean wantZoom = zoomKey.isDown() && mc.screen == null;
        var fov = mc.options.fov();

        zooming = wantZoom;
        if (wantZoom) {
            if (this.originalFov == null) {
                this.originalFov = fov.get();
            }

            int target = Math.round(this.zoomFov.get());

            if (fov.get() != target) {
                fov.set(target);
            }
        } else {
            this.restore();
        }
    }

    @Override
    protected void onDisable() {
        this.restore();
    }

    @Override
    public void onClientStopping() {
        this.restore();
    }

    /** Прятать ли руку прямо сейчас (вызывается из миксина руки). */
    public static boolean hidesHand() {
        ZoomModule m = INSTANCE;
        return m != null && m.isEnabled() && zooming && m.hideHand.get();
    }

    private static ZoomModule INSTANCE;

    private void restore() {
        zooming = false;
        if (this.originalFov != null) {
            Minecraft.getInstance().options.fov().set(this.originalFov);
            this.originalFov = null;
        }
    }
}