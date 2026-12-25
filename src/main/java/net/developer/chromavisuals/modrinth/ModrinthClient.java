package net.developer.chromavisuals.modrinth;

import net.developer.chromavisuals.BuildInfo;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.SharedConstants;

import java.io.InputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

/**
 * Поиск и установка модов с Modrinth (официальный открытый API). Скачивает файл версии для
 * текущей версии игры и Fabric в папку mods вместе с обязательными зависимостями.
 * Новые моды подхватываются только после перезапуска игры.
 */
public final class ModrinthClient {

    private static final String API = "https://api.modrinth.com/v2";
    private static final String USER_AGENT = "ChromaVisuals/" + BuildInfo.VERSION + " (Minecraft mod, in-game mod browser)";
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NORMAL)
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    /** Что ищем: моды ставятся после перезапуска, ресурспаки и шейдеры включаются сразу. */
    public enum Kind {
        MOD("mod", "fabric"),
        RESOURCE_PACK("resourcepack", "minecraft"),
        SHADER("shader", "iris");

        final String type;
        final String loader;

        Kind(String type, String loader) {
            this.type = type;
            this.loader = loader;
        }
    }

    /** Мод из результатов поиска. */
    public record Project(String id, String slug, String title, String description, long downloads, String author) {
    }

    private ModrinthClient() {
    }

    public static String gameVersion() {
        return SharedConstants.getCurrentVersion().name();
    }

    public static Path modsFolder() {
        return FabricLoader.getInstance().getGameDir().resolve("mods");
    }

    private static JsonElement get(String url) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(20))
                .header("User-Agent", USER_AGENT)
                .GET()
                .build();
        HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (response.statusCode() != 200) {
            throw new IllegalStateException("HTTP " + response.statusCode());
        }
        return JsonParser.parseString(response.body());
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }

    /** Поиск модов для этой версии игры и Fabric. Пустой запрос - самые популярные. */
    public static CompletableFuture<List<Project>> search(String query) {
        return search(query, Kind.MOD);
    }

    /** Поиск модов, ресурспаков или шейдеров для этой версии игры. */
    public static CompletableFuture<List<Project>> search(String query, Kind kind) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                String facets = "[[\"versions:" + gameVersion() + "\"],[\"categories:" + kind.loader + "\"],[\"project_type:" + kind.type + "\"]]";
                String url = API + "/search?limit=30&index=" + (query.isBlank() ? "downloads" : "relevance")
                        + "&query=" + enc(query) + "&facets=" + enc(facets);
                JsonArray hits = get(url).getAsJsonObject().getAsJsonArray("hits");
                List<Project> out = new ArrayList<>();
                for (JsonElement e : hits) {
                    JsonObject o = e.getAsJsonObject();
                    out.add(new Project(str(o, "project_id"), str(o, "slug"), str(o, "title"), str(o, "description"),
                            o.has("downloads") ? o.get("downloads").getAsLong() : 0, str(o, "author")));
                }
                return out;
            } catch (Exception e) {
                throw new RuntimeException(e.getMessage(), e);
            }
        });
    }

    private static String str(JsonObject o, String key) {
        return o.has(key) && !o.get(key).isJsonNull() ? o.get(key).getAsString() : "";
    }

    /** Лучшая версия проекта для этой игры и Fabric или null. */
    private static JsonObject bestVersion(String projectId) throws Exception {
        return bestVersion(projectId, Kind.MOD);
    }

    private static JsonObject bestVersion(String projectId, Kind kind) throws Exception {
        String url = API + "/project/" + enc(projectId) + "/version?loaders=" + enc("[\"" + kind.loader + "\"]")
                + "&game_versions=" + enc("[\"" + gameVersion() + "\"]");
        JsonArray versions = get(url).getAsJsonArray();
        JsonObject fallback = null;
        for (JsonElement e : versions) {
            JsonObject v = e.getAsJsonObject();
            if ("release".equals(str(v, "version_type"))) {
                return v;
            }
            if (fallback == null) {
                fallback = v;
            }
        }
        return fallback;
    }

    /**
     * Ставит мод и его обязательные зависимости. Возвращает список имён скачанных файлов.
     * Уже лежащие в папке mods файлы не скачиваются повторно.
     */
    public static CompletableFuture<List<String>> install(String projectId) {
        return CompletableFuture.supplyAsync(() -> {
            List<String> done = new ArrayList<>();
            try {
                installRecursive(projectId, new HashSet<>(), done, 0);
            } catch (Exception e) {
                throw new RuntimeException(e.getMessage(), e);
            }
            return done;
        });
    }

    private static void installRecursive(String projectId, Set<String> seen, List<String> done, int depth) throws Exception {
        if (!seen.add(projectId) || depth > 3) {
            return;
        }
        // уже установленные моды (по id мода в Fabric) не трогаем
        JsonObject version = bestVersion(projectId);
        if (version == null) {
            if (depth == 0) {
                throw new IllegalStateException("No version for " + gameVersion() + " + Fabric");
            }
            return;
        }
        JsonArray files = version.getAsJsonArray("files");
        JsonObject file = null;
        for (JsonElement e : files) {
            JsonObject f = e.getAsJsonObject();
            if (file == null || f.has("primary") && f.get("primary").getAsBoolean()) {
                file = f;
            }
        }
        if (file == null) {
            return;
        }
        String name = safeName(str(file, "filename"));
        Path mods = modsFolder();
        Files.createDirectories(mods);
        Path target = mods.resolve(name).normalize();
        if (!target.startsWith(mods) || !name.endsWith(".jar")) {
            return;
        }
        if (!Files.exists(target)) {
            String url = str(file, "url");
            if (!url.startsWith("https://cdn.modrinth.com/")) {
                throw new IllegalStateException("Unexpected download host");
            }
            HttpRequest request = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofMinutes(2))
                    .header("User-Agent", USER_AGENT).GET().build();
            HttpResponse<InputStream> response = HTTP.send(request, HttpResponse.BodyHandlers.ofInputStream());
            if (response.statusCode() != 200) {
                throw new IllegalStateException("HTTP " + response.statusCode());
            }
            // сумма файла от Modrinth: битый или подменённый файл в папку mods не попадёт
            String expected = "";
            if (file.has("hashes") && file.get("hashes").isJsonObject()) {
                expected = str(file.getAsJsonObject("hashes"), "sha512").toLowerCase(java.util.Locale.ROOT);
            }
            if (!expected.matches("[0-9a-f]{128}")) {
                throw new IllegalStateException("No checksum for " + name);
            }
            Path tmp = mods.resolve(name + ".part");
            try {
                java.security.MessageDigest sha = java.security.MessageDigest.getInstance("SHA-512");
                try (InputStream in = new java.security.DigestInputStream(response.body(), sha)) {
                    Files.copy(in, tmp, StandardCopyOption.REPLACE_EXISTING);
                }
                if (!java.util.HexFormat.of().formatHex(sha.digest()).equals(expected)) {
                    throw new IllegalStateException("Checksum mismatch for " + name);
                }
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(tmp);
            }
            done.add(name);
        }
        if (version.has("dependencies")) {
            for (JsonElement e : version.getAsJsonArray("dependencies")) {
                JsonObject d = e.getAsJsonObject();
                String dep = str(d, "project_id");
                if ("required".equals(str(d, "dependency_type")) && !dep.isEmpty() && !isInstalled(dep)) {
                    installRecursive(dep, seen, done, depth + 1);
                }
            }
        }
    }

    /** Есть ли уже такой мод среди загруженных (по slug проекта, похожему на id мода). */
    private static boolean isInstalled(String projectId) {
        try {
            JsonObject p = get(API + "/project/" + enc(projectId)).getAsJsonObject();
            String slug = str(p, "slug").replace('-', '_');
            return FabricLoader.getInstance().isModLoaded(slug) || FabricLoader.getInstance().isModLoaded(str(p, "slug"));
        } catch (Exception e) {
            return false;
        }
    }

    /** Папка для ресурспаков или шейдеров. */
    public static Path packFolder(Kind kind) {
        return FabricLoader.getInstance().getGameDir().resolve(kind == Kind.SHADER ? "shaderpacks" : "resourcepacks");
    }

    /**
     * Скачивает ресурспак или шейдер (zip) с проверкой суммы. Возвращает имя файла.
     * Включает его уже вызывающий код в потоке игры (см. PackApplier).
     */
    public static CompletableFuture<String> installPack(String projectId, Kind kind) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                JsonObject version = bestVersion(projectId, kind);
                if (version == null) {
                    throw new IllegalStateException("No version for " + gameVersion());
                }
                JsonObject file = null;
                for (JsonElement e : version.getAsJsonArray("files")) {
                    JsonObject f = e.getAsJsonObject();
                    if (file == null || f.has("primary") && f.get("primary").getAsBoolean()) {
                        file = f;
                    }
                }
                if (file == null) {
                    throw new IllegalStateException("No file");
                }
                String name = safeName(str(file, "filename"));
                Path dir = packFolder(kind);
                Files.createDirectories(dir);
                Path target = dir.resolve(name).normalize();
                if (!target.startsWith(dir.normalize()) || !name.toLowerCase(java.util.Locale.ROOT).endsWith(".zip")) {
                    throw new IllegalStateException("Unexpected file " + name);
                }
                if (!Files.exists(target)) {
                    download(file, name, dir, target);
                }
                return name;
            } catch (Exception e) {
                throw new RuntimeException(e.getMessage(), e);
            }
        });
    }

    /** Скачивает файл версии с cdn.modrinth.com и сверяет SHA-512, потом кладёт на место. */
    private static void download(JsonObject file, String name, Path dir, Path target) throws Exception {
        String url = str(file, "url");
        if (!url.startsWith("https://cdn.modrinth.com/")) {
            throw new IllegalStateException("Unexpected download host");
        }
        String expected = "";
        if (file.has("hashes") && file.get("hashes").isJsonObject()) {
            expected = str(file.getAsJsonObject("hashes"), "sha512").toLowerCase(java.util.Locale.ROOT);
        }
        if (!expected.matches("[0-9a-f]{128}")) {
            throw new IllegalStateException("No checksum for " + name);
        }
        HttpRequest request = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofMinutes(3))
                .header("User-Agent", USER_AGENT).GET().build();
        HttpResponse<InputStream> response = HTTP.send(request, HttpResponse.BodyHandlers.ofInputStream());
        if (response.statusCode() != 200) {
            throw new IllegalStateException("HTTP " + response.statusCode());
        }
        Path tmp = dir.resolve(name + ".part");
        try {
            java.security.MessageDigest sha = java.security.MessageDigest.getInstance("SHA-512");
            try (InputStream in = new java.security.DigestInputStream(response.body(), sha)) {
                Files.copy(in, tmp, StandardCopyOption.REPLACE_EXISTING);
            }
            if (!java.util.HexFormat.of().formatHex(sha.digest()).equals(expected)) {
                throw new IllegalStateException("Checksum mismatch for " + name);
            }
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    /** id проектов Modrinth, чьи файлы лежат в папке mods (по SHA-1 файлов). */
    private static final Set<String> INSTALLED_PROJECTS = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private static volatile boolean scanned;

    /**
     * Один раз за запуск: считает SHA-1 всех jar в папке mods и спрашивает у Modrinth,
     * каким проектам они принадлежат. Так находятся моды, у которых id не совпадает со slug
     * (например, Xaero's Minimap: slug xaeros-minimap, id xaerominimap).
     */
    public static void scanInstalled() {
        if (scanned) {
            return;
        }
        scanned = true;
        CompletableFuture.runAsync(() -> {
            try (var stream = Files.list(modsFolder())) {
                JsonArray hashes = new JsonArray();
                for (Path file : stream.filter(f -> f.toString().endsWith(".jar")).toList()) {
                    java.security.MessageDigest sha1 = java.security.MessageDigest.getInstance("SHA-1");
                    try (InputStream in = Files.newInputStream(file)) {
                        byte[] buf = new byte[65536];
                        int n;
                        while ((n = in.read(buf)) > 0) {
                            sha1.update(buf, 0, n);
                        }
                    }
                    hashes.add(java.util.HexFormat.of().formatHex(sha1.digest()));
                }
                if (hashes.isEmpty()) {
                    return;
                }
                JsonObject body = new JsonObject();
                body.add("hashes", hashes);
                body.addProperty("algorithm", "sha1");
                HttpRequest request = HttpRequest.newBuilder(URI.create(API + "/version_files"))
                        .timeout(Duration.ofSeconds(20))
                        .header("User-Agent", USER_AGENT)
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
                        .build();
                HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                if (response.statusCode() != 200) {
                    return;
                }
                for (var e : JsonParser.parseString(response.body()).getAsJsonObject().entrySet()) {
                    if (e.getValue().isJsonObject()) {
                        INSTALLED_PROJECTS.add(str(e.getValue().getAsJsonObject(), "project_id"));
                    }
                }
            } catch (Exception ignored) {
                scanned = false; // нет сети: попробуем при следующем открытии
            }
        });
    }

    private static String norm(String s) {
        return s == null ? "" : s.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    /** Установлен ли мод: по файлам в папке mods, по id или по названию загруженного мода. */
    public static boolean loaded(Project p) {
        if (INSTALLED_PROJECTS.contains(p.id()) || loaded(p.slug())) {
            return true;
        }
        String title = norm(p.title());
        String slug = norm(p.slug());
        for (var mod : FabricLoader.getInstance().getAllMods()) {
            var meta = mod.getMetadata();
            String name = norm(meta.getName());
            String id = norm(meta.getId());
            if ((!title.isEmpty() && (title.equals(name) || title.equals(id))) || slug.equals(id) || slug.equals(name)) {
                return true;
            }
        }
        return false;
    }

    /** Загружен ли мод с таким slug в этой игре. */
    public static boolean loaded(String slug) {
        return FabricLoader.getInstance().isModLoaded(slug) || FabricLoader.getInstance().isModLoaded(slug.replace('-', '_'));
    }

    // имена с Modrinth бывают с цветовыми кодами (§8) и прочим, а Path на системе не в UTF-8 на них падает
    static String safeName(String raw) {
        String name = raw.replaceAll("§.", "").replaceAll("[^A-Za-z0-9 ._()+\\[\\]-]", "_").trim();
        while (name.startsWith(".")) name = name.substring(1);
        return name.isEmpty() ? "download" : name;
    }
}
