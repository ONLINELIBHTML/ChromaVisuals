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
import net.developer.chromavisuals.media.player.RadioBrowser;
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

/** Встроенный плеер: библиотека, избранное, интернет-радио, поиск и панель управления. */
public class MusicPlayerScreen extends MenuScreenBase {

    private static final int TAB_LIBRARY = 0;
    private static final int TAB_ONLINE = 1;
    private static final int TAB_FAVORITES = 2;
    private static final int TAB_RADIO = 3;
    private static final String[] TAB_NAMES = {"Library", "Online", "Favorites", "Radio"};
    private static final int BAR_H = 66;
    private static final int MAX_ROWS = 1500;

    private static int tab = TAB_LIBRARY;
    private static String query = "";
    private static List<PlayerTrack> radioResults;
    private static String radioQuery;
    private static volatile String radioStatus = "";
    private static List<PlayerTrack> onlineResults;
    private static String onlineQuery;
    private static volatile String onlineStatus = "";
    private static boolean opened;

    private final Screen parent;
    private final Widgets.Button[] tabs = new Widgets.Button[TAB_NAMES.length];
    private TextField search;
    private List<PlayerTrack> shown = List.of();
    private List<PlayerTrack> builtFrom;
    private int builtFavorites = -1;
    private int builtTab = -1;

    public MusicPlayerScreen(Screen parent) {
        super("Music Player");
        this.parent = parent;
        MusicPlayer.ensureLoaded();
        if (!opened) {
            opened = true;
            // своей музыки нет: сразу показываем поиск в интернете
            if (MusicPlayer.library().isEmpty()) {
                tab = TAB_ONLINE;
            }
        }
    }

    @Override
    protected int preferredWidth() {
        return 600;
    }

    @Override
    protected int preferredHeight() {
        return 420;
    }

    @Override
    protected void build() {
        if (this.parent != null) {
            this.addFixed(new Widgets.IconButton(Widgets.Icon.BACK, false, this::goBack), this.winX + 10, this.winY + 8, 24, 24);
        }
        this.addFixed(new Widgets.IconButton(Widgets.Icon.CLOSE, true, this::onClose), this.winX + this.winW - 34, this.winY + 8, 24, 24);

        int x = this.winX + 14;
        int y = this.winY + HEADER_H + 10;
        int w = this.winW - 28;
        int tx = x;
        for (int i = 0; i < TAB_NAMES.length; i++) {
            int index = i;
            int tw = 66;
            this.tabs[i] = this.addFixed(new Widgets.Button(TAB_NAMES[i], Widgets.Button.NEUTRAL, () -> this.switchTab(index)),
                    tx, y, tw, 24);
            tx += tw + 6;
        }
        int buttonsW = 150;
        this.search = new TextField("Search songs, artists, stations").maxLength(64)
                .onChange(text -> {
                    query = text;
                    if (tab != TAB_RADIO && tab != TAB_ONLINE) {
                        this.fillList();
                    } else if (tab == TAB_ONLINE) {
                        this.builtTab = -1;
                    }
                })
                .onEnter(() -> {
                    if (tab == TAB_RADIO) {
                        this.searchRadio();
                    } else if (tab == TAB_ONLINE) {
                        this.searchOnline();
                    }
                });
        this.addField(this.search, tx + 4, y, w - (tx + 4 - x) - buttonsW - 6, 24);
        this.search.setValue(query);

        Widgets.Button folder = this.addFixed(new Widgets.Button("Folder", Widgets.Button.NEUTRAL, () -> {
            try {
                java.nio.file.Files.createDirectories(MusicPlayer.modFolder());
            } catch (Exception ignored) {
            }
            Util.getPlatform().openPath(MusicPlayer.modFolder());
        }), x + w - buttonsW, y, 72, 24);
        folder.tooltip("Opens the music folder of the mod. Put mp3, ogg or wav files there. Your system Music folder is read too");
        Widgets.Button rescan = this.addFixed(new Widgets.Button("Rescan", Widgets.Button.NEUTRAL, MusicPlayer::rescan),
                x + w - buttonsW + 78, y, 72, 24);
        rescan.tooltip("Look for new files in the music folders");

        int listTop = y + 24 + 10;
        int listBottom = this.winY + this.winH - BAR_H - 10;
        this.scroll.setBounds(x, listTop, w - 6, Math.max(40, listBottom - listTop));

        this.addFixed(new PlayerBar(), this.winX + 10, this.winY + this.winH - BAR_H - 4, this.winW - 20, BAR_H);

        this.refreshTabs();
        this.builtTab = -1;
        this.fillList();
    }

    private void goBack() {
        Minecraft.getInstance().setScreen(this.parent);
    }

    @Override
    protected void onEscape() {
        this.onClose();
    }

    private void switchTab(int index) {
        tab = index;
        this.refreshTabs();
        this.scroll.resetScroll();
        if (tab == TAB_RADIO && radioResults == null) {
            this.searchRadio();
        }
        if (tab == TAB_ONLINE && onlineResults == null) {
            this.searchOnline();
        }
        this.fillList();
    }

    private void refreshTabs() {
        for (int i = 0; i < TAB_NAMES.length; i++) {
            this.tabs[i].setStyle(i == tab ? Widgets.Button.PRIMARY : Widgets.Button.NEUTRAL);
        }
    }

    private void searchRadio() {
        String q = query;
        radioStatus = "Searching...";
        radioQuery = q;
        Thread t = new Thread(() -> {
            try {
                List<PlayerTrack> found = RadioBrowser.search(q);
                if (q.equals(radioQuery)) {
                    radioResults = found;
                    radioStatus = found.isEmpty() ? "No stations found" : "";
                }
            } catch (Exception e) {
                radioResults = List.of();
                radioStatus = "Radio catalog is not reachable: " + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
            }
            Minecraft.getInstance().execute(() -> {
                if (Minecraft.getInstance().screen == this) {
                    this.builtTab = -1;
                }
            });
        }, "ChromaVisuals-RadioSearch");
        t.setDaemon(true);
        t.start();
    }

    private void searchOnline() {
        String q = query;
        onlineStatus = "Searching...";
        onlineQuery = q;
        this.builtTab = -1;
        Thread t = new Thread(() -> {
            try {
                List<PlayerTrack> found = OnlineMusic.search(q);
                if (q.equals(onlineQuery)) {
                    onlineResults = found;
                    onlineStatus = found.isEmpty() ? "Nothing found" : "";
                }
            } catch (Exception e) {
                onlineResults = List.of();
                onlineStatus = "Music catalog is not reachable: " + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
            }
            Minecraft.getInstance().execute(() -> {
                if (Minecraft.getInstance().screen == this) {
                    this.builtTab = -1;
                }
            });
        }, "ChromaVisuals-OnlineSearch");
        t.setDaemon(true);
        t.start();
    }

    @Override
    protected void frameUpdate() {
        // библиотека сканируется в фоне: обновляем список, когда она меняется
        int fav = MusicPlayer.favoriteTracks().size() + MusicPlayer.favoriteStations().size() * 31;
        if (this.builtTab != tab || this.builtFrom != MusicPlayer.library() || this.builtFavorites != fav && tab == TAB_FAVORITES) {
            this.fillList();
        }
    }

    private void fillList() {
        this.builtTab = tab;
        this.builtFrom = MusicPlayer.library();
        this.builtFavorites = MusicPlayer.favoriteTracks().size() + MusicPlayer.favoriteStations().size() * 31;
        this.scroll.clear();
        int rowW = this.scroll.w - 8;
        int y = 0;

        if (tab == TAB_ONLINE) {
            if (onlineResults == null && onlineStatus.isEmpty()) {
                this.searchOnline();
            }
            String title = onlineQuery == null || onlineQuery.isBlank() ? "Trending this week" : "Results for \"" + onlineQuery + "\"";
            if (!query.equals(onlineQuery == null ? "" : onlineQuery)) {
                title += "  (press Enter to search)";
            }
            y = this.section(title, y, rowW);
            if (!onlineStatus.isEmpty()) {
                this.scroll.add(new Widgets.TextBlock(this.font, onlineStatus, rowW, UiTheme.TEXT_FAINT), 0, y);
            } else if (onlineResults != null) {
                y = this.rows(onlineResults, y, rowW);
                this.scroll.add(new Widgets.TextBlock(this.font, "Music by independent artists from Audius, streamed for free",
                        rowW, UiTheme.TEXT_FAINT), 0, y + 4);
            }
            return;
        }

        if (tab == TAB_RADIO) {
            List<PlayerTrack> favs = MusicPlayer.filter(MusicPlayer.favoriteStations(), query);
            if (!favs.isEmpty()) {
                y = this.section("Saved stations", y, rowW);
                y = this.rows(favs, y, rowW);
                y += 6;
            }
            y = this.section(query.isBlank() ? "Popular stations" : "Search results (press Enter to search)", y, rowW);
            if (!radioStatus.isEmpty()) {
                this.scroll.add(new Widgets.TextBlock(this.font, radioStatus, rowW, UiTheme.TEXT_FAINT), 0, y);
            } else if (radioResults != null) {
                this.rows(radioResults, y, rowW);
            }
            return;
        }

        List<PlayerTrack> base = tab == TAB_FAVORITES ? MusicPlayer.favoriteTracks() : MusicPlayer.library();
        this.shown = MusicPlayer.filter(base, query);
        if (this.shown.isEmpty()) {
            String text;
            if (MusicPlayer.scanning()) {
                text = "Scanning your music folders...";
            } else if (!query.isBlank()) {
                text = "Nothing found for \"" + query + "\"";
            } else if (tab == TAB_FAVORITES) {
                text = "No favorites yet. Click the heart next to a song to add it here.";
            } else {
                text = "No music found. Press Folder and put mp3, ogg or wav files there, or set your own folder in the Music Player settings. Then press Rescan.";
            }
            this.scroll.add(new Widgets.TextBlock(this.font, text, rowW, UiTheme.TEXT_FAINT), 0, 0);
            return;
        }
        this.rows(this.shown, 0, rowW);
    }

    private int section(String title, int y, int w) {
        this.scroll.add(new Widgets.Section(title, w), 0, y);
        return y + 20;
    }

    private int rows(List<PlayerTrack> list, int y, int w) {
        int count = Math.min(list.size(), MAX_ROWS);
        for (int i = 0; i < count; i++) {
            TrackRow row = new TrackRow(list, i, w);
            this.scroll.add(row, 0, y);
            y += row.h + 3;
        }
        if (list.size() > MAX_ROWS) {
            this.scroll.add(new Widgets.TextBlock(this.font, (list.size() - MAX_ROWS) + " more, use the search to find them",
                    w, UiTheme.TEXT_FAINT), 0, y);
            y += 14;
        }
        return y;
    }

    @Override
    protected void drawChrome(GuiGraphicsExtractor g, int mouseX, int mouseY, float dt) {
        int tx = this.winX + (this.parent != null ? 44 : 16);
        UiTheme.textBold(g, this.font, "Music Player", tx, this.winY + 16, UiTheme.TEXT);
        String count = MusicPlayer.scanning() ? "scanning..." : MusicPlayer.library().size() + " songs";
        int cw = ModFont.width(this.font, count) + 10;
        int cx = tx + UiTheme.widthBold(this.font, "Music Player") + 8;
        UiTheme.rrect(g, cx, this.winY + 14, cw, 14, 7, UiTheme.withAlpha(UiTheme.accent(), 0.28f));
        UiTheme.textCentered(g, this.font, count, cx + cw / 2, this.winY + 17, UiTheme.accentLight());
        UiTheme.fill(g, this.winX + 1, this.winY + HEADER_H, this.winX + this.winW - 1, this.winY + HEADER_H + 1, 0x1AFFFFFF);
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
            String dur = this.track.isRadio() ? this.track.artist : this.track.durationMs > 0 ? time(this.track.durationMs) : "";
            int dw = ModFont.width(font, dur);
            UiTheme.text(g, font, dur, right - dw, this.y + 10, UiTheme.TEXT_DIM);
            int textW = right - dw - 10 - textX;
            UiTheme.textFit(g, font, this.track.title, textX, this.y + 5, textW, isCurrent ? UiTheme.accentLight() : UiTheme.TEXT);
            String sub = this.track.isRadio() ? this.track.extra
                    : this.track.isOnline() ? this.track.artist + (this.track.album.isEmpty() ? "" : "  ·  " + this.track.album)
                    : this.track.artist + (this.track.album.isEmpty() ? "" : "  ·  " + this.track.album);
            if (sub.isBlank()) {
                sub = this.track.isRadio() ? "Radio" : "Unknown artist";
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

    // ------------------------------------------------------------------ панель управления

    private final class PlayerBar extends UiElement {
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

        private int centerX() {
            return this.x + this.w / 2;
        }

        private int seekX() {
            return this.x + 210;
        }

        private int seekW() {
            return this.w - 210 - 150;
        }

        private int volX() {
            return this.x + this.w - 108;
        }

        private int zoneAt(double mx, double my) {
            int cx = this.centerX();
            int by = this.y + 10;
            if (my >= by && my < by + 26) {
                if (Math.abs(mx - cx) <= 14) {
                    return ZONE_PLAY;
                }
                if (Math.abs(mx - (cx - 36)) <= 11) {
                    return ZONE_PREV;
                }
                if (Math.abs(mx - (cx + 36)) <= 11) {
                    return ZONE_NEXT;
                }
                if (Math.abs(mx - (cx - 70)) <= 11) {
                    return ZONE_SHUFFLE;
                }
                if (Math.abs(mx - (cx + 70)) <= 11) {
                    return ZONE_REPEAT;
                }
            }
            if (my >= this.y + 40 && my < this.y + 56 && mx >= this.seekX() - 4 && mx <= this.seekX() + this.seekW() + 4) {
                return ZONE_SEEK;
            }
            if (my >= this.y + 20 && my < this.y + 46 && mx >= this.volX() - 4 && mx <= this.volX() + 94) {
                return ZONE_VOLUME;
            }
            if (Math.abs(mx - (this.seekX() - 22)) <= 7 && Math.abs(my - (this.y + 22)) <= 7 && MusicPlayer.current() != null) {
                return ZONE_HEART;
            }
            return ZONE_NONE;
        }

        @Override
        public void render(GuiGraphicsExtractor g, Font font, float dt) {
            UiTheme.rrect(g, this.x, this.y, this.w, this.h, 10, 0xFF11131D);
            UiTheme.rrectBorder(g, this.x, this.y, this.w, this.h, 10, UiTheme.BORDER);

            PlayerTrack cur = MusicPlayer.current();
            String[] np = MusicPlayer.nowPlaying();
            int over = this.hovered ? this.zoneAt(this.mouseX, this.mouseY) : ZONE_NONE;

            // обложка и название
            int coverSize = this.h - 16;
            int cx0 = this.x + 8;
            Identifier cover = MusicPlayer.coverPath() != null ? CoverArt.get(MusicPlayer.coverPath()) : null;
            if (cover != null) {
                g.blit(RenderPipelines.GUI_TEXTURED, cover, cx0, this.y + 8, 0f, 0f, coverSize, coverSize, 128, 128, 128, 128, 0xFFFFFFFF);
            } else {
                UiTheme.rrect(g, cx0, this.y + 8, coverSize, coverSize, 6, UiTheme.withAlpha(UiTheme.accent(), 0.25f));
                UiTheme.textCentered(g, font, cur != null && cur.isRadio() ? "\u25CE" : "\u266B", cx0 + coverSize / 2,
                        this.y + 8 + coverSize / 2 - 4, UiTheme.accentLight());
            }
            int tx = cx0 + coverSize + 8;
            int tw = this.seekX() - 16 - tx - (cur != null ? 14 : 0);
            String status = MusicPlayer.status();
            if (np != null) {
                UiTheme.textFit(g, font, np[0], tx, this.y + 16, tw, UiTheme.TEXT);
                if (!status.isEmpty()) {
                    UiTheme.textFit(g, font, status, tx, this.y + 28, tw + 14,
                            status.startsWith("Can't") ? UiTheme.DANGER : UiTheme.TEXT_FAINT);
                } else {
                    UiTheme.textFit(g, font, np[1].isEmpty() ? "Unknown artist" : np[1], tx, this.y + 28, tw, UiTheme.TEXT_DIM);
                }
                boolean fav = MusicPlayer.isFavorite(cur);
                heart(g, this.seekX() - 22, this.y + 22, fav, over == ZONE_HEART);
            } else {
                UiTheme.textFit(g, font, "Nothing playing", tx, this.y + 16, tw, UiTheme.TEXT_DIM);
                UiTheme.textFit(g, font, "Pick a song", tx, this.y + 28, tw, UiTheme.TEXT_FAINT);
            }

            // кнопки
            int cx = this.centerX();
            int by = this.y + 23;
            UiTheme.rrect(g, cx - 13, by - 13, 26, 26, 13, over == ZONE_PLAY ? UiTheme.accentLight() : UiTheme.accent());
            if (MusicPlayer.isPlaying()) {
                UiTheme.fill(g, cx - 5, by - 6, cx - 2, by + 6, 0xFFFFFFFF);
                UiTheme.fill(g, cx + 2, by - 6, cx + 5, by + 6, 0xFFFFFFFF);
            } else {
                triangle(g, cx - 3, by, 10, 1, 0xFFFFFFFF);
            }
            int prevColor = over == ZONE_PREV ? UiTheme.TEXT : UiTheme.TEXT_DIM;
            UiTheme.fill(g, cx - 43, by - 5, cx - 41, by + 5, prevColor);
            triangle(g, cx - 41, by, 9, -1, prevColor);
            int nextColor = over == ZONE_NEXT ? UiTheme.TEXT : UiTheme.TEXT_DIM;
            triangle(g, cx + 32, by, 9, 1, nextColor);
            UiTheme.fill(g, cx + 41, by - 5, cx + 43, by + 5, nextColor);

            int sh = MusicPlayer.shuffle() ? UiTheme.accentLight() : over == ZONE_SHUFFLE ? UiTheme.TEXT : UiTheme.TEXT_FAINT;
            UiTheme.line(g, cx - 77, by - 4, cx - 63, by + 4, 1.5f, sh);
            UiTheme.line(g, cx - 77, by + 4, cx - 63, by - 4, 1.5f, sh);
            int rp = MusicPlayer.repeat() != MusicPlayer.REPEAT_OFF ? UiTheme.accentLight() : over == ZONE_REPEAT ? UiTheme.TEXT : UiTheme.TEXT_FAINT;
            UiTheme.rrectBorder(g, cx + 63, by - 5, 14, 10, 3, rp);
            UiTheme.fill(g, cx + 74, by - 7, cx + 76, by - 3, rp);
            if (MusicPlayer.repeat() == MusicPlayer.REPEAT_ONE) {
                UiTheme.textCentered(g, font, "1", cx + 70, by - 3, rp);
            }

            // полоса прокрутки трека
            int sx = this.seekX();
            int sw = this.seekW();
            int sy = this.y + 47;
            long dur = MusicPlayer.duration();
            long pos = MusicPlayer.position();
            boolean radio = cur != null && cur.isRadio();
            UiTheme.rrect(g, sx, sy, sw, 4, 2, UiTheme.TRACK);
            if (dur > 0 && !radio) {
                int filled = Math.round(sw * Math.min(1f, pos / (float) dur));
                UiTheme.rrect(g, sx, sy, Math.max(4, filled), 4, 2, UiTheme.accent());
                if (over == ZONE_SEEK || this.dragging == ZONE_SEEK) {
                    UiTheme.rrect(g, sx + filled - 4, sy - 2, 8, 8, 4, 0xFFFFFFFF);
                }
            } else if (radio) {
                float lvl = MusicPlayer.level();
                UiTheme.rrect(g, sx, sy, Math.max(4, Math.round(sw * lvl)), 4, 2, UiTheme.withAlpha(UiTheme.accent(), 0.8f));
            }
            String left = radio ? "LIVE" : time(pos);
            String rightText = radio ? "" : dur > 0 ? time(dur) : "";
            UiTheme.text(g, font, left, sx - ModFont.width(font, left) - 6, sy - 2, radio ? UiTheme.DANGER : UiTheme.TEXT_FAINT);
            UiTheme.text(g, font, rightText, sx + sw + 6, sy - 2, UiTheme.TEXT_FAINT);

            // громкость
            int vx = this.volX();
            int vy = this.y + 31;
            UiTheme.text(g, font, "\u266A", vx - 12, vy - 3, UiTheme.TEXT_DIM);
            UiTheme.rrect(g, vx, vy, 90, 4, 2, UiTheme.TRACK);
            int vol = Math.round(90 * MusicPlayer.volume());
            UiTheme.rrect(g, vx, vy, Math.max(4, vol), 4, 2, UiTheme.accentLight());
            if (over == ZONE_VOLUME || this.dragging == ZONE_VOLUME) {
                UiTheme.rrect(g, vx + vol - 4, vy - 2, 8, 8, 4, 0xFFFFFFFF);
                String pct = Math.round(MusicPlayer.volume() * 100) + "%";
                UiTheme.textCentered(g, font, pct, vx + 45, vy - 12, UiTheme.TEXT_DIM);
            }
        }

        private void dragTo(double mx) {
            if (this.dragging == ZONE_VOLUME) {
                MusicPlayer.setVolume((float) ((mx - this.volX()) / 90.0));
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
            if (this.dragging == ZONE_SEEK && MusicPlayer.duration() > 0) {
                float t = (float) ((mx - this.seekX()) / this.seekW());
                MusicPlayer.seek(Math.round(Math.max(0f, Math.min(1f, t)) * MusicPlayer.duration()));
            }
            if (this.dragging == ZONE_VOLUME) {
                MusicPlayer.save();
            }
            this.dragging = ZONE_NONE;
            return true;
        }
    }

    @Override
    public void removed() {
        super.removed();
        MusicPlayer.save();
    }

    static List<PlayerTrack> copy(List<PlayerTrack> l) {
        return new ArrayList<>(l);
    }
}
