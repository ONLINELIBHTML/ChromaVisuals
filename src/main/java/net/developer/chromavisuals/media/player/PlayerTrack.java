package net.developer.chromavisuals.media.player;

import java.nio.file.Path;
import java.util.Locale;

/** Трек библиотеки (файл), радиостанция или трек из интернета (Audius). */
public final class PlayerTrack {

    public final Path file;
    public final String url;
    public final String title;
    public final String artist;
    public final String album;
    public final String extra;
    public volatile long durationMs;
    /** Для треков из интернета: id в каталоге и адрес обложки. */
    public final String onlineId;
    public final String coverUrl;
    private final String search;

    private PlayerTrack(Path file, String url, String title, String artist, String album, String extra, long durationMs) {
        this(file, url, title, artist, album, extra, durationMs, null, null);
    }

    private PlayerTrack(Path file, String url, String title, String artist, String album, String extra, long durationMs,
                        String onlineId, String coverUrl) {
        this.onlineId = onlineId;
        this.coverUrl = coverUrl == null ? "" : coverUrl;
        this.file = file;
        this.url = url;
        this.title = title == null ? "" : title;
        this.artist = artist == null ? "" : artist;
        this.album = album == null ? "" : album;
        this.extra = extra == null ? "" : extra;
        this.durationMs = durationMs;
        this.search = (this.title + " " + this.artist + " " + this.album + " " + this.extra).toLowerCase(Locale.ROOT);
    }

    public static PlayerTrack file(Path file, String title, String artist, String album, long durationMs) {
        return new PlayerTrack(file, null, title, artist, album, null, durationMs);
    }

    public static PlayerTrack radio(String url, String name, String country, String info) {
        return new PlayerTrack(null, url, name, country, "", info, 0);
    }

    public static PlayerTrack online(String id, String streamUrl, String title, String artist, String genre,
                                     long durationMs, String coverUrl) {
        return new PlayerTrack(null, streamUrl, title, artist, genre, null, durationMs, id, coverUrl);
    }

    public boolean isRadio() {
        return this.url != null && this.onlineId == null;
    }

    public boolean isOnline() {
        return this.onlineId != null;
    }

    public String id() {
        return this.isOnline() ? "audius:" + this.onlineId : this.isRadio() ? this.url : this.file.toString();
    }

    /** Все слова запроса есть в названии, исполнителе или альбоме. */
    public boolean matches(String[] words) {
        for (String w : words) {
            if (!w.isEmpty() && !this.search.contains(w)) {
                return false;
            }
        }
        return true;
    }

    String extension() {
        String name = this.file.getFileName().toString().toLowerCase(Locale.ROOT);
        int dot = name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot + 1);
    }
}
