package net.developer.chromavisuals.module.overview;

import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

/**
 * Зум при зажатой клавише (по умолчанию C, меняется в настройках управления Minecraft).
 * Делит угол обзора камеры (миксин на Camera.calculateFov), поэтому настройка FOV игры
 * не трогается и приближение может быть сильнее, чем позволяет игра. Колёсико мыши во
 * время зума меняет силу приближения.
 */
public class ZoomModule extends Module {

    /** Заполняется в ChromaVisualsClient после регистрации клавиши. */
    public static KeyMapping zoomKey;

    private final NumberSetting zoom = register(new NumberSetting(
            "Zoom", "How strong the zoom is when you press the key (times closer)", 1.5f, 50, 0.5f, 4, "x"));
    private final BooleanSetting scroll = register(new BooleanSetting(
            "Scroll To Zoom", "Mouse wheel changes the zoom while the key is held", true));
    private final BooleanSetting remember = register(new BooleanSetting(
            "Remember Scroll", "Keep the zoom you scrolled to for next time instead of going back to the Zoom setting", false));
    private final BooleanSetting smooth = register(new BooleanSetting(
            "Smooth", "Zoom in and out smoothly", true));
    private final BooleanSetting hideHand = register(new BooleanSetting(
            "Hide Hand", "Hide your hand and held item while zooming", true));
    private final BooleanSetting slowMouse = register(new BooleanSetting(
            "Lower Sensitivity", "The closer the zoom, the slower the mouse turns, so far away targets do not jump around", true));
    private final NumberSetting sensitivity = register(new NumberSetting(
            "Zoom Sensitivity", "Mouse speed while zoomed. Less than 100% makes aiming at far targets calmer", 10, 200, 5, 100, "%"));
    private final BooleanSetting cinematic = register(new BooleanSetting(
            "Cinematic Camera", "Smooth, floaty mouse while zoomed, like the game's cinematic camera", false));

    private static ZoomModule INSTANCE;
    private static boolean zooming;

    /** Сила зума с учётом колёсика (пока клавиша зажата). */
    private float level = -1f;
    /** Текущий множитель (плавно идёт к цели). */
    private float current = 1f;
    private long lastFrame;

    public ZoomModule() {
        super("Zoom", "Zoom in while holding C", Category.OVERVIEW, false);
        INSTANCE = this;
    }

    @Override
    public void onTick() {
        Minecraft mc = Minecraft.getInstance();
        boolean want = zoomKey != null && mc.player != null && zoomKey.isDown() && mc.screen == null;
        if (want && !zooming && (this.level < 0 || !this.remember.get())) {
            this.level = this.zoom.get();
        }
        zooming = want;
        boolean smoothCam = want && this.cinematic.get();
        if (smoothCam != this.cinematicOn) {
            // включаем плавную камеру игры только на время зума и потом возвращаем как было
            if (smoothCam) {
                this.savedSmooth = mc.options.smoothCamera;
                mc.options.smoothCamera = true;
            } else {
                mc.options.smoothCamera = this.savedSmooth;
            }
            this.cinematicOn = smoothCam;
        }
    }

    private boolean cinematicOn;
    private boolean savedSmooth;

    @Override
    protected void onDisable() {
        zooming = false;
        this.current = 1f;
        if (this.cinematicOn) {
            Minecraft.getInstance().options.smoothCamera = this.savedSmooth;
            this.cinematicOn = false;
        }
    }

    /** Во сколько раз замедлить мышь сейчас (1 - без зума). Вызывается из миксина мыши. */
    public static double mouseFactor() {
        ZoomModule m = INSTANCE;
        if (m == null || !m.isEnabled() || m.current <= 1.0001f) {
            return 1.0;
        }
        // пока зум плавно уходит, чувствительность так же плавно возвращается
        float blend = Math.min(1f, (m.current - 1f) / Math.max(0.001f, Math.max(1f, (m.level < 0 ? m.zoom.get() : m.level)) - 1f));
        double factor = m.slowMouse.get() ? 1.0 / m.current : 1.0;
        double custom = factor * m.sensitivity.get() / 100.0;
        return 1.0 + (custom - 1.0) * (zooming ? 1f : blend);
    }

    /** Колёсико во время зума: true, если прокрутку забрали. */
    public static boolean onScroll(double amount) {
        ZoomModule m = INSTANCE;
        if (m == null || !m.isEnabled() || !zooming || !m.scroll.get() || amount == 0) {
            return false;
        }
        float lvl = m.level < 0 ? m.zoom.get() : m.level;
        lvl *= amount > 0 ? 1.25f : 0.8f;
        m.level = Math.max(1.1f, Math.min(50f, lvl));
        if (m.remember.get()) {
            m.zoom.set(Math.round(m.level * 2f) / 2f);
        }
        return true;
    }

    /** Угол обзора камеры с учётом зума (вызывается каждый кадр из миксина камеры). */
    public static float modifyFov(float fov) {
        ZoomModule m = INSTANCE;
        if (m == null) {
            return fov;
        }
        float target = m.isEnabled() && zooming ? Math.max(1f, m.level < 0 ? m.zoom.get() : m.level) : 1f;
        long now = System.nanoTime();
        float dt = m.lastFrame == 0 ? 0.016f : Math.min(0.1f, (now - m.lastFrame) / 1.0e9f);
        m.lastFrame = now;
        if (m.smooth.get()) {
            float k = 1f - (float) Math.exp(-dt * 14f);
            m.current += (target - m.current) * k;
            if (Math.abs(m.current - target) < 0.002f) {
                m.current = target;
            }
        } else {
            m.current = target;
        }
        return m.current <= 1.0001f ? fov : fov / m.current;
    }

    /** Прятать ли руку прямо сейчас (вызывается из миксина руки). */
    public static boolean hidesHand() {
        ZoomModule m = INSTANCE;
        return m != null && m.isEnabled() && zooming && m.hideHand.get();
    }
}
