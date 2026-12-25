package net.developer.chromavisuals.module.hud;

import net.developer.chromavisuals.client.ModFont;
import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ColorSetting;
import net.developer.chromavisuals.api.module.HudDraggable;
import net.developer.chromavisuals.api.module.ModeSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.media.MediaSession;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Виджет "Что играет".
 *
 * Основной источник - системная панель медиа Windows ({@link MediaSession}): название, исполнитель
 * и позиция трека (полоска прогресса). Если она недоступна, трек определяется по заголовкам окон плееров (Spotify, вкладка
 * YouTube Music / Яндекс Музыки в браузере, VLC и т.п.): опрос раз в несколько
 * секунд в фоновом потоке, игровой поток не блокируется. Браузер отдаёт только
 * заголовок активной вкладки окна, поэтому вкладка с музыкой должна быть
 * выбрана в своём окне.
 */
public class MusicWidgetModule extends Module implements HudDraggable {

    public static final String[] SOURCES = {"YouTube Music", "Spotify", "Yandex Music", "Other players", "Off"};

    private static final int MAX_WIDTH = 230;
    private static final boolean WINDOWS = MediaSession.WINDOWS;

    public final ModeSetting source = register(new ModeSetting(
            "Source", "Which app to show the track from", SOURCES, 4));
    public final ColorSetting color = register(new ColorSetting(
            "Text Color", "Track title color", 255, 255, 255, 255).hud());

    public final net.developer.chromavisuals.api.module.BooleanSetting cover = register(
            new net.developer.chromavisuals.api.module.BooleanSetting("Album Cover", "Show the album cover of the track", true));
    public final net.developer.chromavisuals.api.module.BooleanSetting coverTint = register(
            new net.developer.chromavisuals.api.module.BooleanSetting("Cover Colors", "Tint the widget and the progress bar with the cover colors", true));

    public final NumberSetting x = register(new NumberSetting("X", "Horizontal position", 0, 4000, 1, 10, " px"));
    public final NumberSetting y = register(new NumberSetting("Y", "Vertical position", 0, 4000, 1, 10, " px"));

    private volatile String artist = "";
    private volatile String title = "";
    private volatile String playerName = "";

    private ScheduledExecutorService poller;
    private long pollGeneration;

    public MusicWidgetModule() {
        super("Music Widget", "Now playing in a screen corner",
                Category.HUD, false);
        this.x.setVisible(false);
        this.y.setVisible(false);
    }

    @Override
    protected void onEnable() {
        MediaSession.acquire();
        net.developer.chromavisuals.media.AudioMeter.acquire();
        this.startPolling();
    }

    @Override
    protected void onDisable() {
        MediaSession.release();
        net.developer.chromavisuals.media.AudioMeter.release();
        this.stopPolling();
    }

    @Override
    public void onClientStopping() {
        this.stopPolling();
    }

    private synchronized void startPolling() {
        if (this.poller != null || !WINDOWS) {
            return;
        }

        this.poller = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "ChromaVisuals-MusicPoller");
            t.setDaemon(true);
            return t;
        });

        long generation=++pollGeneration;
        this.poller.scheduleWithFixedDelay(()->poll(generation), 0, 3, TimeUnit.SECONDS);
    }

    private synchronized void stopPolling() {
        ++pollGeneration;
        if (this.poller != null) {
            this.poller.shutdownNow();
            this.poller = null;
        }

        this.artist = "";
        this.title = "";
        this.playerName = "";
    }

    private void poll(long generation) {
        try {
            int index = source.index();
            Track track = index >= SOURCES.length - 1 || MediaSession.available()
                    ? null : detect(index, listWindows());
            synchronized(this) {
                if (pollGeneration != generation || source.index()!=index) return;
                artist=track==null?"":track.artist;
                title=track==null?"":track.title;
                playerName=track==null?"":track.player;
            }
        } catch (Exception ignored) {
            synchronized(this) {
                if (pollGeneration==generation) artist=title=playerName="";
            }
        }
    }

    private static List<String> listWindows() throws Exception {
        String script = "[Console]::OutputEncoding=[System.Text.Encoding]::UTF8;"
                + "Get-Process | Where-Object { $_.MainWindowTitle } | "
                + "ForEach-Object { $_.ProcessName + '|' + $_.MainWindowTitle }";

        ProcessBuilder builder = new ProcessBuilder("powershell", "-NoProfile", "-NonInteractive",
                "-ExecutionPolicy", "Bypass", "-Command", script);
        builder.redirectErrorStream(true);
        Process process = builder.start();

        List<String> lines = new ArrayList<>();

        try {
            if (!process.waitFor(8, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                return lines;
            }

            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (line.indexOf('|') > 0) {
                        lines.add(line);
                    }
                }
            }
        } finally {
            process.destroy();
        }

        return lines;
    }

    record Track(String artist, String title, String player) {
    }

    private static final String[] BROWSERS = {
            "chrome", "msedge", "firefox", "brave", "opera", "opera_gx", "vivaldi", "browser", "yandex"
    };

    private static boolean isBrowser(String process) {
        String p = process.toLowerCase(Locale.ROOT);
        for (String b : BROWSERS) {
            if (p.equals(b) || p.startsWith(b)) {
                return true;
            }
        }
        return false;
    }

    /** Убирает хвост вида " - Google Chrome" / " - Microsoft Edge". */
    static String stripBrowserSuffix(String title) {
        String[] suffixes = {"Google Chrome", "Microsoft Edge", "Mozilla Firefox", "Brave", "Opera", "Vivaldi",
                "Yandex", "Яндекс", "Яндекс Браузер"};
        String result = title.trim();

        for (int pass = 0; pass < 2; pass++) {
            for (String suffix : suffixes) {
                for (String sep : new String[]{" - ", " – ", " — "}) {
                    if (result.endsWith(sep + suffix)) {
                        result = result.substring(0, result.length() - sep.length() - suffix.length()).trim();
                    }
                }
            }
        }

        return result;
    }

    private static String[] splitFirst(String text, String... separators) {
        int best = -1;
        String bestSep = null;

        for (String sep : separators) {
            int i = text.indexOf(sep);
            if (i > 0 && (best < 0 || i < best)) {
                best = i;
                bestSep = sep;
            }
        }

        if (best < 0) {
            return new String[]{"", text.trim()};
        }

        return new String[]{text.substring(0, best).trim(), text.substring(best + bestSep.length()).trim()};
    }

    static Track parseSpotify(String title) {
        String t = title.trim();

        // Во время паузы Spotify показывает своё название вместо трека
        if (t.isEmpty() || t.equalsIgnoreCase("Spotify") || t.equalsIgnoreCase("Spotify Free")
                || t.equalsIgnoreCase("Spotify Premium") || t.equalsIgnoreCase("Spotify - Web Player")) {
            return null;
        }

        String[] parts = splitFirst(t, " - ", " – ", " — ");
        return new Track(parts[0], parts[1], "Spotify");
    }

    static Track parseYouTubeMusic(String title) {
        String t = stripBrowserSuffix(title);
        String marker = "YouTube Music";

        if (!t.contains(marker)) {
            return null;
        }

        for (String sep : new String[]{" - ", " – ", " — "}) {
            if (t.endsWith(sep + marker)) {
                t = t.substring(0, t.length() - sep.length() - marker.length()).trim();
            }
        }

        if (t.isEmpty() || t.equals(marker) || t.equalsIgnoreCase("Главная") || t.equalsIgnoreCase("Home")) {
            return null;
        }

        // Формат вкладки: "Трек • Исполнитель" либо просто "Трек"
        String[] parts = splitFirst(t, " • ");
        return parts[0].isEmpty()
                ? new Track("", parts[1], "YouTube Music")
                : new Track(parts[1], parts[0], "YouTube Music");
    }

    static Track parseYandex(String title) {
        String t = stripBrowserSuffix(title);
        String[] markers = {"Яндекс Музыка", "Яндекс.Музыка", "Yandex Music"};
        boolean found = false;

        for (String marker : markers) {
            if (t.contains(marker)) {
                found = true;

                for (String sep : new String[]{" - ", " – ", " — ", " • ", " | "}) {
                    if (t.endsWith(sep + marker)) {
                        t = t.substring(0, t.length() - sep.length() - marker.length()).trim();
                    }
                }

                if (t.equals(marker)) {
                    return null;
                }
            }
        }

        if (!found || t.isEmpty()) {
            return null;
        }

        String[] parts = splitFirst(t, " — ", " – ", " - ", " • ");
        return new Track(parts[0], parts[1], "Yandex Music");
    }

    static Track parseVlc(String title) {
        String suffix = " - VLC media player";

        if (!title.endsWith(suffix)) {
            return null;
        }

        String name = title.substring(0, title.length() - suffix.length()).trim();
        if (name.isEmpty() || name.equalsIgnoreCase("VLC media player")) {
            return null;
        }

        String[] parts = splitFirst(name, " - ", " – ", " — ");
        return new Track(parts[0], parts[1], "VLC");
    }

    static Track detect(int sourceIndex, List<String> windows) {
        for (String entry : windows) {
            int bar = entry.indexOf('|');
            String process = entry.substring(0, bar);
            String title = entry.substring(bar + 1);
            String p = process.toLowerCase(Locale.ROOT);
            Track track = null;

            // 0 - YouTube Music, 1 - Spotify, 2 - Яндекс Музыка, 3 - любой плеер
            if ((sourceIndex == 1 || sourceIndex == 3) && p.equals("spotify")) {
                track = parseSpotify(title);
            }

            if (track == null && (sourceIndex == 0 || sourceIndex == 3) && isBrowser(process)) {
                track = parseYouTubeMusic(title);
            }

            if (track == null && (sourceIndex == 2 || sourceIndex == 3)
                    && (isBrowser(process) || p.contains("yandex") || p.contains("яндекс"))) {
                track = parseYandex(title);
            }

            if (track == null && sourceIndex == 3 && p.equals("vlc")) {
                track = parseVlc(title);
            }

            if (track != null && !track.title().isEmpty()) {
                return track;
            }
        }

        return null;
    }

    private MediaSession.Track live() {
        int index = this.source.index();
        return index >= SOURCES.length - 1 ? null : MediaSession.pick(index);
    }

    private String title() {
        MediaSession.Track t = this.live();
        return t != null ? t.title() : MediaSession.available() ? "" : this.title;
    }

    private boolean showing(Minecraft mc) {
        if (this.source.index() >= SOURCES.length - 1) {
            return false;
        }

        // В открытом чате показываем и пустой виджет, чтобы его можно было перетащить
        return !this.title().isEmpty() || mc.screen instanceof ChatScreen;
    }

    private String line1() {
        String title = this.title();
        if (!title.isEmpty()) {
            MediaSession.Track t = this.live();
            return t != null && !t.playing() ? "❚❚ " + title : title;
        }
        return WINDOWS ? "Nothing playing" : "Windows only";
    }

    private String line2() {
        if (this.title().isEmpty()) {
            return SOURCES[Math.min(this.source.index(), SOURCES.length - 1)];
        }

        MediaSession.Track t = this.live();
        String player = t != null ? t.playerName() : this.playerName;
        String artist = t != null ? t.artist() : this.artist;
        if (artist.isEmpty()) {
            return player;
        }
        return artist + (player.isEmpty() ? "" : "  ·  " + player);
    }

    private static String time(long ms) {
        long s = Math.max(0L, ms / 1000L);
        return (s / 60) + ":" + String.format(Locale.ROOT, "%02d", s % 60);
    }

    @Override
    public void renderHud(GuiGraphicsExtractor g, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();

        if (mc.player == null || mc.options.hideGui || !ModConfig.hudEnabled || !this.showing(mc)) {
            return;
        }

        Font font = mc.font;
        int px = hudX();
        int py = hudY();
        int w = this.hudWidth();
        int h=this.hudHeight();
        if(w<70||h>HudViewport.logical(g.guiHeight(),hudScale()))return;
        int accent = 0xFF000000 | (ModConfig.menuAccentR << 16) | (ModConfig.menuAccentG << 8) | ModConfig.menuAccentB;

        float appear = net.developer.chromavisuals.client.HudStyle.appear("music_widget", true);
        net.developer.chromavisuals.client.HudStyle.panel(g, px, py, w, h, appear);

        // Обложка альбома слева; цвет обложки подкрашивает панель и полоску прогресса
        net.minecraft.resources.Identifier coverTex = this.coverTexture();
        int coverSize = coverTex != null ? h - 8 : 0;
        if (coverTex != null && w-coverSize>=60) {
            int coverColor = net.developer.chromavisuals.media.CoverArt.color();
            if (this.coverTint.get()) {
                accent = UiTheme.lerpColor(coverColor, 0xFFFFFFFF, 0.25f);
                UiTheme.rrect(g, px + 1, py + 1, w - 2, h - 2, 5, UiTheme.withAlpha(coverColor, 0.16f * appear));
            }
            g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, coverTex, px + 4, py + 4, 0f, 0f,
                    coverSize, coverSize, 128, 128, 128, 128, UiTheme.withAlpha(0xFFFFFFFF, appear));
            UiTheme.rrectBorder(g, px + 4, py + 4, coverSize, coverSize, 2, 0x30FFFFFF);
            px += coverSize + 4;
            w -= coverSize + 4;
        }

        // Эквалайзер: три столбика "прыгают", пока трек играет, и замирают на паузе
        MediaSession.Track live = this.live();
        boolean playing = live != null ? live.playing() : !this.title().isEmpty();
        boolean local=live!=null&&"ChromaVisuals".equals(live.appId());
        int eqX = px + 8;
        int eqBottom = py + 5 + font.lineHeight;
        boolean meter = net.developer.chromavisuals.media.AudioMeter.available();
        for (int i = 0; i < 3; i++) {
            float level=0.2f;
            if(playing&&local){
                level=0.2f+0.8f*(float)Math.sqrt(CooldownClock.unit(net.developer.chromavisuals.media.player.MusicPlayer.level()));
            } else if (playing&&meter) {
                // настоящая громкость: левый канал, общий пик, правый канал
                float v = i == 0 ? net.developer.chromavisuals.media.AudioMeter.left()
                        : i == 1 ? net.developer.chromavisuals.media.AudioMeter.peak() : net.developer.chromavisuals.media.AudioMeter.right();
                level = 0.2f + 0.8f * (float) Math.sqrt(v);
            }
            int bh = Math.max(2, Math.round((font.lineHeight - 1) * level));
            UiTheme.rrect(g, eqX + i * 3, eqBottom - bh, 2, bh, 1, accent);
        }

        int textX = px + 20;
        String l1 = fit(font, this.line1(), w - 26);
        String l2 = fit(font, this.line2(), w - 26);
        ModFont.draw(g, font, l1, textX, py + 5, this.color.argb(), false);
        ModFont.draw(g, font, l2, textX, py + 6 + font.lineHeight, 0xFFA4A9C0, false);

        // Полоска прогресса и время (только когда плеер сообщает позицию)
        MediaSession.Track t = this.live();
        if (t != null && t.hasTimeline()) {
            long pos = t.positionNow();
            String right = time(pos) + " / " + time(t.durationMs());
            int barY = py + h - 9;
            int timeW = Math.round(ModFont.width(font, right)*0.75f);
            int barX2 = px + w - 12 - timeW;
            float frac = Math.min(1.0f, (float) pos / (float) t.durationMs());

            if(barX2>px+8)net.developer.chromavisuals.client.HudStyle.bar(g,px+8,barY+2,barX2-px-8,3,frac,accent,appear);
            if(timeW>w-12)return;
            g.pose().pushMatrix();
            g.pose().translate(barX2 + 4, barY);
            g.pose().scale(0.75f, 0.75f);
            ModFont.draw(g, font, right, 0, 0, 0xFFA4A9C0, false);
            g.pose().popMatrix();
        }
    }

    private net.minecraft.resources.Identifier coverTexture() {
        if (!this.cover.get()) {
            return null;
        }
        return net.developer.chromavisuals.media.CoverArt.get(MediaSession.coverFile(this.live()));
    }

    private boolean hasProgress() {
        MediaSession.Track t = this.live();
        return t != null && t.hasTimeline();
    }

    private static String fit(Font font, String text, int maxWidth) {
        if(maxWidth<ModFont.width(font,"…"))return "";
        if (ModFont.width(font, text) <= maxWidth) {
            return text;
        }
        return ModFont.head(font, text, Math.max(0, maxWidth - ModFont.width(font, "…"))) + "…";
    }

    // ---- HudDraggable ----
    @Override
    public String hudLabel() {
        return this.name();
    }

    @Override
    public int hudX() {
        return HudViewport.clampPosition(Math.round(x.get()),Minecraft.getInstance().getWindow().getGuiScaledWidth(),hudWidth(),hudScale());
    }

    @Override
    public int hudY() {
        return HudViewport.clampPosition(Math.round(y.get()),Minecraft.getInstance().getWindow().getGuiScaledHeight(),hudHeight(),hudScale());
    }

    @Override
    public int hudWidth() {
        Minecraft mc = Minecraft.getInstance();
        int text = Math.max(ModFont.width(mc.font, this.line1()), ModFont.width(mc.font, this.line2()));
        int coverW = this.coverTexture() != null ? this.hudHeight() - 4 : 0;
        return Math.min(HudViewport.logical(mc.getWindow().getGuiScaledWidth(),hudScale()),Math.max(120,Math.min(MAX_WIDTH,text+28))+coverW);
    }

    @Override
    public int hudHeight() {
        return Minecraft.getInstance().font.lineHeight * 2 + 11 + (this.hasProgress() ? 8 : 0);
    }

    @Override
    public void setHudPosition(int newX, int newY) {
        this.x.set(newX);
        this.y.set(newY);
    }
}
