package net.developer.chromavisuals.media.player;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/** Поиск станций в открытом каталоге radio-browser.info (только MP3-потоки). */
public final class RadioBrowser {

    private static final String[] HOSTS = {"de1.api.radio-browser.info", "fi1.api.radio-browser.info",
            "de2.api.radio-browser.info", "all.api.radio-browser.info"};
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5))
            .followRedirects(HttpClient.Redirect.NORMAL).build();

    private RadioBrowser() {
    }

    /** Пустой запрос: самые популярные станции. Бросает исключение, если каталог недоступен. */
    public static List<PlayerTrack> search(String query) throws Exception {
        String q = query == null ? "" : query.strip();
        String path = "/json/stations/search?codec=MP3&hidebroken=true&order=clickcount&reverse=true&limit=60"
                + (q.isEmpty() ? "" : "&name=" + URLEncoder.encode(q, StandardCharsets.UTF_8));
        Exception last = null;
        for (String host : HOSTS) {
            try {
                HttpRequest req = HttpRequest.newBuilder(URI.create("https://" + host + path))
                        .timeout(Duration.ofSeconds(8)).header("User-Agent", "ChromaVisuals").GET().build();
                HttpResponse<String> resp = HTTP.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                if (resp.statusCode() != 200) {
                    last = new Exception("HTTP " + resp.statusCode());
                    continue;
                }
                List<PlayerTrack> out = new ArrayList<>();
                for (JsonElement e : JsonParser.parseString(resp.body()).getAsJsonArray()) {
                    JsonObject o = e.getAsJsonObject();
                    String url = str(o, "url_resolved");
                    if (url.isEmpty()) {
                        url = str(o, "url");
                    }
                    if (url.isEmpty() || url.endsWith(".m3u8")) {
                        continue;
                    }
                    String name = str(o, "name").strip();
                    String country = str(o, "countrycode");
                    String tags = str(o, "tags");
                    int bitrate = o.has("bitrate") && !o.get("bitrate").isJsonNull() ? o.get("bitrate").getAsInt() : 0;
                    String info = (bitrate > 0 ? bitrate + " kbps" : "") + (tags.isEmpty() ? "" : "  ·  "
                            + (tags.length() > 40 ? tags.substring(0, 40) + "…" : tags));
                    out.add(PlayerTrack.radio(url, name.isEmpty() ? url : name, country, info));
                }
                return out;
            } catch (Exception e) {
                last = e;
            }
        }
        throw last == null ? new Exception("No catalog server") : last;
    }

    private static String str(JsonObject o, String key) {
        return o.has(key) && !o.get(key).isJsonNull() ? o.get(key).getAsString() : "";
    }
}
