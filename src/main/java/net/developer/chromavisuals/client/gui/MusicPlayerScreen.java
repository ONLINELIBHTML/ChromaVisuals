package net.developer.chromavisuals.client.gui;

import net.developer.chromavisuals.client.ModFont;
import net.developer.chromavisuals.client.gui.components.TextField;
import net.developer.chromavisuals.client.gui.components.UiElement;
import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.developer.chromavisuals.client.gui.components.Widgets;
import net.developer.chromavisuals.media.CoverArt;
import net.developer.chromavisuals.media.player.MusicPlayer;
import net.developer.chromavisuals.media.player.OnlineMusic;
import net.developer.chromavisuals.media.player.PlayerTrack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Встроенный плеер: слева разделы (главная, поиск в интернете, своя музыка, избранное, очередь),
 * в центре список треков, справа «Сейчас играет» с большой обложкой и управлением.
 */
public class MusicPlayerScreen extends MenuScreenBase {

    @Override
    protected int themeOverride() {
        return net.developer.chromavisuals.module.media.MusicPlayerModule.playerTheme();
    }

    @Override
    protected int accentOverride() {
        return net.developer.chromavisuals.module.media.MusicPlayerModule.playerColor();
    }


    private static final int PAGE_HOME = 0;
    private static final int PAGE_SEARCH = 1;
    private static final int PAGE_LIBRARY = 2;
    private static final int PAGE_FAVORITES = 3;
    private static final int PAGE_QUEUE = 4;
    private static final String[] PAGE_NAMES = {"Home", "Search", "My Music", "Favorites", "Queue"};
    private static final int SIDE_W = 118;
    private static final int NOW_W = 176;
    private static final int MAX_ROWS = 1500;

    private static int page = PAGE_HOME;
    private static String query = "";
    private static List<PlayerTrack> trending;
    private static volatile String trendingStatus = "";
    private static List<PlayerTrack> results;
    private static String resultsQuery;
    private static volatile String searchStatus = "";

    private final Screen parent;
    private TextField search;
    private int builtPage = -1;
    private Object builtFrom;
    private int builtFavorites = -1;
    private int builtQueue = -1;
    private int listX;
    private int listW;

    public MusicPlayerScreen(Screen parent) {
        super("Music Player");
        this.parent = parent;
        MusicPlayer.ensureLoaded();
    }

    @Override
    protected int preferredWidth() {
        return 660;
    }

    @Override
    protected int preferredHeight() {
        return 400;
    }

    @Override
    protected void build() {
        if (this.parent != null) {
            this.addFixed(new Widgets.IconButton(Widgets.Icon.BACK, false, this::goBack), this.winX + 8, this.winY + 6, 20, 20);
        }
        this.addFixed(new Widgets.IconButton(Widgets.Icon.CLOSE, true, this::onClose), this.winX + this.winW - 30, this.winY + 6, 20, 20);

        int top = this.winY + HEADER_H + 8;
        for (int i = 0; i < PAGE_NAMES.length; i++) {
            this.addFixed(new NavItem(i), this.winX + 8, top + i * 24, SIDE_W - 16, 22);
        }
        int by = this.winY + this.winH - 34;
        Widgets.Button folder = this.addFixed(new Widgets.Button("Folder", Widgets.Button.NEUTRAL, () -> {
            try {
                java.nio.file.Files.createDirectories(MusicPlayer.modFolder());
            } catch (Exception ignored) {
            }
            Util.getPlatform().openPath(MusicPlayer.modFolder());
        }), this.winX + 10, by, (SIDE_W - 26) / 2, 22);
        folder.tooltip("Opens the music folder of the mod. Put mp3, ogg or wav files there. Your system Music folder is read too");
        Widgets.Button rescan = this.addFixed(new Widgets.Button("Rescan", Widgets.Button.NEUTRAL, MusicPlayer::rescan),
                this.winX + 16 + (SIDE_W - 26) / 2, by, (SIDE_W - 26) / 2, 22);
        rescan.tooltip("Look for new files in the music folders");

        this.listX = this.winX + SIDE_W + 10;
        this.listW = this.winW - SIDE_W - NOW_W - 30;
        this.search = new TextField("Search any song or artist, any language").maxLength(64)
                .onChange(text -> {
                    query = text;
                    if (page == PAGE_LIBRARY || page == PAGE_FAVORITES || page == PAGE_QUEUE) {
                        this.fillList();
                    } else {
                        this.builtPage = -1;
                    }
                })
                .onEnter(() -> {
                    if (page == PAGE_HOME) {
                        page = PAGE_SEARCH;
                    }
                    if (page == PAGE_SEARCH) {
                        this.runSearch();
                    }
                });
        this.addField(this.search, this.listX, this.winY + HEADER_H + 8, this.listW, 22);
        this.search.setValue(query);

        int listTop = this.winY + HEADER_H + 8 + 22 + 8;
        this.scroll.setBounds(this.listX, listTop, this.listW - 6, this.winY + this.winH - 10 - listTop);

        this.addFixed(new NowPlaying(), this.winX + this.winW - NOW_W - 10, this.winY + HEADER_H + 8, NOW_W,
                this.winH - HEADER_H - 18);
        this.builtPage = -1;
        this.fillList();
    }

    private void goBack() {
        Minecraft.getInstance().setScreen(this.parent);
    }

    @Override
    protected void onEscape() {
        this.onClose();
    }

    private void open(int p) {
        page = p;
        this.scroll.resetScroll();
        this.builtPage = -1;
    }

    private static void loadTrending() {
        if (trending != null || "Loading...".equals(trendingStatus)) {
            return;
        }
        trendingStatus = "Loading...";
        Thread t = new Thread(() -> {
            try {
                trending = OnlineMusic.search("");
                trendingStatus = trending.isEmpty() ? "Nothing here right now" : "";
            } catch (Exception e) {
                trendingStatus = "Music catalog is not reachable: " + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
            }
        }, "ChromaVisuals-Trending");
        t.setDaemon(true);
        t.start();
    }

    private void runSearch() {
        String q = query.strip();
        if (q.isEmpty()) {
            return;
        }
        searchStatus = "Searching...";
        resultsQuery = q;
        results = null;
        this.builtPage = -1;
        Thread t = new Thread(() -> {
            try {
                List<PlayerTrack> found = OnlineMusic.search(q);
                if (q.equals(resultsQuery)) {
                    results = found;
                    searchStatus = found.isEmpty() ? "Nothing found for \"" + q + "\"" : "";
                }
            } catch (Exception e) {
                results = List.of();
                searchStatus = "Music catalog is not reachable: " + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
            }
        }, "ChromaVisuals-OnlineSearch");
        t.setDaemon(true);
        t.start();
    }

    @Override
    protected void frameUpdate() {
        Object from = switch (page) {
            case PAGE_HOME -> trending == null ? trendingStatus : trending;
            case PAGE_SEARCH -> results == null ? searchStatus : results;
            case PAGE_LIBRARY -> MusicPlayer.library();
            default -> null;
        };
        int fav = MusicPlayer.favoriteTracks().size();
        int q = MusicPlayer.queue().size() * 7919 + MusicPlayer.queueIndex();
        if (this.builtPage != page || from != this.builtFrom || page == PAGE_FAVORITES && fav != this.builtFavorites
                || page == PAGE_QUEUE && q != this.builtQueue) {
            this.fillList();
        }
    }

    private void fillList() {
        this.builtPage = page;
        this.builtFavorites = MusicPlayer.favoriteTracks().size();
        this.builtQueue = MusicPlayer.queue().size() * 7919 + MusicPlayer.queueIndex();
        this.scroll.clear();
        int rowW = this.scroll.w - 4;

        switch (page) {
            case PAGE_HOME -> {
                loadTrending();
                this.builtFrom = trending == null ? trendingStatus : trending;
                int y = this.section("Trending this week", 0, rowW);
                if (trending == null) {
                    this.note(trendingStatus, y, rowW);
                } else {
                    y = this.rows(trending, y, rowW);
                    this.note("Music by independent artists from Audius, streamed for free", y + 4, rowW);
                }
            }
            case PAGE_SEARCH -> {
                this.builtFrom = results == null ? searchStatus : results;
                if (resultsQuery == null) {
                    this.note("Type a song or an artist above and press Enter. Any language works: "
                            + "кино, Okean Elzy, 米津玄師, Bad Bunny...", 0, rowW);
                    return;
                }
                int y = this.section("Results for \"" + resultsQuery + "\"", 0, rowW);
                if (results == null || results.isEmpty()) {
                    this.note(searchStatus, y, rowW);
                } else {
                    this.rows(results, y, rowW);
                }
            }
            case PAGE_QUEUE -> {
                List<PlayerTrack> list = MusicPlayer.queue();
                int y = this.section("Up next", 0, rowW);
                if (list.isEmpty()) {
                    this.note("The queue is empty. Play any song and the list it came from becomes the queue.", y, rowW);
                } else {
                    this.rows(list, y, rowW);
                }
            }
            default -> {
                boolean favs = page == PAGE_FAVORITES;
                List<PlayerTrack> base = favs ? MusicPlayer.favoriteTracks() : MusicPlayer.library();
                this.builtFrom = favs ? null : MusicPlayer.library();
                List<PlayerTrack> shown = MusicPlayer.filter(base, query);
                int y = this.section(favs ? "Favorites" : "My music", 0, rowW);
                if (shown.isEmpty()) {
                    String text;
                    if (!favs && MusicPlayer.scanning()) {
                        text = "Scanning your music folders...";
                    } else if (!query.isBlank()) {
                        text = "Nothing found for \"" + query + "\"";
                    } else if (favs) {
                        text = "No favorites yet. Click the heart next to a song to add it here.";
                    } else {
                        text = "No music found. Press Folder and put mp3, ogg or wav files there, or set your own folder "
                                + "in the Music Player settings. Then press Rescan.";
                    }
                    this.note(text, y, rowW);
                    return;
                }
                this.rows(shown, y, rowW);
            }
        }
    }

    private int section(String title, int y, int w) {
        this.scroll.add(new Widgets.Section(title, w), 0, y);
        return y + 20;
    }

    private void note(String text, int y, int w) {
        if (text != null && !text.isEmpty()) {
            this.scroll.add(new Widgets.TextBlock(this.font, text, w, UiTheme.TEXT_FAINT), 0, y);
        }
    }

    private int rows(List<PlayerTrack> list, int y, int w) {
        int count = Math.min(list.size(), MAX_ROWS);
        for (int i = 0; i < count; i++) {
            TrackRow row = new TrackRow(list, i, w);
            this.scroll.add(row, 0, y);
            y += row.h + 3;
        }
        if (list.size() > MAX_ROWS) {
            this.note((list.size() - MAX_ROWS) + " more, use the search to find them", y, w);
            y += 14;
        }
        return y;
    }

    @Override
    protected void drawChrome(GuiGraphicsExtractor g, int mouseX, int mouseY, float dt) {
        int tx = this.winX + (this.parent != null ? 36 : 14);
        int ty = this.winY + (HEADER_H - this.font.lineHeight) / 2 + 1;
        UiTheme.textBold(g, this.font, "Music", tx, ty, UiTheme.TEXT);
        String count = MusicPlayer.scanning() ? "scanning..." : MusicPlayer.library().size() + " songs on PC";
        int cw = ModFont.width(this.font, count) + 10;
        int cx = tx + UiTheme.widthBold(this.font, "Music") + 8;
        UiTheme.rrect(g, cx, ty - 3, cw, 14, 7, UiTheme.withAlpha(UiTheme.accent(), 0.28f));
        UiTheme.textCentered(g, this.font, count, cx + cw / 2, ty, UiTheme.accentLight());
        // плеер пока в бете: метка в заголовке, подсказка при наведении
        String beta = "BETA";
        int bw = ModFont.width(this.font, beta) + 10;
        int bx = cx + cw + 6;
        UiTheme.rrect(g, bx, ty - 3, bw, 14, 7, UiTheme.withAlpha(UiTheme.WARNING, 0.25f));
        UiTheme.textCentered(g, this.font, beta, bx + bw / 2, ty, UiTheme.WARNING);
        String note = "The player is in beta: the online catalog is small for now, more sources are coming";
        int nx = bx + bw + 8;
        UiTheme.textFit(g, this.font, note, nx, ty, this.winX + this.winW - 40 - nx, UiTheme.TEXT_FAINT);
        UiTheme.fill(g, this.winX + 1, this.winY + HEADER_H, this.winX + this.winW - 1, this.winY + HEADER_H + 1, 0x1AFFFFFF);
        UiTheme.fill(g, this.winX + 1, this.winY + HEADER_H + 1, this.winX + SIDE_W, this.winY + this.winH - 1, 0x40080910);
        UiTheme.fill(g, this.winX + SIDE_W, this.winY + HEADER_H + 1, this.winX + SIDE_W + 1, this.winY + this.winH - 8, 0x14FFFFFF);
    }

    /** Пункт бокового меню плеера. */
    private final class NavItem extends UiElement {
        private final int index;

        NavItem(int index) {
            this.index = index;
        }

        @Override
        public void render(GuiGraphicsExtractor g, Font font, float dt) {
            boolean sel = page == this.index;
            if (sel) {
                UiTheme.rrect(g, this.x, this.y, this.w, this.h, 6, 0xFF1D1F30);
                UiTheme.rrectBorder(g, this.x, this.y, this.w, this.h, 6, UiTheme.BORDER);
                UiTheme.rrect(g, this.x, this.y + 3, 3, this.h - 6, 1, UiTheme.accent());
            } else if (this.hoverAnim > 0.01f) {
                UiTheme.rrect(g, this.x, this.y, this.w, this.h, 6, UiTheme.withAlpha(0xFFFFFFFF, 0.05f * this.hoverAnim));
            }
            int color = sel ? UiTheme.TEXT : UiTheme.lerpColor(UiTheme.TEXT_DIM, UiTheme.TEXT, this.hoverAnim);
            int icon = sel ? UiTheme.accentLight() : color;
            int cx = this.x + 14;
            int cy = this.y + this.h / 2;
            switch (this.index) {
                case PAGE_HOME -> {
                    UiTheme.line(g, cx - 5f, cy, cx, cy - 5f, 1.2f, icon);
                    UiTheme.line(g, cx, cy - 5f, cx + 5f, cy, 1.2f, icon);
                    UiTheme.rrectBorder(g, cx - 3, cy - 1, 7, 6, 1, icon);
                }
                case PAGE_SEARCH -> Widgets.drawIcon(g, Widgets.Icon.SEARCH, cx, cy, icon);
                case PAGE_LIBRARY -> UiTheme.text(g, font, "\u266B", cx - 3, cy - 4, icon);
                case PAGE_FAVORITES -> heart(g, cx, cy, sel, false);
                default -> {
                    UiTheme.fill(g, cx - 5, cy - 4, cx + 5, cy - 3, icon);
                    UiTheme.fill(g, cx - 5, cy, cx + 5, cy + 1, icon);
                    UiTheme.fill(g, cx - 5, cy + 4, cx + 2, cy + 5, icon);
                }
            }
            UiTheme.textFit(g, font, PAGE_NAMES[this.index], this.x + 26, this.y + (this.h - font.lineHeight) / 2 + 1,
                    this.w - 30, color);
        }

        @Override
        public boolean mouseClicked(double mx, double my, int button) {
            if (button != 0) {
                return false;
            }
            playClick();
            MusicPlayerScreen.this.open(this.index);
            return true;
        }
    }

    static String time(long ms) {
        long s = Math.max(0, ms / 1000);
        return s / 60 + ":" + String.format(Locale.ROOT, "%02d", s % 60);
    }

    // ------------------------------------------------------------------ рисование значков

    /** Треугольник «играть» вправо (или влево, dir = -1). */
    static void triangle(GuiGraphicsExtractor g, int x, int cy, int size, int dir, int color) {
        for (int i = 0; i < size; i++) {
            int half = Math.round((size - i) * 0.58f);
            int col = dir > 0 ? x + i : x + size - 1 - i;
            UiTheme.fill(g, col, cy - half, col + 1, cy + half, color);
        }
    }

    private static final Identifier HEART_EMPTY = Identifier.withDefaultNamespace("hud/heart/container");
    private static final Identifier HEART_FULL = Identifier.withDefaultNamespace("hud/heart/full");

    /** Ванильное сердце: полное в избранном, пустое (контур) иначе; при наведении контур ярче. */
    static void heart(GuiGraphicsExtractor g, int cx, int cy, boolean filled, boolean hover) {
        g.blitSprite(RenderPipelines.GUI_TEXTURED, HEART_EMPTY, cx - 5, cy - 5, 9, 9, hover || filled ? 0xFFFFFFFF : 0xA0FFFFFF);
        if (filled) {
            g.blitSprite(RenderPipelines.GUI_TEXTURED, HEART_FULL, cx - 5, cy - 5, 9, 9);
        }
    }

    // ------------------------------------------------------------------ строка трека

    private final class TrackRow extends UiElement {
        private final List<PlayerTrack> list;
        private final int index;
        private final PlayerTrack track;

        TrackRow(List<PlayerTrack> list, int index, int width) {
            this.list = list;
            this.index = index;
            this.track = list.get(index);
            this.size(width, 28);
        }

        private boolean overHeart(double mx) {
            return mx >= this.x + this.w - 28;
        }

        @Override
        public void render(GuiGraphicsExtractor g, Font font, float dt) {
            PlayerTrack cur = MusicPlayer.current();
            boolean isCurrent = cur != null && cur.id().equals(this.track.id());
            int fill = isCurrent ? UiTheme.withAlpha(UiTheme.accent(), 0.18f)
                    : UiTheme.lerpColor(UiTheme.CARD, UiTheme.CARD_HOVER, this.hoverAnim);
            UiTheme.rrect(g, this.x, this.y, this.w, this.h, 6, fill);
            if (isCurrent) {
                UiTheme.rrectBorder(g, this.x, this.y, this.w, this.h, 6, UiTheme.withAlpha(UiTheme.accent(), 0.6f));
            }

            // номер или «эквалайзер» у играющего
            int nx = this.x + 8;
            if (isCurrent && MusicPlayer.isPlaying()) {
                double t = System.nanoTime() / 1e9;
                for (int i = 0; i < 3; i++) {
                    int bh = 3 + Math.round(7 * (float) Math.abs(Math.sin(t * (5 + i * 1.6) + i)));
                    UiTheme.fill(g, nx + i * 4, this.y + 19 - bh, nx + i * 4 + 2, this.y + 19, UiTheme.accentLight());
                }
            } else {
                UiTheme.text(g, font, Integer.toString(this.index + 1), nx, this.y + 10, UiTheme.TEXT_FAINT);
            }

            int textX = this.x + 34;
            int right = this.x + this.w - 34;
            String dur = this.track.durationMs > 0 ? time(this.track.durationMs) : "";
            int dw = ModFont.width(font, dur);
            UiTheme.text(g, font, dur, right - dw, this.y + 10, UiTheme.TEXT_DIM);
            int textW = right - dw - 10 - textX;
            UiTheme.textFit(g, font, this.track.title, textX, this.y + 5, textW, isCurrent ? UiTheme.accentLight() : UiTheme.TEXT);
            String sub = this.track.artist + (this.track.album.isEmpty() ? "" : "  ·  " + this.track.album);
            if (sub.isBlank()) {
                sub = "Unknown artist";
            }
            UiTheme.textFit(g, font, sub, textX, this.y + 16, textW, UiTheme.TEXT_FAINT);

            boolean fav = MusicPlayer.isFavorite(this.track);
            boolean overHeart = this.hovered && this.overHeart(this.mouseX);
            heart(g, this.x + this.w - 16, this.y + 14, fav, overHeart);
        }

        @Override
        public boolean mouseClicked(double mx, double my, int button) {
            if (button != 0) {
                return false;
            }
            playClick();
            if (this.overHeart(mx)) {
                MusicPlayer.toggleFavorite(this.track);
                return true;
            }
            PlayerTrack cur = MusicPlayer.current();
            if (cur != null && cur.id().equals(this.track.id())) {
                MusicPlayer.togglePause();
            } else {
                MusicPlayer.playList(this.list, this.index);
            }
            return true;
        }
    }

    // ------------------------------------------------------------------ «Сейчас играет»

    private final class NowPlaying extends UiElement {
        private static final int ZONE_NONE = 0;
        private static final int ZONE_SHUFFLE = 1;
        private static final int ZONE_PREV = 2;
        private static final int ZONE_PLAY = 3;
        private static final int ZONE_NEXT = 4;
        private static final int ZONE_REPEAT = 5;
        private static final int ZONE_SEEK = 6;
        private static final int ZONE_VOLUME = 7;
        private static final int ZONE_HEART = 8;

        private int dragging = ZONE_NONE;
        private float dragSeek = -1f;

        private int coverSize() {
            return Math.min(this.w - 24, this.h - 150);
        }

        private int coverY() {
            return this.y + 12;
        }

        private int titleY() {
            return this.coverY() + this.coverSize() + 10;
        }

        private int seekY() {
            return this.titleY() + 34;
        }

        private int buttonsY() {
            return this.seekY() + 30;
        }

        private int volY() {
            return this.buttonsY() + 28;
        }

        private int barX() {
            return this.x + 12;
        }

        private int barW() {
            return this.w - 24;
        }

        private int zoneAt(double mx, double my) {
            int cx = this.x + this.w / 2;
            int by = this.buttonsY();
            if (Math.abs(my - by) <= 13) {
                if (Math.abs(mx - cx) <= 14) {
                    return ZONE_PLAY;
                }
                if (Math.abs(mx - (cx - 34)) <= 11) {
                    return ZONE_PREV;
                }
                if (Math.abs(mx - (cx + 34)) <= 11) {
                    return ZONE_NEXT;
                }
                if (Math.abs(mx - (cx - 64)) <= 11) {
                    return ZONE_SHUFFLE;
                }
                if (Math.abs(mx - (cx + 64)) <= 11) {
                    return ZONE_REPEAT;
                }
            }
            if (Math.abs(my - this.seekY()) <= 6 && mx >= this.barX() - 4 && mx <= this.barX() + this.barW() + 4) {
                return ZONE_SEEK;
            }
            if (Math.abs(my - this.volY()) <= 7 && mx >= this.barX() + 14 && mx <= this.barX() + this.barW() + 4) {
                return ZONE_VOLUME;
            }
            if (MusicPlayer.current() != null && mx >= this.x + this.w - 24 && Math.abs(my - (this.titleY() + 5)) <= 8) {
                return ZONE_HEART;
            }
            return ZONE_NONE;
        }

        @Override
        public void render(GuiGraphicsExtractor g, Font font, float dt) {
            UiTheme.rrect(g, this.x, this.y, this.w, this.h, 8, 0xC012141F);
            UiTheme.rrectBorder(g, this.x, this.y, this.w, this.h, 8, UiTheme.BORDER);

            PlayerTrack cur = MusicPlayer.current();
            String[] np = MusicPlayer.nowPlaying();
            int over = this.hovered ? this.zoneAt(this.mouseX, this.mouseY) : ZONE_NONE;

            // большая обложка
            int cs = this.coverSize();
            int cx0 = this.x + (this.w - cs) / 2;
            int cy0 = this.coverY();
            Identifier cover = MusicPlayer.coverPath() != null ? CoverArt.get(MusicPlayer.coverPath()) : null;
            if (cover != null) {
                g.blit(RenderPipelines.GUI_TEXTURED, cover, cx0, cy0, 0f, 0f, cs, cs, 128, 128, 128, 128, UiTheme.withAlpha(0xFFFFFFFF, UiTheme.fade));
            } else {
                // заглушка: градиент цвета темы и нота
                for (int i = 0; i < cs; i += 2) {
                    float t = i / (float) cs;
                    UiTheme.fill(g, cx0, cy0 + i, cx0 + cs, cy0 + Math.min(cs, i + 2),
                            UiTheme.lerpColor(UiTheme.withAlpha(UiTheme.accent(), 0.45f), 0xFF151826, t));
                }
                UiTheme.textCentered(g, font, "\u266B", cx0 + cs / 2, cy0 + cs / 2 - 4, UiTheme.accentLight());
            }
            UiTheme.rrectBorder(g, cx0, cy0, cs, cs, 6, UiTheme.BORDER);

            // название и исполнитель
            int tx = this.x + 12;
            int tw = this.w - 24 - (cur != null ? 18 : 0);
            String status = MusicPlayer.status();
            if (np != null) {
                UiTheme.textFit(g, font, np[0], tx, this.titleY(), tw, UiTheme.TEXT);
                if (!status.isEmpty()) {
                    UiTheme.textFit(g, font, status, tx, this.titleY() + 12, this.w - 24,
                            status.startsWith("Can't") ? UiTheme.DANGER : UiTheme.TEXT_FAINT);
                } else {
                    UiTheme.textFit(g, font, np[1].isEmpty() ? "Unknown artist" : np[1], tx, this.titleY() + 12, tw, UiTheme.TEXT_DIM);
                }
                heart(g, this.x + this.w - 16, this.titleY() + 5, MusicPlayer.isFavorite(cur), over == ZONE_HEART);
            } else {
                UiTheme.textFit(g, font, "Nothing playing", tx, this.titleY(), tw, UiTheme.TEXT_DIM);
                UiTheme.textFit(g, font, "Pick a song on the left", tx, this.titleY() + 12, tw, UiTheme.TEXT_FAINT);
            }

            // перемотка
            int sx = this.barX();
            int sw = this.barW();
            int sy = this.seekY();
            long dur = MusicPlayer.duration();
            long pos = this.dragSeek >= 0 ? Math.round(this.dragSeek * dur) : MusicPlayer.position();
            UiTheme.rrect(g, sx, sy - 2, sw, 4, 2, UiTheme.TRACK);
            if (dur > 0) {
                int filled = Math.round(sw * Math.min(1f, pos / (float) dur));
                UiTheme.rrect(g, sx, sy - 2, Math.max(4, filled), 4, 2, UiTheme.accent());
                if (over == ZONE_SEEK || this.dragging == ZONE_SEEK) {
                    UiTheme.rrect(g, sx + filled - 5, sy - 5, 10, 10, 5, 0xFFFFFFFF);
                }
            }
            UiTheme.text(g, font, time(pos), sx, sy + 6, UiTheme.TEXT_FAINT);
            String total = dur > 0 ? time(dur) : "";
            UiTheme.text(g, font, total, sx + sw - ModFont.width(font, total), sy + 6, UiTheme.TEXT_FAINT);

            // кнопки
            int cx = this.x + this.w / 2;
            int by = this.buttonsY();
            UiTheme.rrect(g, cx - 13, by - 13, 26, 26, 13, over == ZONE_PLAY ? UiTheme.accentLight() : UiTheme.accent());
            if (MusicPlayer.isPlaying()) {
                UiTheme.fill(g, cx - 5, by - 6, cx - 2, by + 6, 0xFFFFFFFF);
                UiTheme.fill(g, cx + 2, by - 6, cx + 5, by + 6, 0xFFFFFFFF);
            } else {
                triangle(g, cx - 3, by, 10, 1, 0xFFFFFFFF);
            }
            int prevColor = over == ZONE_PREV ? UiTheme.TEXT : UiTheme.TEXT_DIM;
            UiTheme.fill(g, cx - 41, by - 5, cx - 39, by + 5, prevColor);
            triangle(g, cx - 39, by, 9, -1, prevColor);
            int nextColor = over == ZONE_NEXT ? UiTheme.TEXT : UiTheme.TEXT_DIM;
            triangle(g, cx + 30, by, 9, 1, nextColor);
            UiTheme.fill(g, cx + 39, by - 5, cx + 41, by + 5, nextColor);
            int sh = MusicPlayer.shuffle() ? UiTheme.accentLight() : over == ZONE_SHUFFLE ? UiTheme.TEXT : UiTheme.TEXT_FAINT;
            UiTheme.line(g, cx - 71, by - 4, cx - 57, by + 4, 1.5f, sh);
            UiTheme.line(g, cx - 71, by + 4, cx - 57, by - 4, 1.5f, sh);
            int rp = MusicPlayer.repeat() != MusicPlayer.REPEAT_OFF ? UiTheme.accentLight() : over == ZONE_REPEAT ? UiTheme.TEXT : UiTheme.TEXT_FAINT;
            UiTheme.rrectBorder(g, cx + 57, by - 5, 14, 10, 3, rp);
            UiTheme.fill(g, cx + 68, by - 7, cx + 70, by - 3, rp);
            if (MusicPlayer.repeat() == MusicPlayer.REPEAT_ONE) {
                UiTheme.textCentered(g, font, "1", cx + 64, by - 3, rp);
            }

            // громкость
            int vy = this.volY();
            UiTheme.text(g, font, "\u266A", sx, vy - 4, UiTheme.TEXT_DIM);
            int vx = sx + 14;
            int vw = sw - 14;
            UiTheme.rrect(g, vx, vy - 2, vw, 4, 2, UiTheme.TRACK);
            int vol = Math.round(vw * MusicPlayer.volume());
            UiTheme.rrect(g, vx, vy - 2, Math.max(4, vol), 4, 2, UiTheme.accentLight());
            if (over == ZONE_VOLUME || this.dragging == ZONE_VOLUME) {
                UiTheme.rrect(g, vx + vol - 4, vy - 4, 8, 8, 4, 0xFFFFFFFF);
                String pct = Math.round(MusicPlayer.volume() * 100) + "%";
                UiTheme.textCentered(g, font, pct, vx + vw / 2, vy + 6, UiTheme.TEXT_DIM);
            }
        }

        private void dragTo(double mx) {
            float t = UiTheme.clamp01((float) ((mx - this.barX()) / this.barW()));
            if (this.dragging == ZONE_VOLUME) {
                MusicPlayer.setVolume(UiTheme.clamp01((float) ((mx - this.barX() - 14) / (this.barW() - 14))));
            } else if (this.dragging == ZONE_SEEK) {
                this.dragSeek = t;
            }
        }

        @Override
        public boolean mouseClicked(double mx, double my, int button) {
            if (button != 0) {
                return false;
            }
            int zone = this.zoneAt(mx, my);
            switch (zone) {
                case ZONE_PLAY -> MusicPlayer.togglePause();
                case ZONE_PREV -> MusicPlayer.previous();
                case ZONE_NEXT -> MusicPlayer.next();
                case ZONE_SHUFFLE -> MusicPlayer.toggleShuffle();
                case ZONE_REPEAT -> MusicPlayer.cycleRepeat();
                case ZONE_HEART -> MusicPlayer.toggleFavorite(MusicPlayer.current());
                case ZONE_SEEK, ZONE_VOLUME -> {
                    this.dragging = zone;
                    this.dragTo(mx);
                    return true;
                }
                default -> {
                    return false;
                }
            }
            playClick();
            return true;
        }

        @Override
        public boolean mouseDragged(double mx, double my, int button) {
            this.dragTo(mx);
            return this.dragging != ZONE_NONE;
        }

        @Override
        public boolean mouseReleased(double mx, double my, int button) {
            if (this.dragging == ZONE_SEEK && MusicPlayer.duration() > 0 && this.dragSeek >= 0) {
                MusicPlayer.seek(Math.round(this.dragSeek * MusicPlayer.duration()));
            }
            if (this.dragging == ZONE_VOLUME) {
                MusicPlayer.save();
            }
            this.dragSeek = -1f;
            this.dragging = ZONE_NONE;
            return true;
        }
    }

    @Override
    public void removed() {
        super.removed();
        MusicPlayer.save();
    }
}
