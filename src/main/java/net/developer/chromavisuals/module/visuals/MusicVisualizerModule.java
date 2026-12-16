package net.developer.chromavisuals.module.visuals;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ColorSetting;
import net.developer.chromavisuals.api.module.ModeSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.client.render.WorldDraw;
import net.developer.chromavisuals.media.AudioMeter;
import net.developer.chromavisuals.media.CoverArt;
import net.developer.chromavisuals.media.MediaSession;
import net.minecraft.client.Minecraft;
import net.minecraft.util.ARGB;
import net.minecraft.world.phys.Vec3;

/**
 * Визуализатор музыки в мире: светящиеся столбики кольцом вокруг игрока, которые прыгают
 * в такт тому, что играет в системе (Windows). "Spectrum" - каждый столбик отвечает за свою частоту
 * (басы спереди, высокие сзади), "Wave" - волна громкости бежит по кругу, "Pulse" - кольцо дышит
 * в такт басам, "Ring" - светящееся кольцо.
 */
public class MusicVisualizerModule extends Module {

    private final ModeSetting style = register(new ModeSetting("Style", "How the visualizer looks",
            new String[]{"Wave", "Pulse", "Ring", "Spectrum"}, 3));
    private final NumberSetting radius = register(new NumberSetting("Radius", "Distance from you", 1, 6, 0.25f, 2.5f, " bl."));
    private final NumberSetting bars = register(new NumberSetting("Bars", "Number of bars", 12, 96, 4, 48, ""));
    private final NumberSetting height = register(new NumberSetting("Height", "Maximum bar height", 0.3f, 4f, 0.1f, 1.4f, " bl."));
    private final ModeSetting colors = register(new ModeSetting("Colors",
            "Two-color gradient, rainbow, or the colors of the album cover", new String[]{"Gradient", "Rainbow", "Album Cover"}, 0));
    private final ColorSetting colorA = register(new ColorSetting("Color 1", "Color at the bottom", 120, 60, 255, 255));
    private final ColorSetting colorB = register(new ColorSetting("Color 2", "Color at the top", 0, 220, 255, 255));
    private final NumberSetting brightness = register(new NumberSetting("Brightness", "How bright the glow is", 10, 100, 5, 70, "%"));
    private final BooleanSetting onlyPlaying = register(new BooleanSetting("Only While Playing",
            "Hide when nothing is playing", true));

    private final float[] smooth = new float[128];
    private long lastNanos;

    public MusicVisualizerModule() {
        super("Music Visualizer", "Glowing bars around you that jump to the music playing on your PC (Windows)",
                Category.MEDIA, false);
        WorldDraw.add(this::render);
    }

    @Override
    protected void onEnable() {
        AudioMeter.acquire();
        MediaSession.acquire();
    }

    @Override
    protected void onDisable() {
        AudioMeter.release();
        MediaSession.release();
    }

    private float level(int i, int n, float time, boolean playing) {
        int style = this.style.index();
        if ((style == 3 || style == 2) && AudioMeter.spectrumAvailable()) {
            // спектр зеркально по кругу: басы впереди, высокие частоты сзади
            float u = (float) i / n;
            float x = u < 0.5f ? u * 2f : (1f - u) * 2f;
            return AudioMeter.band(x);
        }
        if (style == 1 && AudioMeter.spectrumAvailable()) {
            // пульс по басам
            float bass = (AudioMeter.band(0.05f) + AudioMeter.band(0.12f)) * 0.5f;
            return Math.min(1f, bass * (0.85f + 0.15f * (float) Math.sin(i * 1.7f + time * 6f)));
        }
        if (AudioMeter.available()) {
            return switch (this.style.index()) {
                case 0, 3 -> { // волна: каждый столбик показывает громкость чуть раньше
                    int k = Math.min(AudioMeter.HISTORY - 1, Math.abs(i - n / 2) * 2);
                    yield (float) Math.sqrt(AudioMeter.history(k));
                }
                default -> {
                    float p = (float) Math.sqrt(AudioMeter.peak());
                    float side = i < n / 2 ? AudioMeter.left() : AudioMeter.right();
                    float var = 0.75f + 0.25f * (float) Math.sin(i * 1.7f + time * 6f);
                    yield Math.min(1f, (p * 0.7f + (float) Math.sqrt(side) * 0.3f) * var);
                }
            };
        }
        if (!playing) {
            return 0.05f;
        }
        // Нет данных о громкости (не Windows): мягкая анимация "в темпе"
        float beat = (float) Math.pow(Math.abs(Math.sin(time * Math.PI * 2.0)), 3);
        return 0.25f + 0.55f * beat * (0.6f + 0.4f * (float) Math.sin(i * 0.9f + time * 3f));
    }

    private void render(WorldDraw.Frame f) {
        if (!this.isEnabled()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui && mc.options.getCameraType().isFirstPerson()) {
            return;
        }

        MediaSession.Track track = MediaSession.pick(MediaSession.SOURCE_ANY);
        boolean playing = track != null && track.playing();
        if (this.onlyPlaying.get() && !playing && !(AudioMeter.available() && AudioMeter.peak() > 0.01f)) {
            return;
        }

        long now = System.nanoTime();
        float dt = this.lastNanos == 0 ? 0.016f : Math.min(0.1f, (now - this.lastNanos) / 1e9f);
        this.lastNanos = now;
        float time = (now % 3_600_000_000_000L) / 1e9f;

        Vec3 pos = mc.player.getPosition(f.partial);
        float cx = (float) (pos.x - f.cam.x);
        float cy = (float) (pos.y - f.cam.y) + 0.02f;
        float cz = (float) (pos.z - f.cam.z);

        int n = Math.min(this.smooth.length, Math.round(this.bars.get()));
        float r = this.radius.get();
        float maxH = this.height.get();
        float bright = this.brightness.get() / 100f;
        VertexConsumer vc = f.glow();
        PoseStack.Pose pose = f.pose;
        int cover = CoverArt.color();

        for (int i = 0; i < n; i++) {
            float target = this.level(i, n, time, playing);
            // быстрый подъём, плавное падение - как у настоящих эквалайзеров
            float k = target > this.smooth[i] ? Math.min(1f, dt * 30f) : Math.min(1f, dt * 6f);
            this.smooth[i] += (target - this.smooth[i]) * k;
            float v = this.smooth[i];

            float u = (float) i / n;
            int bottom, top;
            switch (this.colors.index()) {
                case 1 -> {
                    bottom = WorldDraw.chroma(1f, u, 255);
                    top = WorldDraw.chroma(1f, u + 0.15f, 255);
                }
                case 2 -> {
                    bottom = cover;
                    top = ARGB.linearLerp(0.5f, cover, 0xFFFFFFFF);
                }
                default -> {
                    bottom = this.colorA.argb();
                    top = this.colorB.argb();
                }
            }

            double a = Math.PI * 2 * u;
            float dx = (float) Math.cos(a), dz = (float) Math.sin(a);

            if (this.style.index() == 2) {
                // кольцо: сегменты на земле, "толщина" и яркость - от громкости
                double a2 = Math.PI * 2 * (i + 1) / n;
                float dx2 = (float) Math.cos(a2), dz2 = (float) Math.sin(a2);
                float w = 0.08f + v * 0.35f;
                float rIn = r - w, rOut = r + w;
                int c = ARGB.color(Math.round(255 * bright * (0.4f + 0.6f * v)), ARGB.linearLerp(v, bottom, top));
                WorldDraw.quad(vc, pose, cx + dx * rIn, cy, cz + dz * rIn, cx + dx * rOut, cy, cz + dz * rOut,
                        cx + dx2 * rOut, cy, cz + dz2 * rOut, cx + dx2 * rIn, cy, cz + dz2 * rIn, c);
                continue;
            }

            float h = 0.05f + v * maxH;
            float half = (float) (Math.PI * r / n) * 0.55f;
            // столбик - плоская полоса, повёрнутая лицом к центру
            float px = -dz * half, pz = dx * half;
            float bx = cx + dx * r, bz = cz + dz * r;
            int cBottom = ARGB.color(Math.round(255 * bright), bottom);
            int cTop = ARGB.color(Math.round(255 * bright * 0.35f), ARGB.linearLerp(v, bottom, top));
            vc.addVertex(pose, bx - px, cy, bz - pz).setColor(cBottom);
            vc.addVertex(pose, bx + px, cy, bz + pz).setColor(cBottom);
            vc.addVertex(pose, bx + px, cy + h, bz + pz).setColor(cTop);
            vc.addVertex(pose, bx - px, cy + h, bz - pz).setColor(cTop);
            // яркая "шапка" столбика
            int cap = ARGB.color(Math.round(255 * bright), top);
            vc.addVertex(pose, bx - px, cy + h, bz - pz).setColor(cap);
            vc.addVertex(pose, bx + px, cy + h, bz + pz).setColor(cap);
            vc.addVertex(pose, bx + px, cy + h + 0.04f, bz + pz).setColor(cap);
            vc.addVertex(pose, bx - px, cy + h + 0.04f, bz - pz).setColor(cap);
        }
    }
}
