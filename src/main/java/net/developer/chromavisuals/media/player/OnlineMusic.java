package net.developer.chromavisuals.media.player;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * Поиск и потоковое воспроизведение через открытый каталог Audius (api.audius.co).
 * Музыку туда загружают сами исполнители, полные треки разрешено слушать бесплатно, ключ не нужен.
 */
public final class OnlineMusic {

    private static final String API = "https://api.audius.co/v1";
    private static final String APP = "app_name=ChromaVisuals";
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5))
            .followRedirects(HttpClient.Redirect.NORMAL).build();

    private OnlineMusic() {
    }

    /**
     * Пустой запрос: популярное за неделю. Иначе ищем сразу несколько вариантов: сам запрос,
     * его транслит (кириллица и латиница в обе стороны) и треки найденных исполнителей,
     * так что находится музыка на любом языке. Бросает исключение, если сервис недоступен.
     */
    public static List<PlayerTrack> search(String query) throws Exception {
        String q = query == null ? "" : query.strip();
        if (q.isEmpty()) {
            return parseTracks(get(API + "/tracks/trending?time=week&limit=60&" + APP));
        }
        java.util.LinkedHashMap<String, PlayerTrack> out = new java.util.LinkedHashMap<>();
        Exception first = null;
        java.util.LinkedHashSet<String> variants = new java.util.LinkedHashSet<>();
        variants.add(q);
        String latin = Translit.toLatin(q);
        if (!latin.equalsIgnoreCase(q)) {
            variants.add(latin);
        }
        String cyr = Translit.toCyrillic(q);
        if (!cyr.equalsIgnoreCase(q)) {
            variants.add(cyr);
        }
        for (String v : variants) {
            try {
                for (PlayerTrack t : parseTracks(get(API + "/tracks/search?limit=50&query=" + enc(v) + "&" + APP))) {
                    out.putIfAbsent(t.id(), t);
                }
            } catch (Exception e) {
                if (first == null) {
                    first = e;
                }
            }
        }
        // исполнители с таким именем: их треки тоже в выдачу
        try {
            JsonElement users = JsonParser.parseString(get(API + "/users/search?limit=3&query=" + enc(q) + "&" + APP))
                    .getAsJsonObject().get("data");
            int taken = 0;
            for (JsonElement e : users.getAsJsonArray()) {
                JsonObject u = e.getAsJsonObject();
                int count = u.has("track_count") && !u.get("track_count").isJsonNull() ? u.get("track_count").getAsInt() : 0;
                if (count <= 0 || taken >= 2) {
                    continue;
                }
                taken++;
                for (PlayerTrack t : parseTracks(get(API + "/users/" + enc(str(u, "id")) + "/tracks?limit=20&sort=plays&" + APP))) {
                    out.putIfAbsent(t.id(), t);
                }
            }
        } catch (Exception ignored) {
            // поиск исполнителей не обязателен
        }
        if (out.isEmpty() && first != null) {
            throw first;
        }
        return new ArrayList<>(out.values());
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }

    private static String get(String url) throws Exception {
        HttpRequest req = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(10))
                .header("User-Agent", "ChromaVisuals").header("Accept", "application/json").GET().build();
        HttpResponse<String> resp = HTTP.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (resp.statusCode() != 200) {
            throw new Exception("HTTP " + resp.statusCode());
        }
        return resp.body();
    }

    private static List<PlayerTrack> parseTracks(String body) {
        List<PlayerTrack> out = new ArrayList<>();
        for (JsonElement e : JsonParser.parseString(body).getAsJsonObject().getAsJsonArray("data")) {
            JsonObject o = e.getAsJsonObject();
            if (o.has("is_streamable") && !o.get("is_streamable").isJsonNull() && !o.get("is_streamable").getAsBoolean()) {
                continue;
            }
            String id = str(o, "id");
            if (id.isEmpty()) {
                continue;
            }
            String artist = "";
            if (o.has("user") && o.get("user").isJsonObject()) {
                artist = str(o.getAsJsonObject("user"), "name");
            }
            String cover = "";
            if (o.has("artwork") && o.get("artwork").isJsonObject()) {
                JsonObject art = o.getAsJsonObject("artwork");
                cover = str(art, "480x480");
                if (cover.isEmpty()) {
                    cover = str(art, "150x150");
                }
            }
            long dur = o.has("duration") && !o.get("duration").isJsonNull() ? o.get("duration").getAsLong() * 1000L : 0;
            out.add(PlayerTrack.online(id, streamUrl(id), str(o, "title"), artist, str(o, "genre"), dur, cover));
        }
        return out;
    }

    public static String streamUrl(String id) {
        return API + "/tracks/" + URLEncoder.encode(id, StandardCharsets.UTF_8) + "/stream?" + APP;
    }

    /** Поток трека с нужного байта (для перемотки). Длина всего файла пишется в length[0], если известна. */
    static InputStream open(String url, long fromByte, long[] length) throws Exception {
        HttpURLConnection c = null;
        for (int redirects = 0; redirects < 6; redirects++) {
            // только https: и сам адрес, и каждое перенаправление (без незашифрованного http и локальных файлов)
            if (!"https".equalsIgnoreCase(URI.create(url).getScheme())) {
                throw new Exception("Only https is allowed");
            }
            c = (HttpURLConnection) URI.create(url).toURL().openConnection();
            c.setConnectTimeout(8000);
            c.setReadTimeout(20000);
            c.setInstanceFollowRedirects(false);
            c.setRequestProperty("User-Agent", "ChromaVisuals");
            if (fromByte > 0) {
                c.setRequestProperty("Range", "bytes=" + fromByte + "-");
            }
            int code = c.getResponseCode();
            if (code / 100 == 3 && c.getHeaderField("Location") != null) {
                url = URI.create(url).resolve(c.getHeaderField("Location")).toString();
                c.disconnect();
                continue;
            }
            if (code != 200 && code != 206) {
                throw new Exception("HTTP " + code);
            }
            if (length != null) {
                length[0] = -1;
                String range = c.getHeaderField("Content-Range");
                if (code == 206 && range != null && range.contains("/")) {
                    try {
                        length[0] = Long.parseLong(range.substring(range.lastIndexOf('/') + 1).strip());
                    } catch (NumberFormatException ignored) {
                    }
                } else if (code == 200) {
                    length[0] = c.getContentLengthLong();
                }
            }
            if (fromByte > 0 && code == 200) {
                // сервер не умеет Range: пропускаем начало сами
                InputStream in = c.getInputStream();
                in.skipNBytes(fromByte);
                return in;
            }
            return c.getInputStream();
        }
        throw new Exception("Too many redirects");
    }

    private static String str(JsonObject o, String key) {
        return o.has(key) && !o.get(key).isJsonNull() && o.get(key).isJsonPrimitive() ? o.get(key).getAsString() : "";
    }
}
