package net.developer.chromavisuals.media;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Загрузка текста песни с LRCLIB (lrclib.net - открытая база синхронизированных текстов, без ключа API).
 * Запрос идёт в фоне, результат кэшируется в памяти и на диске (config/chromavisuals/lyrics), поэтому
 * повторное прослушивание песни не обращается в сеть.
 */
public final class LyricsProvider {

    public enum Status { LOADING, FOUND, NOT_FOUND, ERROR }

    public record Result(Status status, Lyrics lyrics) {
    }

    private static final Result LOADING = new Result(Status.LOADING, null);
    private static final String API = "https://lrclib.net/api/";

    private static final Map<String, Result> CACHE = new ConcurrentHashMap<>();
    private static final Map<String, Long> FAILED_AT = new ConcurrentHashMap<>();
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "ChromaVisuals-Lyrics");
        t.setDaemon(true);
        return t;
    });
    private static HttpClient client;

    private LyricsProvider() {
    }

    /** Текст для трека; при первом обращении запускает загрузку и возвращает LOADING. */
    public static Result get(String artist, String title, String album, long durationMs) {
        String cleanTitle = cleanTitle(title);
        String cleanArtist = cleanArtist(artist);
        String key = (cleanArtist + "\u0001" + cleanTitle).toLowerCase(Locale.ROOT);

        Result cached = CACHE.get(key);
        if (cached != null) {
            // после ошибки сети пробуем снова через 20 секунд, без перезапуска функции
            Long failedAt = FAILED_AT.get(key);
            if (cached.status() != Status.ERROR || failedAt == null || System.currentTimeMillis() - failedAt < 20_000L) {
                return cached;
            }
        }

        CACHE.put(key, LOADING);
        EXECUTOR.execute(() -> {
            Result r = load(cleanArtist, cleanTitle, album, durationMs, key);
            if (r.status() == Status.ERROR) {
                FAILED_AT.put(key, System.currentTimeMillis());
            } else {
                FAILED_AT.remove(key);
            }
            CACHE.put(key, r);
        });
        return LOADING;
    }

    /** Забыть неудачные попытки (например, после восстановления интернета). */
    public static void retryFailed() {
        CACHE.values().removeIf(r -> r.status() == Status.ERROR);
    }

    private static Result load(String artist, String title, String album, long durationMs, String key) {
        Path file = cacheFile(key);

        try {
            if (Files.isRegularFile(file)) {
                String text = Files.readString(file, StandardCharsets.UTF_8);
                return fromText(text, durationMs);
            }
        } catch (Exception ignored) {
            // битый кэш - загружаем заново
        }

        // Каждый способ поиска пробуем отдельно: сбой одного запроса не должен обрывать остальные
        JsonObject best = null;
        int failures = 0;
        int attempts = 0;

        // 1. Точное совпадение по исполнителю, названию, альбому и длине - самая верная версия текста
        if (!artist.isEmpty() && durationMs > 0) {
            attempts++;
            try {
                best = exact(artist, title, album, durationMs);
            } catch (Exception e) {
                failures++;
            }
        }
        // 2. Поиск по полям, 3. только первый исполнитель, 4. свободный запрос, 5. только название
        int comma = artist.indexOf(", ");
        String[][] tries = {
                {artist, title},
                {comma > 0 ? artist.substring(0, comma).trim() : null, title},
                {null, artist.isEmpty() ? null : artist + " " + title},
                {null, title}
        };
        for (int i = 0; i < tries.length && best == null; i++) {
            String a = tries[i][0];
            String q = tries[i][1];
            if (q == null || (i == 1 && a == null)) {
                continue;
            }
            attempts++;
            try {
                best = i < 2 ? search(a, q, durationMs) : searchQuery(q, durationMs);
            } catch (Exception e) {
                failures++;
            }
        }

        if (best == null) {
            return new Result(attempts > 0 && failures == attempts ? Status.ERROR : Status.NOT_FOUND, null);
        }

        String text = toCacheText(best);
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, text, StandardCharsets.UTF_8);
        } catch (Exception ignored) {
            // без кэша тоже работает
        }

        return fromText(text, durationMs);
    }

    private static JsonObject exact(String artist, String title, String album, long durationMs) throws Exception {
        String url = API + "get?artist_name=" + enc(artist) + "&track_name=" + enc(title)
                + (album == null || album.isBlank() ? "" : "&album_name=" + enc(album))
                + "&duration=" + Math.round(durationMs / 1000.0);
        JsonElement json = request(url);
        if (json == null || !json.isJsonObject()) {
            return null;
        }
        JsonArray one = new JsonArray();
        one.add(json);
        return best(one, durationMs);
    }

    private static String toCacheText(JsonObject o) {
        if (o.has("instrumental") && o.get("instrumental").getAsBoolean()) {
            return "#instrumental\n";
        }

        String synced = string(o, "syncedLyrics");
        if (!synced.isEmpty()) {
            return "#synced\n" + synced;
        }

        return "#plain\n" + string(o, "plainLyrics");
    }

    private static Result fromText(String text, long durationMs) {
        int nl = text.indexOf('\n');
        String type = nl < 0 ? text.trim() : text.substring(0, nl).trim();
        String body = nl < 0 ? "" : text.substring(nl + 1);

        return switch (type) {
            case "#instrumental" -> new Result(Status.FOUND, Lyrics.instrumental());
            case "#synced" -> new Result(Status.FOUND, Lyrics.parseLrc(body, durationMs));
            case "#plain" -> body.isBlank() ? new Result(Status.NOT_FOUND, null) : new Result(Status.FOUND, Lyrics.plain(body));
            default -> new Result(Status.NOT_FOUND, null);
        };
    }

    private static JsonObject search(String artist, String title, long durationMs) throws Exception {
        String url = API + "search?track_name=" + enc(title) + (artist.isEmpty() ? "" : "&artist_name=" + enc(artist));
        return best(request(url), durationMs);
    }

    private static JsonObject searchQuery(String query, long durationMs) throws Exception {
        return best(request(API + "search?q=" + enc(query)), durationMs);
    }

    private static JsonObject best(JsonElement json, long durationMs) {
        if (json == null || !json.isJsonArray()) {
            return null;
        }

        JsonArray array = json.getAsJsonArray();
        JsonObject best = null;
        double bestScore = Double.NEGATIVE_INFINITY;

        for (JsonElement e : array) {
            if (!e.isJsonObject()) {
                continue;
            }

            JsonObject o = e.getAsJsonObject();
            boolean synced = !string(o, "syncedLyrics").isEmpty();
            boolean plain = !string(o, "plainLyrics").isEmpty();
            boolean instrumental = o.has("instrumental") && o.get("instrumental").getAsBoolean();

            if (!synced && !plain && !instrumental) {
                continue;
            }

            double score = synced ? 100 : instrumental ? 40 : 30;

            if (durationMs > 0 && o.has("duration") && !o.get("duration").isJsonNull()) {
                double diff = Math.abs(o.get("duration").getAsDouble() - durationMs / 1000.0);
                // Чужая версия песни (другая длина) даёт сдвиг текста - сильно штрафуем
                score -= diff <= 2 ? 0 : diff <= 6 ? 25 : 80;
            }

            if (score > bestScore) {
                bestScore = score;
                best = o;
            }
        }

        return bestScore > 0 ? best : null;
    }

    private static JsonElement request(String url) throws Exception {
        if (client == null) {
            client = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(6))
                    .followRedirects(HttpClient.Redirect.NORMAL)
                    .build();
        }

        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(10))
                .header("User-Agent", "ChromaVisuals Minecraft mod (lyrics overlay)")
                .GET()
                .build();

        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));

        if (response.statusCode() == 404) {
            return null;
        }
        if (response.statusCode() / 100 != 2) {
            throw new IllegalStateException("HTTP " + response.statusCode());
        }

        return JsonParser.parseString(response.body());
    }

    /** Убирает "(Official Video)", "[Lyrics]", "- Remastered 2011" и т.п. из названия. */
    static String cleanTitle(String title) {
        String t = title.replaceAll("(?i)[(\\[][^)\\]]*(official|video|audio|lyric|visualizer|clip|клип|remaster|hd|4k|mv|live)[^)\\]]*[)\\]]", "");
        t = t.replaceAll("(?i)\\s+-\\s+(\\d{4}\\s+)?remaster(ed)?.*$", "");
        t = t.replaceAll("\\s+", " ").trim();
        return t.isEmpty() ? title.trim() : t;
    }

    /** "Artist - Topic" (YouTube) → "Artist", из нескольких исполнителей оставляет первого. */
    static String cleanArtist(String artist) {
        String a = artist.replaceAll("(?i)\\s+-\\s+topic$", "").trim();
        a = a.replaceAll("\\s+(?i:feat\\.?|ft\\.?)\\s.*$", "").trim();
        return a.isEmpty() ? artist.trim() : a;
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }

    private static String string(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e == null || e.isJsonNull() ? "" : e.getAsString();
    }

    private static Path cacheFile(String key) {
        String name;
        try {
            byte[] hash = MessageDigest.getInstance("SHA-1").digest(key.getBytes(StandardCharsets.UTF_8));
            name = HexFormat.of().formatHex(hash, 0, 10);
        } catch (Exception e) {
            name = Integer.toHexString(key.hashCode());
        }

        return FabricLoader.getInstance().getConfigDir().resolve("chromavisuals").resolve("lyrics").resolve(name + ".lrc");
    }
}
