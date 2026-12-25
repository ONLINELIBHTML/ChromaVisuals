package net.developer.chromavisuals.module.visuals;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ColorSetting;
import net.developer.chromavisuals.api.module.ModeSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.client.ChromaEngine;
import net.developer.chromavisuals.client.render.WorldDraw;
import net.developer.chromavisuals.media.AudioMeter;
import net.developer.chromavisuals.media.CoverArt;
import net.developer.chromavisuals.media.MediaSession;
import net.developer.chromavisuals.media.player.MusicPlayer;
import net.developer.chromavisuals.media.player.PlayerTrack;
import net.developer.chromavisuals.module.effects.OptimizationModule;
import net.minecraft.client.Minecraft;
import net.minecraft.util.ARGB;
import net.minecraft.world.phys.Vec3;

import java.util.Arrays;

/**
 * Cosmetic amplitude/spectrum visualizer. Local Chroma files expose amplitude,
 * not frequency bands. Actual Windows spectrum is available only from the
 * existing meter; missing audio data never invents beats or frequencies.
 */
public class MusicVisualizerModule extends Module {
    private static final int AUTO = 0, LOCAL = 1, SYSTEM = 2;
    private static final int WAVE = 0, PULSE = 1, RING = 2;
    private static final int MAX_BARS = 48;
    private static final int HISTORY = 64;
    private static final long SAMPLE_NS = 33_333_333L;
    private static final long WAVE_NS = 1_400_000_000L;

    private final ModeSetting style = register(new ModeSetting("Style",
            "Spectrum uses real frequency bands when available; otherwise it shows a uniform amplitude",
            new String[]{"Wave", "Pulse", "Ring", "Spectrum"}, 3));
    private final NumberSetting radius = register(new NumberSetting("Radius", "Distance from you", 1, 6, 0.25f, 2.5f, " bl."));
    private final NumberSetting bars = register(new NumberSetting("Bars",
            "Requested bars; performance caps real geometry at 12, 24 or 48", 12, 96, 4, 48, ""));
    private final NumberSetting height = register(new NumberSetting("Height", "Maximum bar height", 0.3f, 4f, 0.1f, 1.4f, " bl."));
    private final ModeSetting colors = register(new ModeSetting("Colors",
            "Two-color gradient, rainbow, or the colors of the album cover", new String[]{"Gradient", "Rainbow", "Album Cover"}, 0));
    private final ColorSetting colorA = register(new ColorSetting("Color 1", "Color at the bottom", 120, 60, 255, 255));
    private final ColorSetting colorB = register(new ColorSetting("Color 2", "Color at the top", 0, 220, 255, 255));
    private final NumberSetting brightness = register(new NumberSetting("Brightness", "How bright the glow is", 10, 100, 5, 70, "%"));
    private final BooleanSetting onlyPlaying = register(new BooleanSetting("Only While Playing",
            "Fade out when playback stops; no fabricated beat", true));
    // Appended setting: all prior style/color choices and persisted numeric IDs are unchanged.
    private final ModeSetting source = register(new ModeSetting("Audio Source",
            "Auto prefers a local Chroma file, then reported media playback. Local Chroma needs no system meter. System Output (Windows) can include other sounds.",
            new String[]{"Auto", "Local Chroma", "System Output"}, AUTO));

    private final float[] smooth = new float[MAX_BARS];
    private final float[] resampled = new float[MAX_BARS];
    private final float[] dx = new float[MAX_BARS + 1], dz = new float[MAX_BARS + 1];
    private final float[] history = new float[HISTORY];
    private final long[] historyTimes = new long[HISTORY];

    private int geometryBars, historyHead, historyCount;
    private long lastNanos, lastHistory, outputUntil;
    private float visibility;
    private boolean systemHeld;
    private Object world, owner;
    private PlayerTrack localTrack;

    public MusicVisualizerModule() {
        super("Music Visualizer", "Bars that jump to your music",
                Category.MEDIA, false);
        WorldDraw.add(this::render);
    }

    private static boolean localFile(PlayerTrack t) {
        return t != null && t.file != null && !t.isOnline();
    }

    private boolean useLocal(PlayerTrack t) {
        return source.index()==LOCAL||(source.index()==AUTO&&localFile(t)&&MusicPlayer.isPlaying());
    }

    /** Reuse the existing ref-counted services only when the selected visual source needs them. */
    private void syncSystem() {
        Minecraft mc=Minecraft.getInstance();
        boolean wanted=mc.level!=null&&mc.player!=null&&MediaSession.WINDOWS&&!useLocal(MusicPlayer.current());
        if (wanted == systemHeld) return;
        if (wanted) {
            AudioMeter.acquire();
            MediaSession.acquire();
            systemHeld = true;
        } else {
            releaseSystem();
        }
    }

    private void releaseSystem() {
        if (systemHeld) {
            systemHeld = false;
            AudioMeter.release();
            MediaSession.release();
        }
        outputUntil = 0;
    }

    @Override protected void onEnable() {
        resetMotion();
        syncSystem();
    }

    @Override public void onTick() {
        syncSystem();
        Minecraft mc = Minecraft.getInstance();
        if (world != mc.level || owner != mc.player) {
            resetMotion();
            world = mc.level;
            owner = mc.player;
        }
    }

    @Override protected void onDisable() {
        releaseSystem();
        resetMotion();
        world = owner = null;
    }

    @Override public void onClientStopping() {
        releaseSystem();
        resetMotion();
        world = owner = null;
    }

    private void resetMotion() {
        Arrays.fill(smooth, 0f);
        geometryBars = 0;
        lastNanos = 0;
        visibility = 0f;
        outputUntil = 0;
        localTrack = null;
        clearHistory();
    }

    private void clearHistory() {
        historyHead = historyCount = 0;
        lastHistory = 0;
    }

    private static float unit(float n) {
        return Float.isFinite(n) ? Math.clamp(n, 0f, 1f) : 0f;
    }

    private static float amplitude(float n) {
        return (float) Math.sqrt(unit(n));
    }

    /** The actual local amplitude history is time-stamped, not tied to render FPS. */
    private void remember(long now, float level) {
        if (lastHistory != 0) {
            long dt = now - lastHistory;
            if (dt < SAMPLE_NS) return;
            if (dt > 500_000_000L) clearHistory();
        }
        history[historyHead] = level;
        historyTimes[historyHead] = now;
        historyHead = (historyHead + 1) % HISTORY;
        historyCount = Math.min(HISTORY, historyCount + 1);
        lastHistory = now;
    }

    private float historyAt(long now, float distance) {
        if (historyCount == 0) return 0f;
        long wanted = now - (long) (distance * WAVE_NS);
        int newer = (historyHead + HISTORY - 1) % HISTORY;
        if (wanted >= historyTimes[newer]) return history[newer];
        for (int age = 1; age < historyCount; age++) {
            int older = (newer + HISTORY - 1) % HISTORY;
            if (wanted >= historyTimes[older]) {
                long delta = historyTimes[newer] - historyTimes[older];
                if (delta <= 0) return history[older];
                float t = Math.clamp((float) (wanted - historyTimes[older]) / delta, 0f, 1f);
                return history[older] + (history[newer] - history[older]) * t;
            }
            newer = older;
        }
        return 0f; // don't fabricate measurements before the first available sample
    }

    private int barCount() {
        int tier = Math.clamp(NeonStudioModule.detailLevel(), 0, 2);
        if (ChromaEngine.lowMemory()) tier = Math.min(tier, 1);
        if (OptimizationModule.skipHeavyPasses()) tier = 0;
        return Math.clamp(Math.round(bars.get()), 12, 12 << tier);
    }

    /** Remap the existing envelope when the budget changes; no new arrays per frame. */
    private void prepareGeometry(int n) {
        if (n == geometryBars) return;
        if (geometryBars > 0) {
            for (int i = 0; i < n; i++) {
                float old = i * geometryBars / (float) n;
                int j = Math.min(geometryBars - 1, (int) old);
                float t = old - j;
                resampled[i] = smooth[j] + (smooth[(j + 1) % geometryBars] - smooth[j]) * t;
            }
            System.arraycopy(resampled, 0, smooth, 0, n);
        } else {
            Arrays.fill(smooth, 0f);
        }
        for (int i = 0; i < n; i++) {
            double angle = Math.PI * 2 * i / n;
            dx[i] = (float) Math.cos(angle);
            dz[i] = (float) Math.sin(angle);
        }
        dx[n] = dx[0];
        dz[n] = dz[0];
        geometryBars = n;
    }

    private float target(int i, int n, int shape, boolean local, boolean measured,
                         boolean spectrum, float level, float bass, long now) {
        if (!measured) return 0f;
        float mirrored = Math.abs(2f * i / n - 1f);
        if (shape == WAVE) {
            if (local) return historyAt(now, mirrored);
            int lag = Math.min(AudioMeter.HISTORY - 1, Math.round(mirrored * 42f));
            return amplitude(AudioMeter.history(lag));
        }
        if (spectrum) {
            if (shape == PULSE) return bass;
            // Frequency axis mirrors around the ring; only actual meter bands
            // may give the Spectrum/Ring a frequency-dependent shape.
            return unit(AudioMeter.band(1f - mirrored));
        }
        return level; // honest amplitude fallback, not fake spectrum or beat
    }

    private static float weight(float dt, float seconds) {
        return (float) -Math.expm1(-dt / seconds);
    }

    private void render(WorldDraw.Frame f) {
        if (!isEnabled()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        if (world != mc.level || owner != mc.player) {
            resetMotion();
            world = mc.level;
            owner = mc.player;
        }
        if(mc.options.hideGui)return;

        long now = System.nanoTime();
        float dt = lastNanos == 0 ? 0.016f : Math.clamp((now - lastNanos) / 1e9f, 0f, 1f);
        lastNanos = now;

        PlayerTrack track = MusicPlayer.current();
        boolean local = useLocal(track);
        boolean playing = false, measured = false, spectrum = false;
        float level = 0f, bass = 0f;
        if (local) {
            if (localTrack != track) {
                clearHistory();
                localTrack = localFile(track) ? track : null;
            }
            // position starts at zero for a new decoder; do not show stale
            // amplitude from the previous track during that startup interval.
            playing = localFile(track) && MusicPlayer.isPlaying() && MusicPlayer.current() == track;
            if (playing && MusicPlayer.position() > 0 && MusicPlayer.status().isEmpty()) {
                float sample = MusicPlayer.level();
                if (Float.isFinite(sample) && MusicPlayer.current() == track) {
                    measured = true;
                    level = amplitude(sample);
                    remember(now, level);
                }
            }
            if (!measured) clearHistory();
            outputUntil = 0;
        } else {
            localTrack = null;
            clearHistory();
            if (systemHeld) {
                MediaSession.Track media=MediaSession.pickExternal(MediaSession.SOURCE_ANY);
                boolean session = media != null && media.playing() && !"ChromaVisuals".equals(media.appId());
                boolean available = AudioMeter.available();
                level = amplitude(AudioMeter.peak());
                if (available && level > 0.10f) outputUntil = now + 700_000_000L;
                // Auto requires a real external media session. Explicit System
                // Output restores measured output even without session metadata.
                playing = session || (source.index() == SYSTEM && available && now < outputUntil);
                measured = playing && available;
                spectrum = measured && AudioMeter.spectrumAvailable();
                if (spectrum) bass = unit((AudioMeter.band(0.05f) + AudioMeter.band(0.12f)) * 0.5f);
            }
        }

        float wanted=onlyPlaying.get()&&!measured?0f:1f;
        visibility += (wanted - visibility) * weight(dt, wanted > visibility ? 0.12f : 0.30f);
        if (wanted == 0f && visibility < 0.003f) {
            visibility = 0f;
            Arrays.fill(smooth, 0f);
            return;
        }

        int n = barCount(), shape = style.index();
        prepareGeometry(n);
        float attack = weight(dt, 0.07f), release = weight(dt, 0.23f);
        Vec3 pos = mc.player.getPosition(f.partial);
        float cx = (float) (pos.x - f.cam.x);
        float cy = (float) (pos.y - f.cam.y) + 0.02f;
        float cz = (float) (pos.z - f.cam.z);
        float r = radius.get(), maxH = height.get();
        float bright = brightness.get() * 0.01f * visibility;
        float half = (float) (Math.PI * r / n) * 0.55f;
        VertexConsumer vc = f.glow();
        PoseStack.Pose pose = f.pose;
        int colorMode = colors.index(), cover = colorMode == 2 ? CoverArt.color() : 0;
        int c1 = colorA.argb(), c2 = colorB.argb();

        for (int i = 0; i < n; i++) {
            float value = target(i, n, shape, local, measured, spectrum, level, bass, now);
            smooth[i] += (value - smooth[i]) * (value > smooth[i] ? attack : release);
            float v = unit(smooth[i]), u = (float) i / n;
            int bottom, top;
            switch (colorMode) {
                case 1 -> {
                    bottom = WorldDraw.chroma(1f, u, 255);
                    top = WorldDraw.chroma(1f, u + 0.15f, 255);
                }
                case 2 -> {
                    bottom = cover;
                    top = ARGB.linearLerp(0.5f, cover, 0xFFFFFFFF);
                }
                default -> {
                    bottom = c1;
                    top = c2;
                }
            }

            float alpha = bright * (0.30f + 0.70f * v);
            float x = dx[i], z = dz[i];
            if (shape == RING) {
                float width = 0.08f + v * 0.35f, rIn = r - width, rOut = r + width;
                float x2 = dx[i + 1], z2 = dz[i + 1];
                int c = ARGB.color(Math.round(255 * alpha), ARGB.linearLerp(v, bottom, top));
                WorldDraw.quad(vc, pose, cx + x * rIn, cy, cz + z * rIn, cx + x * rOut, cy, cz + z * rOut,
                        cx + x2 * rOut, cy, cz + z2 * rOut, cx + x2 * rIn, cy, cz + z2 * rIn, c);
                continue;
            }

            float h = 0.05f + v * maxH;
            float px = -z * half, pz = x * half, bx = cx + x * r, bz = cz + z * r;
            int cBottom = ARGB.color(Math.round(255 * alpha), bottom);
            int cTop = ARGB.color(Math.round(255 * alpha * 0.35f), ARGB.linearLerp(v, bottom, top));
            vc.addVertex(pose, bx - px, cy, bz - pz).setColor(cBottom);
            vc.addVertex(pose, bx + px, cy, bz + pz).setColor(cBottom);
            vc.addVertex(pose, bx + px, cy + h, bz + pz).setColor(cTop);
            vc.addVertex(pose, bx - px, cy + h, bz - pz).setColor(cTop);
            int cap = ARGB.color(Math.round(255 * alpha), top);
            vc.addVertex(pose, bx - px, cy + h, bz - pz).setColor(cap);
            vc.addVertex(pose, bx + px, cy + h, bz + pz).setColor(cap);
            vc.addVertex(pose, bx + px, cy + h + 0.04f, bz + pz).setColor(cap);
            vc.addVertex(pose, bx - px, cy + h + 0.04f, bz - pz).setColor(cap);
        }
    }
}
