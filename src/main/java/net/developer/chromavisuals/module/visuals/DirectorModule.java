package net.developer.chromavisuals.module.visuals;

import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.media.player.MusicPlayer;
import net.developer.chromavisuals.media.player.PlayerTrack;
import net.developer.chromavisuals.module.overview.ZoomModule;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class DirectorModule extends Module {
    private static DirectorModule instance;

    private final NumberSetting fov = register(new NumberSetting("Dolly", "Gradual zoom for recording", 0, 30, 1, 12, "%"));
    private final NumberSetting bars = register(new NumberSetting("Letterbox", "Height of cinema bars", 0, 20, 1, 9, "%"));
    private final BooleanSetting smooth = register(new BooleanSetting("Smooth Camera", "Ease mouse movement", true));
    // Zero by default: old configs retain the same static dolly and never react to audio.
    private final NumberSetting musicLens = register(new NumberSetting("Music Dolly",
            "Extra cinematic zoom following the local Chroma player's audio; 0 disables it",
            0, 8, 1, 0, "%"));

    private long last;
    private float amount, dollyShown, musicShown, audioFloor;
    private Object world, owner;
    private PlayerTrack localTrack;

    public DirectorModule() {
        super("Chroma Director", "Smooth camera, dolly and cinema bars", Category.MEDIA, false);
        instance = this;
    }

    @Override public void onTick() {
        ZoomModule.director(smooth.get() && Minecraft.getInstance().player != null);
    }

    @Override protected void onDisable() {
        ZoomModule.director(false);
        // Lens fades out via lens(), even after the module is toggled off.
        clearAudioSource();
    }

    @Override public void onClientStopping() {
        ZoomModule.director(false);
        reset();
        world = owner = null;
    }

    private void clearAudioSource() {
        localTrack = null;
        audioFloor = 0f;
    }

    private void reset() {
        last = 0;
        amount = 0f;
        dollyShown = fov.get() * 0.01f;
        musicShown = 0f;
        clearAudioSource();
    }

    // Time-constant filter: the response is independent of how often calculateFov runs.
    private static float follow(float shown, float target, float dt, float seconds) {
        float k = (float) -Math.expm1(-dt / seconds);
        return shown + (target - shown) * k;
    }

    private float musicTarget(float dt, boolean enabled) {
        if (!enabled || musicLens.get() <= 0f) {
            clearAudioSource();
            return 0f;
        }
        PlayerTrack track = MusicPlayer.current();
        // Local files only. No media acquisition, system audio, streaming or network requests.
        if (track == null || track.file == null || track.isOnline() || !MusicPlayer.isPlaying()) {
            clearAudioSource();
            return 0f;
        }
        float raw = MusicPlayer.level();
        if (!Float.isFinite(raw) || MusicPlayer.current() != track) {
            clearAudioSource();
            return 0f;
        }

        float level = Math.clamp(raw, 0f, 1f);
        if (localTrack != track) {
            localTrack = track;
            audioFloor = level;
        }
        // A quiet level is still; short accents over a slowly varying floor move the lens.
        // This is an envelope, not an inferred tempo or a fabricated beat.
        float accent = Math.max(0f, level - audioFloor - 0.025f);
        audioFloor = follow(audioFloor, level, dt, level > audioFloor ? 0.8f : 0.45f);
        float signal = Math.clamp((level - 0.035f) * 0.35f + accent * 1.9f, 0f, 1f);
        return signal * musicLens.get() * 0.01f;
    }

    public static float lens(float original) {
        DirectorModule d = instance;
        if (d == null) return original;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            // Do not carry camera state across worlds, disconnections or loading screens.
            if (d.world != null) {
                d.world = null;
                d.reset();
            }
            return original;
        }
        if (d.world != mc.level || d.owner!=mc.player) {
            d.world = mc.level;
            d.owner=mc.player;
            d.reset();
        }

        boolean enabled = d.isEnabled();
        if (!enabled && d.amount <= 0f) {
            d.last = 0;
            return original;
        }

        long now = System.nanoTime();
        float dt = d.last == 0 ? 0.016f : Math.clamp((now - d.last) / 1e9f, 0f, 0.1f);
        d.last = now;
        // Preserve the original in/out easing; also let changes to the Dolly slider glide.
        if (d.amount <= 0f) d.dollyShown = d.fov.get() * 0.01f;
        d.amount = Math.clamp(d.amount + (enabled ? dt : -dt) * 1.5f, 0f, 1f);
        d.dollyShown = follow(d.dollyShown, d.fov.get() * 0.01f, dt, 0.22f);

        // A broad attack and longer release avoid per-sample jumps in recorded footage.
        // Music only modulates the already enabled director; when pausing it relaxes gently.
        float target = d.musicTarget(dt, enabled && !mc.isPaused() && mc.screen == null && mc.isWindowActive());
        d.musicShown = follow(d.musicShown, target, dt, target > d.musicShown ? 0.13f : 0.32f);

        if (d.amount <= 0f) {
            d.reset();
            return original;
        }
        float ease = d.ease();
        return original * (1f - d.dollyShown * ease) * (1f - d.musicShown * ease);
    }

    private float ease() { return amount * amount * (3f - 2f * amount); }

    @Override public void renderHud(GuiGraphicsExtractor g, DeltaTracker delta) {
        int h = Math.round(g.guiHeight() * bars.get() * 0.01f * ease());
        if (h > 0) {
            g.fill(0, 0, g.guiWidth(), h, 0xFF000000);
            g.fill(0, g.guiHeight() - h, g.guiWidth(), g.guiHeight(), 0xFF000000);
        }
    }
}
