package net.developer.chromavisuals.module.overview;

import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.KeybindSetting;
import net.developer.chromavisuals.api.module.ModeSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;

/**
 * Свободный обзор: мышь вращает только камеру, а тело и направление взгляда
 * персонажа остаются прежними (на сервер уходит настоящий поворот игрока).
 *
 * Дельты мыши перехватывает {@code PlayerFreeLookMixin} (Entity.turn), а к
 * камере смещение добавляет {@code CameraFreeLookMixin}. После выключения
 * камера плавно возвращается к направлению тела.
 */
public class FreeLookModule extends Module {

    public static FreeLookModule INSTANCE;

    /** true - мышь управляет только камерой, даже если Free Look не включён (например, во время автопилота). */
    public static boolean externalHold;

    private static final float DEGREES_PER_UNIT = 0.15f;

    public final ModeSetting activation = register(new ModeSetting(
            "Key Mode", "Hold: active while the key is held. Toggle: switched on and off by pressing",
            new String[]{"Hold", "Toggle"}, 0));

    public final NumberSetting sensitivity = register(new NumberSetting(
            "Sensitivity", "Free look sensitivity", 0.1f, 5.0f, 0.1f, 1.0f, ""));

    public final ModeSetting view = register(new ModeSetting(
            "View", "Third Person: camera goes behind you while looking. Current: view stays",
            new String[]{"Third Person", "Current"}, 0));

    public final NumberSetting distance = register(new NumberSetting(
            "Distance", "Camera distance while free looking. The mouse wheel changes it on the fly", 1, 20, 0.5f, 5, " bl."));

    private net.minecraft.client.CameraType previousView;
    private float yawOffset;
    private float pitchOffset;
    private long lastNanos;
    private Object world, owner;

    public FreeLookModule() {
        super("Free Look", "Look around without turning while the key is used",
                Category.OVERVIEW, false, KeybindSetting.NONE);
        INSTANCE = this;
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> resetView());
    }

    private boolean active;

    /** Свободный обзор сейчас работает: функция включена в меню и клавиша задействована. */
    public boolean isActive() {
        return this.isEnabled() && this.active;
    }

    @Override
    public boolean hasActivationKey() {
        return true;
    }

    @Override
    public void onActivationKey(boolean down) {
        syncWorld();
        if (this.activation.index() == 0) {
            this.setActive(down);
        } else if (down) {
            this.setActive(!this.active);
        }
    }

    private void setActive(boolean value) {
        if (value == this.active) {
            return;
        }
        this.active = value;
        if (value) {
            this.activate();
        } else {
            this.deactivate();
        }
    }

    @Override
    protected void onDisable() {
        this.setActive(false);
    }

    @Override public void onClientStopping() { resetView(); }

    @Override public void onTick() { syncWorld(); }

    private void syncWorld() {
        Minecraft mc = Minecraft.getInstance();
        if (world != mc.level || owner != mc.player) {
            resetView();
            world = mc.level;
            owner = mc.player;
        }
    }

    private void resetView() {
        setActive(false);
        yawOffset = pitchOffset = 0f;
        lastNanos = 0;
        previousView = null;
        world = owner = null;
        externalHold = false;
    }

    private void activate() {
        // Камера стартует ровно по направлению тела
        this.yawOffset = 0f;
        this.pitchOffset = 0f;
        this.lastNanos = 0L;
        Minecraft mc = Minecraft.getInstance();
        if (this.view.index() == 0 && mc.options.getCameraType().isFirstPerson()) {
            this.previousView = mc.options.getCameraType();
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
        } else {
            this.previousView = null;
        }
    }

    private void deactivate() {
        // возвращаем вид, который был до Free Look
        if (this.previousView != null) {
            var options = Minecraft.getInstance().options;
            // Do not overwrite a view the player manually changed with F5.
            if (options.getCameraType() == net.minecraft.client.CameraType.THIRD_PERSON_BACK) {
                options.setCameraType(this.previousView);
            }
            this.previousView = null;
        }
    }

    /** Колёсико мыши во время Free Look меняет дистанцию камеры. true - прокрутка поглощена. */
    public static boolean onScroll(double amount) {
        FreeLookModule m = INSTANCE;
        if (m == null || !m.isActive() || Minecraft.getInstance().screen != null
                || Minecraft.getInstance().options.getCameraType().isFirstPerson() || amount == 0) {
            return false;
        }
        float v = m.distance.get() - (float) Math.signum(amount) * 0.5f;
        m.distance.set(Math.max(1f, Math.min(20f, v)));
        return true;
    }

    /** Дистанция камеры от третьего лица, пока включён Free Look (-1 - не меняем). */
    public static float cameraDistance() {
        FreeLookModule m = INSTANCE;
        return m != null && m.isActive() ? m.distance.get() : -1f;
    }

    /** Мгновенно возвращает камеру к направлению тела. */
    public static void resetOffsets() {
        if (INSTANCE != null) {
            INSTANCE.yawOffset = 0f;
            INSTANCE.pitchOffset = 0f;
        }
    }

    /** Накапливает движение мыши (вызывается из миксина вместо поворота тела). */
    public void addMouse(double yawDelta, double pitchDelta) {
        float k = DEGREES_PER_UNIT * this.sensitivity.get();
        this.yawOffset = wrapDegrees(this.yawOffset + (float) yawDelta * k);
        this.pitchOffset = Math.max(-180f, Math.min(180f, this.pitchOffset + (float) pitchDelta * k));
    }

    private void step() {
        long now = System.nanoTime();
        float dt = this.lastNanos == 0L ? 0f : Math.min(0.1f, (now - this.lastNanos) / 1_000_000_000f);
        this.lastNanos = now;

        if (this.isActive() || externalHold || (this.yawOffset == 0f && this.pitchOffset == 0f)) {
            return;
        }

        float k = 1f - (float) Math.exp(-12.0 * dt);
        this.yawOffset -= this.yawOffset * k;
        this.pitchOffset -= this.pitchOffset * k;

        if (Math.abs(this.yawOffset) < 0.05f) {
            this.yawOffset = 0f;
        }

        if (Math.abs(this.pitchOffset) < 0.05f) {
            this.pitchOffset = 0f;
        }
    }

    private static boolean isLocalPlayer(Entity entity) {
        return entity != null && entity == Minecraft.getInstance().player;
    }

    /** Смещение рыскания камеры для указанной сущности (ненулевое только для локального игрока). */
    public static float cameraYawOffset(Entity entity) {
        FreeLookModule m = INSTANCE;

        if (m == null || !isLocalPlayer(entity)) {
            return 0f;
        }

        m.step();
        return m.yawOffset;
    }

    /** Смещение тангажа камеры; итоговый угол не выходит за ±90°. */
    public static float cameraPitchOffset(Entity entity, float basePitch) {
        FreeLookModule m = INSTANCE;

        if (m == null || !isLocalPlayer(entity)) {
            return 0f;
        }

        m.step();
        float target = Math.max(-90f, Math.min(90f, basePitch + m.pitchOffset));
        return target - basePitch;
    }

    private static float wrapDegrees(float v) {
        v %= 360f;

        if (v > 180f) {
            v -= 360f;
        } else if (v < -180f) {
            v += 360f;
        }

        return v;
    }
}
