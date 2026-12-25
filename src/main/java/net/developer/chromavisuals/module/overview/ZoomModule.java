package net.developer.chromavisuals.module.overview;

import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.KeybindSetting;
import net.developer.chromavisuals.api.module.ModeSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.client.ActionKey;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;

/**
 * Зум по клавише (по умолчанию C, меняется в настройках управления Minecraft).
 *
 * Как устроено: у зума есть "ход" от 0 до 1, который идёт вперёд за время приближения и
 * назад за время отдаления, а выбранная кривая превращает ход в плавное движение. Сила
 * приближения считается в логарифмах: шаг от 2x к 4x ощущается так же, как от 4x к 8x,
 * поэтому и анимация, и прокрутка колёсиком выглядят ровно на любой силе.
 *
 * Отдельная клавиша дальнего зума медленно наезжает очень далеко: для красивых кадров.
 * Угол обзора меняется миксином на Camera.calculateFov, настройка FOV игры не трогается.
 */
public class ZoomModule extends Module {

    /** Заполняется в ChromaVisualsClient после регистрации клавиши. */
    public static KeyMapping zoomKey;

    private static final String[] CURVES = {"Instant", "Linear", "Sine", "Quad", "Cubic", "Expo"};

    private final NumberSetting zoom = register(new NumberSetting(
            "Zoom", "How strong the zoom is when you press the key (times closer)", 1.5f, 50, 0.5f, 4, "x"));
    private final ModeSetting keyMode = register(new ModeSetting(
            "Key Mode", "Hold: zoom while the key is held. Toggle: press once to zoom in, again to zoom out",
            new String[]{"Hold", "Toggle"}, 0));
    private final ModeSetting inCurve = register(new ModeSetting(
            "Zoom In Curve", "How the zoom in moves. Instant: no animation. Linear: even speed. Sine, Quad, Cubic, Expo: start fast and land softly, each one softer than the last",
            CURVES, 4));
    private final NumberSetting inTime = register(new NumberSetting(
            "Zoom In Time", "How long zooming in takes", 0.05f, 2f, 0.05f, 0.35f, " s"));
    private final ModeSetting outCurve = register(new ModeSetting(
            "Zoom Out Curve", "How the zoom out moves, same choices as for zooming in", CURVES, 2));
    private final NumberSetting outTime = register(new NumberSetting(
            "Zoom Out Time", "How long zooming back out takes", 0.05f, 2f, 0.05f, 0.25f, " s"));

    private final BooleanSetting scroll = register(new BooleanSetting(
            "Scroll To Zoom", "Mouse wheel changes the zoom while zoomed in", true));
    private final NumberSetting scrollStep = register(new NumberSetting(
            "Scroll Step", "How much one wheel click zooms in or out", 5, 60, 5, 25, "%"));
    private final BooleanSetting smoothScroll = register(new BooleanSetting(
            "Smooth Scroll", "Wheel zoom glides to the new level instead of jumping", true));
    private final BooleanSetting remember = register(new BooleanSetting(
            "Remember Scroll", "Keep the zoom you scrolled to for next time instead of going back to the Zoom setting", false));
    private final BooleanSetting showLevel = register(new BooleanSetting(
            "Show Level", "Briefly show the zoom level under the crosshair when you scroll", true));

    private final BooleanSetting slowMouse = register(new BooleanSetting(
            "Lower Sensitivity", "The closer the zoom, the slower the mouse turns, so far away targets do not jump around", true));
    private final NumberSetting sensitivity = register(new NumberSetting(
            "Zoom Sensitivity", "Mouse speed while zoomed. Less than 100% makes aiming at far targets calmer", 10, 200, 5, 100, "%"));
    private final BooleanSetting cinematic = register(new BooleanSetting(
            "Cinematic Camera", "Smooth, floaty mouse while zoomed, like the game's cinematic camera", false));

    private final BooleanSetting hideHand = register(new BooleanSetting(
            "Hide Hand", "Hide your hand and held item while zooming", true));
    private final BooleanSetting hideHud = register(new BooleanSetting(
            "Hide HUD", "Hide the whole interface while zoomed, like F1", false));
    private final ModeSetting overlay = register(new ModeSetting(
            "Overlay", "Picture around the zoom. Dark Edges: soft dark edges of the screen. Spyglass: round view like looking through a spyglass",
            new String[]{"Off", "Dark Edges", "Spyglass"}, 0));
    private final NumberSetting overlayStrength = register(new NumberSetting(
            "Overlay Strength", "How dark the overlay is", 10, 100, 5, 60, "%"));
    private final BooleanSetting sounds = register(new BooleanSetting(
            "Spyglass Sounds", "Play the spyglass sound when zooming in and out", false));

    private final KeybindSetting farKey = register(new KeybindSetting("Far Zoom Key", KeybindSetting.NONE));
    private final NumberSetting farZoom = register(new NumberSetting(
            "Far Zoom", "How far the far zoom goes (times closer)", 5, 100, 1, 30, "x"));
    private final NumberSetting farTime = register(new NumberSetting(
            "Far Zoom Time", "The far zoom slides in slowly over this time, nice for screenshots and videos", 0.5f, 10f, 0.5f, 3f, " s"));
    private final BooleanSetting farHideHud = register(new BooleanSetting(
            "Far Zoom Hides HUD", "Hide the interface during the far zoom for a clean shot", true));

    private static ZoomModule INSTANCE;

    /** Зажат или включён ли обычный зум. */
    private boolean normalOn;
    /** Включён ли дальний зум. */
    private boolean farOn;
    private boolean farWasDown;

    /** Сила с учётом колёсика (пока зум активен), -1 - ещё не выбрана. */
    private float level = -1f;
    /** Ход зума 0..1 и направление, в котором он сейчас идёт. */
    private float progress;
    private boolean goingIn;
    /** Логарифм силы, к которой идёт приближение (плавно догоняет цель при прокрутке). */
    private double lnShown;
    /** Что сейчас на экране: во сколько раз приближено и насколько зум "включён" (0..1). */
    private float current = 1f;
    private float amount;
    private long lastFrame;
    /** Когда последний раз крутили колёсико (для подписи силы). */
    private long scrolledAt;

    private static boolean cinematicOn, directorOn, savedSmooth;
    private boolean hudHidden;
    private boolean soundIn;

    public ZoomModule() {
        super("Zoom", "Zoom in while holding C, with smooth curves, wheel zoom and a far zoom for screenshots",
                Category.OVERVIEW, false);
        INSTANCE = this;
    }

    private boolean active() {
        return this.normalOn || this.farOn;
    }

    private float targetLevel() {
        if (this.farOn) {
            return this.farZoom.get();
        }
        return Math.max(1f, this.level < 0 ? this.zoom.get() : this.level);
    }

    @Override
    public void onTick() {
        Minecraft mc = Minecraft.getInstance();
        boolean canZoom = mc.player != null && mc.screen == null;
        boolean was = this.active();

        boolean down = zoomKey != null && zoomKey.isDown();
        // нажатия считает сама игра, поэтому даже очень короткое нажатие не теряется между тиками
        int clicks = 0;
        while (zoomKey != null && zoomKey.consumeClick()) {
            clicks++;
        }
        if (this.keyMode.index() == 1) {
            if (clicks % 2 == 1 && canZoom) {
                this.normalOn = !this.normalOn;
            }
        } else {
            this.normalOn = down;
        }

        boolean farDown = this.farKey.isBound() && ActionKey.isDown(mc, this.farKey.key());
        if (this.keyMode.index() == 1) {
            if (farDown && !this.farWasDown && canZoom) {
                this.farOn = !this.farOn;
            }
        } else {
            this.farOn = farDown;
        }
        this.farWasDown = farDown;

        if (!canZoom) {
            this.normalOn = false;
            this.farOn = false;
        }

        boolean now = this.active();
        if (now && !was && (this.level < 0 || !this.remember.get())) {
            this.level = this.zoom.get();
        }
        if (now != was) {
            this.playSound(mc, now);
        }

        // плавная камера игры только на время зума, потом возвращаем как было
        this.setCinematic(mc, now && this.cinematic.get());
        // интерфейс прячем так же, как F1, и возвращаем, если игрок сам не нажал F1 за это время
        boolean wantHide = now && (this.hideHud.get() || (this.farOn && this.farHideHud.get()));
        if (wantHide && !this.hudHidden) {
            if (!mc.options.hideGui) {
                mc.options.hideGui = true;
                this.hudHidden = true;
            }
        } else if (!wantHide && this.hudHidden) {
            mc.options.hideGui = false;
            this.hudHidden = false;
        }
    }

    private void playSound(Minecraft mc, boolean in) {
        if (!this.sounds.get() || in == this.soundIn) {
            return;
        }
        this.soundIn = in;
        mc.getSoundManager().play(SimpleSoundInstance.forUI(in ? SoundEvents.SPYGLASS_USE : SoundEvents.SPYGLASS_STOP_USING, 1f, 1f));
    }

    public static void director(boolean active) {
        updateSmoothing(Minecraft.getInstance(),cinematicOn,active);
    }

    private void setCinematic(Minecraft mc,boolean active) {
        updateSmoothing(mc,active,directorOn);
    }

    private static void updateSmoothing(Minecraft mc,boolean zoom,boolean director) {
        boolean before=cinematicOn || directorOn;
        cinematicOn=zoom;
        directorOn=director;
        if (before==(zoom || director)) return;
        if (!before) {
            savedSmooth=mc.options.smoothCamera;
            mc.options.smoothCamera=true;
        } else mc.options.smoothCamera=savedSmooth;
    }

    public static void leaveWorld() {
        ZoomModule m = INSTANCE;
        if (m != null) m.onDisable();
        updateSmoothing(Minecraft.getInstance(),false,false);
    }

    @Override
    protected void onDisable() {
        Minecraft mc = Minecraft.getInstance();
        this.normalOn = false;
        this.farOn = false;
        this.progress = 0f;
        this.farWasDown = false;
        this.goingIn = false;
        this.lastFrame = 0;
        this.scrolledAt = 0;
        this.lnShown = 0;
        this.current = 1f;
        this.amount = 0f;
        this.soundIn = false;
        this.setCinematic(mc, false);
        if (this.hudHidden) {
            mc.options.hideGui = false;
            this.hudHidden = false;
        }
    }

    @Override
    public void onClientStopping() {
        this.onDisable();
    }

    // ------------------------------------------------------------------ кривые

    /** Кривая хода: 0..1 в 0..1. Все, кроме Linear, быстро стартуют и мягко садятся. */
    private static float curve(int type, float t) {
        t = Math.max(0f, Math.min(1f, t));
        float u = 1f - t;
        return switch (type) {
            case 0 -> t >= 1f ? 1f : (t <= 0f ? 0f : (t > 0.5f ? 1f : 0f));
            case 1 -> t;
            case 2 -> (float) Math.sin(t * Math.PI / 2);
            case 3 -> 1f - u * u;
            case 4 -> 1f - u * u * u;
            default -> t >= 1f ? 1f : 1f - (float) Math.pow(2, -10 * t);
        };
    }

    /**
     * Насколько зум "включён" при данном ходе. Приближение идёт по своей кривой вперёд,
     * отдаление по своей кривой назад, так что и там, и там движение садится мягко.
     */
    private float shape(boolean in, float p) {
        return in ? curve(this.inCurve.index(), p) : 1f - curve(this.outCurve.index(), 1f - p);
    }

    /** Ход, при котором новая кривая даёт то же значение, что видно сейчас: без рывка при смене направления. */
    private float matchProgress(boolean in, float value) {
        float lo = 0f;
        float hi = 1f;
        for (int i = 0; i < 24; i++) {
            float mid = (lo + hi) / 2f;
            if (this.shape(in, mid) < value) {
                lo = mid;
            } else {
                hi = mid;
            }
        }
        return (lo + hi) / 2f;
    }

    /** Угол обзора камеры с учётом зума (вызывается каждый кадр из миксина камеры). */
    public static float modifyFov(float fov) {
        ZoomModule m = INSTANCE;
        if (m == null) {
            return fov;
        }
        m.frame();
        return m.current <= 1.0001f ? fov : fov / m.current;
    }

    private void frame() {
        long now = System.nanoTime();
        float dt = this.lastFrame == 0 ? 0.016f : Math.min(0.1f, (now - this.lastFrame) / 1.0e9f);
        this.lastFrame = now;

        boolean on = this.isEnabled() && this.active();
        if (on != this.goingIn) {
            // сменили направление на полпути: продолжаем с той же точки
            this.progress = this.matchProgress(on, this.amount);
            this.goingIn = on;
        }
        double lnTarget = Math.log(this.targetLevel());
        if (on && this.amount <= 0.0001f) {
            this.lnShown = lnTarget;
        }

        int type = on ? this.inCurve.index() : this.outCurve.index();
        float time = on ? (this.farOn ? this.farTime.get() : this.inTime.get()) : this.outTime.get();
        if (this.farOn && on) {
            type = 2;
        }
        if (type == 0) {
            this.progress = on ? 1f : 0f;
        } else {
            float step = dt / Math.max(0.01f, time);
            this.progress = on ? Math.min(1f, this.progress + step) : Math.max(0f, this.progress - step);
        }

        if (on) {
            // колёсико и переход к дальнему зуму догоняются плавно
            float speed = this.farOn ? 1.6f : 12f;
            if (this.smoothScroll.get() || this.farOn) {
                double k = 1.0 - Math.exp(-dt * speed);
                this.lnShown += (lnTarget - this.lnShown) * k;
            } else {
                this.lnShown = lnTarget;
            }
        }

        this.amount = this.shape(on, this.progress);
        this.current = (float) Math.exp(this.lnShown * this.amount);
        if (!on && this.progress <= 0f) {
            this.amount = 0f;
            this.current = 1f;
        }
    }

    // ------------------------------------------------------------------ мышь, колёсико, рука

    /** Во сколько раз замедлить мышь сейчас (1 - без зума). Вызывается из миксина мыши. */
    public static double mouseFactor() {
        ZoomModule m = INSTANCE;
        if (m == null || !m.isEnabled() || m.current <= 1.0001f) {
            return 1.0;
        }
        double factor = m.slowMouse.get() ? 1.0 / m.current : 1.0;
        // своя чувствительность включается вместе с зумом и так же плавно уходит
        return factor * (1.0 + (m.sensitivity.get() / 100.0 - 1.0) * m.amount);
    }

    /** Колёсико во время зума: true, если прокрутку забрали. */
    public static boolean onScroll(double wheel) {
        ZoomModule m = INSTANCE;
        if (m == null || !m.isEnabled() || !m.active() || !m.scroll.get() || wheel == 0) {
            return false;
        }
        if (m.farOn) {
            return true;
        }
        float lvl = m.level < 0 ? m.zoom.get() : m.level;
        float step = 1f + m.scrollStep.get() / 100f;
        lvl = wheel > 0 ? lvl * step : lvl / step;
        m.level = Math.max(1.1f, Math.min(50f, lvl));
        m.scrolledAt = System.currentTimeMillis();
        if (m.remember.get()) {
            m.zoom.set(Math.round(m.level * 2f) / 2f);
        }
        return true;
    }

    /** Прятать ли руку прямо сейчас (вызывается из миксина руки). */
    public static boolean hidesHand() {
        ZoomModule m = INSTANCE;
        return m != null && m.isEnabled() && m.amount > 0.05f && m.hideHand.get();
    }

    // ------------------------------------------------------------------ картинка поверх

    /**
     * Затемнение или круг подзорной трубы и подпись силы. Вызывается всегда, даже когда
     * интерфейс скрыт: при "Hide HUD" рамка всё равно нужна.
     */
    public static void renderOverlay(GuiGraphicsExtractor g, Minecraft mc) {
        ZoomModule m = INSTANCE;
        if (m == null || !m.isEnabled() || m.amount <= 0.01f || mc.player == null) {
            return;
        }
        int w = mc.getWindow().getGuiScaledWidth();
        int h = mc.getWindow().getGuiScaledHeight();
        float a = m.amount * m.overlayStrength.get() / 100f;
        switch (m.overlay.index()) {
            case 1 -> drawVignette(g, w, h, a);
            case 2 -> drawSpyglass(g, w, h, a, m.amount);
            default -> {
            }
        }
        if (m.showLevel.get() && !mc.options.hideGui) {
            long since = System.currentTimeMillis() - m.scrolledAt;
            if (since < 1400) {
                float fade = since < 1000 ? 1f : 1f - (since - 1000) / 400f;
                String text = String.format(java.util.Locale.ROOT, "%.1fx", m.current);
                int tw = net.developer.chromavisuals.client.ModFont.width(mc.font, text);
                int alpha = Math.max(4, (int) (fade * 255)) << 24;
                net.developer.chromavisuals.client.ModFont.draw(g, mc.font, text, (w - tw) / 2, h / 2 + 12, alpha | 0xFFFFFF, true);
            }
        }
    }

    private static int black(float alpha) {
        return (Math.max(0, Math.min(255, (int) (alpha * 255))) << 24);
    }

    /** Мягкие тёмные края: несколько рамок, каждая прозрачнее к центру. */
    private static void drawVignette(GuiGraphicsExtractor g, int w, int h, float a) {
        int band = Math.round(Math.min(w, h) * 0.28f);
        for (int i = 0; i < band; i++) {
            float f = 1f - i / (float) band;
            int c = black(a * f * f * 0.85f);
            g.fill(0, i, w, i + 1, c);
            g.fill(0, h - i - 1, w, h - i, c);
            g.fill(i, i + 1, i + 1, h - i - 1, c);
            g.fill(w - i - 1, i + 1, w - i, h - i - 1, c);
        }
    }

    /** Круг подзорной трубы: снаружи темно, к краю круга мягкий переход. */
    private static void drawSpyglass(GuiGraphicsExtractor g, int w, int h, float a, float amount) {
        float cx = w / 2f;
        float cy = h / 2f;
        // при включении круг сжимается от края экрана до своего размера
        float r = Math.min(w, h) * (0.46f + 0.6f * (1f - amount));
        float soft = r * 0.22f;
        int dark = black(a);
        for (int y = 0; y < h; y++) {
            float dy = y + 0.5f - cy;
            // снаружи круга сплошная темнота
            float outer = r * r - dy * dy;
            if (outer <= 0) {
                g.fill(0, y, w, y + 1, dark);
                continue;
            }
            int half = (int) Math.sqrt(outer);
            int left = (int) (cx - half);
            int right = (int) (cx + half);
            g.fill(0, y, Math.max(0, left), y + 1, dark);
            g.fill(Math.min(w, right), y, w, y + 1, dark);
            // мягкая кромка внутри круга: 6 колец, всё светлее к центру
            for (int s = 1; s <= 6; s++) {
                float rr = r - soft * s / 6f;
                float in = rr * rr - dy * dy;
                float prevR = r - soft * (s - 1) / 6f;
                float prev = prevR * prevR - dy * dy;
                if (in <= 0 || prev <= 0) {
                    if (prev > 0) {
                        int ph = (int) Math.sqrt(prev);
                        g.fill((int) (cx - ph), y, (int) (cx + ph), y + 1, black(a * (1f - s / 7f) * 0.5f));
                    }
                    break;
                }
                int ih = (int) Math.sqrt(in);
                int ph = (int) Math.sqrt(prev);
                int c = black(a * (1f - s / 7f) * 0.5f);
                g.fill((int) (cx - ph), y, (int) (cx - ih), y + 1, c);
                g.fill((int) (cx + ih), y, (int) (cx + ph), y + 1, c);
            }
        }
    }
}
