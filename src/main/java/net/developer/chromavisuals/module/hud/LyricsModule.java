package net.developer.chromavisuals.module.hud;

import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ColorSetting;
import net.developer.chromavisuals.api.module.ModeSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.client.ModFont;
import net.developer.chromavisuals.client.WorldProjector;
import net.developer.chromavisuals.media.Lyrics;
import net.developer.chromavisuals.media.LyricsProvider;
import net.developer.chromavisuals.media.MediaSession;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3x2fStack;

import java.util.List;

/**
 * Текст песни в мире: строка висит в 1–5 блоках от игрока и проявляется слева направо
 * точно по голосу - по времени из синхронизированного текста (LRCLIB) и текущей позиции трека
 * (системная панель медиа Windows). Каждое слово появляется в момент, когда оно поётся,
 * буквы внутри слова - по ходу слова, а звучащее сейчас слово слегка "подпрыгивает".
 */
public class LyricsModule extends Module {

    public static LyricsModule INSTANCE;

    private static final String[] SOURCES = {"YouTube Music", "Spotify", "Yandex Music", "Any player"};
    private static final float CHAR_FADE_MS = 140.0f;
    private static final float LINE_SWAP_MS = 380.0f;
    private static final int MAX_LINE_WIDTH = 300;

    public final ModeSetting source = register(new ModeSetting(
            "Source", "Which player to follow. \"Any player\" picks whatever is playing", SOURCES, 3));
    public final ModeSetting placement = register(new ModeSetting(
            "Placement", "Front: in front of you, follows your view smoothly. Left / Right: off to the side. "
            + "Above: over your head. Orbit: slowly circles you. World: stays where it appeared. "
            + "Screen: on the screen like subtitles",
            new String[]{"Front", "Left", "Right", "Above", "Orbit", "World", "Screen"}, 0));
    public final NumberSetting distance = register(new NumberSetting(
            "Distance", "How far from you the text floats", 1, 5, 0.25f, 2.5f, " blocks"));
    public final NumberSetting height = register(new NumberSetting(
            "Height", "Height relative to your eyes", -1.5f, 2.0f, 0.1f, 0.2f, " blocks"));
    public final NumberSetting size = register(new NumberSetting(
            "Text Size", "Height of a line of text in the world", 0.1f, 0.6f, 0.02f, 0.2f, " blocks"));
    public final ModeSetting style = register(new ModeSetting(
            "Style", "Reveal: letters appear left to right as they are sung. "
            + "Karaoke: the whole line is visible faintly and fills with color as it is sung",
            new String[]{"Reveal", "Karaoke"}, 0));
    public final ColorSetting textColor = register(new ColorSetting(
            "Text Color", "Color of sung text", 255, 255, 255, 255));
    public final ColorSetting highlight = register(new ColorSetting(
            "Highlight", "Color of the word being sung right now", 190, 140, 255, 255).hud());
    public final BooleanSetting bounce = register(new BooleanSetting(
            "Beat Bounce", "The word being sung bounces a little", true));
    public final BooleanSetting showNext = register(new BooleanSetting(
            "Show Next Line", "Faint preview of the next line below", true));
    public final BooleanSetting background = register(new BooleanSetting(
            "Background", "Dark plate behind the line for readability", false));
    public final BooleanSetting showTitle = register(new BooleanSetting(
            "Show Title", "Show the track title during the intro and when there is no synced text", true));
    public final NumberSetting follow = register(new NumberSetting(
            "Follow Speed", "How quickly the text follows your view (Front / Left / Right / Above)", 1, 20, 1, 6, ""));
    public final NumberSetting syncOffset = register(new NumberSetting(
            "Sync Offset", "Shift the text if it is early (negative) or late (positive)", -2000, 2000, 50, 0, " ms"));

    // ---- состояние ----
    private String trackKey = "";
    private double clockMs;
    private long lastFrameNanos;
    private float visibility;
    private float anchorYaw = Float.NaN;
    private Vec3 worldAnchor;
    private int shownIndex = -1;
    private int previousIndex = -1;
    private long swapNanos;

    private final double[] proj = new double[3];

    public LyricsModule() {
        super("Lyrics", "Song lyrics floating 1-5 blocks from you, revealed word by word in time with the music "
                + "(Windows: Spotify, Yandex Music, YouTube Music in a browser and others)", Category.MEDIA, false);
        INSTANCE = this;
    }

    @Override
    protected void onEnable() {
        MediaSession.acquire();
        LyricsProvider.retryFailed();
        this.anchorYaw = Float.NaN;
        this.worldAnchor = null;
    }

    @Override
    protected void onDisable() {
        MediaSession.release();
        this.trackKey = "";
        this.visibility = 0.0f;
    }

    private long clock(MediaSession.Track track, float dtMs) {
        double target = track.positionNow() + this.syncOffset.get();

        if (!track.playing()) {
            this.clockMs = target;
        } else {
            this.clockMs += dtMs;
            double drift = target - this.clockMs;

            // Плеер сообщает позицию рывками (раз в ~0,5 с с задержкой), поэтому мелкие расхождения
            // сглаживаем, а прыгаем только при настоящей перемотке
            if (Math.abs(drift) > 900.0) {
                this.clockMs = target;
            } else {
                this.clockMs += drift * Math.min(1.0, dtMs / 800.0);
            }
        }

        return Math.round(this.clockMs);
    }

    private static float wrapDegrees(float deg) {
        deg %= 360.0f;
        if (deg >= 180.0f) {
            deg -= 360.0f;
        }
        if (deg < -180.0f) {
            deg += 360.0f;
        }
        return deg;
    }

    private Vec3 anchor(Minecraft mc, float partialTick, float dtMs) {
        Vec3 eye = mc.player.getEyePosition(partialTick);
        float playerYaw = mc.player.getViewYRot(partialTick);
        float dist = this.distance.get();
        int mode = this.placement.index();

        if (Float.isNaN(this.anchorYaw)) {
            this.anchorYaw = playerYaw;
        }

        float k = 1.0f - (float) Math.exp(-this.follow.get() * dtMs / 1000.0f);
        this.anchorYaw += wrapDegrees(playerYaw - this.anchorYaw) * k;

        float yaw;
        double up = this.height.get();

        switch (mode) {
            case 1 -> yaw = this.anchorYaw - 35.0f;
            case 2 -> yaw = this.anchorYaw + 35.0f;
            case 3 -> {
                yaw = this.anchorYaw;
                up += 1.1;
                dist = Math.max(1.0f, dist * 0.7f);
            }
            case 4 -> yaw = (float) ((System.nanoTime() / 1_000_000_000.0 * 12.0) % 360.0);
            case 5 -> {
                if (this.worldAnchor == null || this.worldAnchor.distanceTo(eye) > dist * 2.0 + 3.0) {
                    double r = Math.toRadians(playerYaw);
                    this.worldAnchor = eye.add(-Math.sin(r) * dist, this.height.get(), Math.cos(r) * dist);
                }
                return this.worldAnchor;
            }
            default -> yaw = this.anchorYaw;
        }

        double r = Math.toRadians(yaw);
        return eye.add(-Math.sin(r) * dist, up, Math.cos(r) * dist);
    }

    @Override
    public void renderHud(GuiGraphicsExtractor g, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();

        if (mc.player == null) {
            return;
        }

        long now = System.nanoTime();
        float dtMs = this.lastFrameNanos == 0 ? 16.0f : Math.min(250.0f, (now - this.lastFrameNanos) / 1_000_000.0f);
        this.lastFrameNanos = now;

        MediaSession.Track track = MediaSession.pick(this.source.index());
        float targetVisibility = track != null ? (track.playing() ? 1.0f : 0.45f) : 0.0f;
        this.visibility += (targetVisibility - this.visibility) * Math.min(1.0f, dtMs / 250.0f);

        if (track == null) {
            return;
        }

        if (!track.key().equals(this.trackKey)) {
            this.trackKey = track.key();
            this.clockMs = track.positionNow() + this.syncOffset.get();
            this.shownIndex = -1;
            this.previousIndex = -1;
            this.worldAnchor = null;
        }

        if (this.visibility < 0.02f) {
            return;
        }

        Font font = mc.font;
        float scale;

        if (this.placement.index() == 6) {
            // Как субтитры: по центру, в нижней трети экрана
            this.proj[0] = g.guiWidth() / 2.0;
            this.proj[1] = g.guiHeight() * 0.72;
            scale = this.size.get() * 8.0f;
        } else {
            if (!WorldProjector.begin(mc)) {
                return;
            }
            float partialTick = deltaTracker.getGameTimeDeltaPartialTick(true);
            Vec3 pos = this.anchor(mc, partialTick, dtMs);

            if (!WorldProjector.project(pos.x, pos.y, pos.z, this.proj)) {
                return;
            }
            scale = (float) (this.size.get() * WorldProjector.pixelsPerBlock(this.proj[2]) / font.lineHeight);
        }

        if (scale < 0.15f || scale > 12.0f) {
            return;
        }

        long t = this.clock(track, dtMs);
        LyricsProvider.Result result = track.title().isEmpty() ? null
                : LyricsProvider.get(track.artist(), track.title(), track.album(), track.durationMs());

        Matrix3x2fStack pose = g.pose();
        pose.pushMatrix();
        pose.translate((float) this.proj[0], (float) this.proj[1]);
        pose.scale(scale, scale);

        try {
            this.drawContent(g, font, track, result, t, now);
        } finally {
            pose.popMatrix();
        }
    }

    private void drawContent(GuiGraphicsExtractor g, Font font, MediaSession.Track track,
                             LyricsProvider.Result result, long t, long now) {
        String title = track.artist().isEmpty() ? track.title() : track.title() + " — " + track.artist();

        if (result == null || result.status() == LyricsProvider.Status.LOADING) {
            this.drawStatus(g, font, "♪ " + title, "searching lyrics…");
            return;
        }

        Lyrics lyrics = result.lyrics();

        if (result.status() != LyricsProvider.Status.FOUND || lyrics == null) {
            this.drawStatus(g, font, "♪ " + title,
                    result.status() == LyricsProvider.Status.ERROR ? "lyrics unavailable (no connection)" : "no lyrics found");
            return;
        }

        if (lyrics.isInstrumental()) {
            this.drawStatus(g, font, "♪ " + title, "instrumental");
            return;
        }

        if (!lyrics.synced() || !track.hasTimeline()) {
            this.drawStatus(g, font, "♪ " + title, !lyrics.synced() ? "lyrics are not synced" : "player does not report position");
            return;
        }

        List<Lyrics.Line> lines = lyrics.lines();
        int index = lyrics.indexAt(t);

        if (index != this.shownIndex) {
            this.previousIndex = this.shownIndex;
            this.shownIndex = index;
            this.swapNanos = now;
        }

        float swap = Math.min(1.0f, (now - this.swapNanos) / 1_000_000.0f / LINE_SWAP_MS);
        float ease = 1.0f - (1.0f - swap) * (1.0f - swap);

        // Уходящая строка уплывает вверх и гаснет
        if (this.previousIndex >= 0 && this.previousIndex < lines.size() && swap < 1.0f) {
            Lyrics.Line prev = lines.get(this.previousIndex);
            this.drawLine(g, font, prev, Long.MAX_VALUE, -12.0f * ease, (1.0f - ease) * 0.8f, false);
        }

        if (index < 0) {
            // Вступление: название трека и "точки обратного отсчёта" до первой строки
            if (this.showTitle.get()) {
                this.drawCentered(g, font, "♪ " + title, -4.0f, this.textColor.argb(), 0.75f);
            }
            if (!lines.isEmpty()) {
                this.drawCountdown(g, font, lines.get(0).startMs() - t, 9.0f);
            }
            return;
        }

        Lyrics.Line line = lines.get(index);
        Lyrics.Line next = index + 1 < lines.size() ? lines.get(index + 1) : null;

        // Долгий проигрыш: строка допета давно, до следующей далеко - показываем отсчёт
        boolean longBreak = next != null && t > line.endMs() + 2500 && next.startMs() - t > 1200;

        if (longBreak) {
            float fade = Math.max(0.0f, 1.0f - (t - line.endMs() - 2500) / 600.0f);
            if (fade > 0.0f) {
                this.drawLine(g, font, line, t, 0.0f, fade, true);
            }
            this.drawCountdown(g, font, next.startMs() - t, 0.0f);
            return;
        }

        this.drawLine(g, font, line, t, 6.0f * (1.0f - ease), ease, true);

        if (next != null && (this.showNext.get() || this.style.index() == 1)) {
            this.drawPreview(g, font, next.text(), 13.0f, 0.32f * ease);
        }
    }

    // ---- элементы ----

    private void drawStatus(GuiGraphicsExtractor g, Font font, String line1, String line2) {
        if (!this.showTitle.get()) {
            return;
        }
        this.drawCentered(g, font, line1, -6.0f, this.textColor.argb(), 0.8f);
        this.drawCentered(g, font, line2, 5.0f, 0xFFA4A9C0, 0.6f);
    }

    private void drawCountdown(GuiGraphicsExtractor g, Font font, long untilMs, float y) {
        if (untilMs > 3400 || untilMs < 0) {
            return;
        }

        float spacing = 8.0f;
        for (int i = 0; i < 3; i++) {
            float lit = (3000.0f - untilMs - i * 1000.0f) / 300.0f;
            float a = 0.25f + 0.75f * Math.max(0.0f, Math.min(1.0f, lit));
            float x = (i - 1) * spacing - 2.0f;
            this.drawText(g, font, "●", x, y - 4.0f, this.mix(this.highlight.argb(), a * this.visibility));
        }
    }

    private void drawPreview(GuiGraphicsExtractor g, Font font, String text, float y, float alpha) {
        Matrix3x2fStack pose = g.pose();
        float w = ModFont.width(font, text);
        float fit = w > MAX_LINE_WIDTH ? MAX_LINE_WIDTH / w : 1.0f;

        pose.pushMatrix();
        pose.translate(0.0f, y);
        pose.scale(0.75f * fit, 0.75f * fit);
        this.drawText(g, font, text, -w / 2.0f, -4.0f, this.mix(this.textColor.argb(), alpha * this.visibility));
        pose.popMatrix();
    }

    private void drawCentered(GuiGraphicsExtractor g, Font font, String text, float y, int color, float scale) {
        Matrix3x2fStack pose = g.pose();
        float w = ModFont.width(font, text);
        float fit = w * scale > MAX_LINE_WIDTH ? MAX_LINE_WIDTH / (w * scale) : 1.0f;

        pose.pushMatrix();
        pose.translate(0.0f, y);
        pose.scale(scale * fit, scale * fit);
        this.drawText(g, font, text, -w / 2.0f, -4.0f, this.mix(color, this.visibility * ((color >>> 24) / 255.0f)));
        pose.popMatrix();
    }

    /**
     * Строка с проявлением по словам. t - позиция трека; Long.MAX_VALUE - строка целиком.
     */
    private void drawLine(GuiGraphicsExtractor g, Font font, Lyrics.Line line, long t, float yOffset,
                          float alpha, boolean active) {
        List<Lyrics.Word> words = line.words();
        float space = ModFont.width(font, " ");
        float total = 0.0f;

        for (int i = 0; i < words.size(); i++) {
            total += ModFont.width(font, words.get(i).text()) + (i > 0 ? space : 0.0f);
        }

        float fit = total > MAX_LINE_WIDTH ? MAX_LINE_WIDTH / total : 1.0f;
        Matrix3x2fStack pose = g.pose();
        pose.pushMatrix();
        pose.translate(0.0f, yOffset);
        pose.scale(fit, fit);

        float a = alpha * this.visibility;

        if (this.background.get() && active) {
            int bgAlpha = Math.round(0x70 * a);
            g.fill(Math.round(-total / 2.0f - 6), -8, Math.round(total / 2.0f + 6), 8, bgAlpha << 24 | 0x08080F);
        }

        boolean karaoke = this.style.index() == 1;
        int base = this.textColor.argb();
        int hl = this.highlight.argb();
        float x = -total / 2.0f;

        for (Lyrics.Word word : words) {
            String text = word.text();
            int[] cps = text.codePoints().toArray();
            float progress = Lyrics.Line.wordProgress(word, t);
            boolean singing = t >= word.startMs() && t < word.endMs();
            float bounceY = singing && this.bounce.get() ? -1.6f * (float) Math.sin(Math.PI * progress) : 0.0f;
            long span = Math.max(1L, word.endMs() - word.startMs());

            for (int k = 0; k < cps.length; k++) {
                String ch = new String(cps, k, 1);
                float cw = ModFont.width(font, ch);

                // Буквы слова проявляются слева направо за первые 70% звучания слова
                long charTime = word.startMs() + Math.round(span * 0.7 * k / Math.max(1, cps.length));
                float shown = t == Long.MAX_VALUE ? 1.0f : Math.max(0.0f, Math.min(1.0f, (t - charTime) / CHAR_FADE_MS));
                // Свежая буква светится цветом подсветки и за ~0,5 с остывает до основного
                float glow = t == Long.MAX_VALUE ? 0.0f : Math.max(0.0f, 1.0f - (t - charTime) / 500.0f);
                int color = lerp(base, hl, singing ? Math.max(glow, 0.55f) : glow);

                if (karaoke) {
                    float ca = shown > 0.0f ? a : a * 0.3f;
                    int c = shown > 0.0f ? color : base;
                    this.drawText(g, font, ch, x, -4.0f + bounceY, this.mix(c, ca));
                } else if (shown > 0.0f) {
                    float rise = (1.0f - shown) * 3.0f;
                    this.drawText(g, font, ch, x, -4.0f + bounceY + rise, this.mix(color, a * shown));
                }

                x += cw;
            }

            x += space;
        }

        pose.popMatrix();
    }

    private void drawText(GuiGraphicsExtractor g, Font font, String text, float x, float y, int color) {
        if ((color >>> 24) < 6) {
            return;
        }

        Matrix3x2fStack pose = g.pose();
        pose.pushMatrix();
        pose.translate(x, y);
        ModFont.draw(g, font, text, 0, 0, color, true);
        pose.popMatrix();
    }

    private int mix(int color, float alpha) {
        int a = Math.round(255 * Math.max(0.0f, Math.min(1.0f, alpha)));
        return (a << 24) | (color & 0x00FFFFFF);
    }

    private static int lerp(int from, int to, float t) {
        t = Math.max(0.0f, Math.min(1.0f, t));
        int r = Math.round(((from >> 16) & 0xFF) + (((to >> 16) & 0xFF) - ((from >> 16) & 0xFF)) * t);
        int gg = Math.round(((from >> 8) & 0xFF) + (((to >> 8) & 0xFF) - ((from >> 8) & 0xFF)) * t);
        int b = Math.round((from & 0xFF) + ((to & 0xFF) - (from & 0xFF)) * t);
        return 0xFF000000 | (r << 16) | (gg << 8) | b;
    }
}
