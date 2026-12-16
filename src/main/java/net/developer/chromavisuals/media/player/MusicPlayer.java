package net.developer.chromavisuals.media.player;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.developer.chromavisuals.config.SafeJsonFile;
import net.developer.chromavisuals.media.MediaSession;
import net.fabricmc.loader.api.FabricLoader;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.SourceDataLine;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Встроенный музыкальный плеер: библиотека из папок с музыкой, избранное, радио, очередь,
 * перемешивание и повтор. Звук идёт напрямую в аудиоустройство (javax.sound), мимо звукового
 * движка игры, поэтому громкость своя и не зависит от настроек звука Minecraft.
 */
public final class MusicPlayer {

    public static final int REPEAT_OFF = 0;
    public static final int REPEAT_ALL = 1;
    public static final int REPEAT_ONE = 2;
    private static final Set<String> EXTENSIONS = Set.of("mp3", "ogg", "wav", "aiff", "aif");

    private static final Object LOCK = new Object();
    private static final Random RANDOM = new Random();

    // библиотека
    private static volatile List<PlayerTrack> library = List.of();
    private static volatile boolean scanning;
    private static final Set<String> favorites = Collections.synchronizedSet(new LinkedHashSet<>());
    private static final Map<String, PlayerTrack> favoriteStations = Collections.synchronizedMap(new LinkedHashMap<>());
    private static final Map<String, PlayerTrack> favoriteOnline = Collections.synchronizedMap(new LinkedHashMap<>());
    private static String extraFolder = "";
    private static boolean systemFolder = true;

    // очередь и состояние
    private static List<PlayerTrack> queue = new ArrayList<>();
    private static int index = -1;
    private static final List<Integer> history = new ArrayList<>();
    private static volatile PlayerTrack current;
    private static volatile boolean paused;
    private static volatile boolean shuffle;
    private static volatile int repeat = REPEAT_ALL;
    private static volatile float volume = 0.6f;
    private static volatile long seekRequest = -1;
    private static volatile int generation;
    private static volatile long positionMs;
    private static volatile long durationMs;
    private static volatile float level;
    private static volatile String status = "";
    private static volatile String streamTitle = "";
    private static volatile String coverPath;
    private static int failures;
    private static boolean loaded;

    private MusicPlayer() {
    }

    // ------------------------------------------------------------------ папки и сохранение

    public static Path modFolder() {
        return FabricLoader.getInstance().getConfigDir().resolve("chromavisuals").resolve("music");
    }

    private static Path stateFile() {
        return FabricLoader.getInstance().getConfigDir().resolve("chromavisuals").resolve("music_player.json");
    }

    private static Path coverCache() {
        return FabricLoader.getInstance().getConfigDir().resolve("chromavisuals").resolve("cache").resolve("covers");
    }

    public static List<Path> folders() {
        List<Path> out = new ArrayList<>();
        out.add(modFolder());
        if (systemFolder) {
            Path home = Path.of(System.getProperty("user.home", "."));
            out.add(home.resolve("Music"));
        }
        if (extraFolder != null && !extraFolder.isBlank()) {
            try {
                out.add(Path.of(extraFolder.strip().replace("\"", "")));
            } catch (Exception ignored) {
                // кривой путь
            }
        }
        return out;
    }

    public static void configure(String extra, boolean useSystem) {
        boolean changed = !extra.equals(extraFolder) || useSystem != systemFolder;
        extraFolder = extra;
        systemFolder = useSystem;
        if (changed && loaded) {
            rescan();
        }
    }

    /** Загрузка состояния и первое сканирование (один раз, при первом открытии плеера). */
    public static void ensureLoaded() {
        synchronized (LOCK) {
            if (loaded) {
                return;
            }
            loaded = true;
        }
        try {
            Files.createDirectories(modFolder());
        } catch (Exception ignored) {
        }
        SafeJsonFile.load(stateFile(), text -> {
            JsonObject o = JsonParser.parseString(text).getAsJsonObject();
            if (o.has("volume")) {
                volume = Math.max(0f, Math.min(1f, o.get("volume").getAsFloat()));
            }
            if (o.has("shuffle")) {
                shuffle = o.get("shuffle").getAsBoolean();
            }
            if (o.has("repeat")) {
                repeat = Math.floorMod(o.get("repeat").getAsInt(), 3);
            }
            if (o.has("favorites")) {
                for (JsonElement e : o.getAsJsonArray("favorites")) {
                    favorites.add(e.getAsString());
                }
            }
            if (o.has("stations")) {
                for (JsonElement e : o.getAsJsonArray("stations")) {
                    JsonObject s = e.getAsJsonObject();
                    PlayerTrack t = PlayerTrack.radio(s.get("url").getAsString(), s.get("name").getAsString(),
                            s.has("country") ? s.get("country").getAsString() : "", s.has("info") ? s.get("info").getAsString() : "");
                    favoriteStations.put(t.url, t);
                }
            }
            if (o.has("online")) {
                for (JsonElement e : o.getAsJsonArray("online")) {
                    JsonObject s = e.getAsJsonObject();
                    String id = s.get("id").getAsString();
                    PlayerTrack t = PlayerTrack.online(id, OnlineMusic.streamUrl(id), str(s, "title"), str(s, "artist"),
                            str(s, "genre"), s.has("duration") ? s.get("duration").getAsLong() : 0, str(s, "cover"));
                    favoriteOnline.put(t.id(), t);
                }
            }
            return Boolean.TRUE;
        });
        rescan();
    }

    public static void save() {
        JsonObject o = new JsonObject();
        o.addProperty("volume", volume);
        o.addProperty("shuffle", shuffle);
        o.addProperty("repeat", repeat);
        JsonArray fav = new JsonArray();
        synchronized (favorites) {
            favorites.forEach(fav::add);
        }
        o.add("favorites", fav);
        JsonArray st = new JsonArray();
        synchronized (favoriteStations) {
            for (PlayerTrack t : favoriteStations.values()) {
                JsonObject s = new JsonObject();
                s.addProperty("url", t.url);
                s.addProperty("name", t.title);
                s.addProperty("country", t.artist);
                s.addProperty("info", t.extra);
                st.add(s);
            }
        }
        o.add("stations", st);
        JsonArray on = new JsonArray();
        synchronized (favoriteOnline) {
            for (PlayerTrack t : favoriteOnline.values()) {
                JsonObject s = new JsonObject();
                s.addProperty("id", t.onlineId);
                s.addProperty("title", t.title);
                s.addProperty("artist", t.artist);
                s.addProperty("genre", t.album);
                s.addProperty("duration", t.durationMs);
                s.addProperty("cover", t.coverUrl);
                on.add(s);
            }
        }
        o.add("online", on);
        SafeJsonFile.write(stateFile(), new com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(o));
    }

    private static String str(JsonObject o, String key) {
        return o.has(key) && !o.get(key).isJsonNull() ? o.get(key).getAsString() : "";
    }

    public static void rescan() {
        if (scanning) {
            return;
        }
        scanning = true;
        Thread t = new Thread(() -> {
            try {
                List<PlayerTrack> found = new ArrayList<>();
                Set<Path> seen = new LinkedHashSet<>();
                for (Path folder : folders()) {
                    if (!Files.isDirectory(folder)) {
                        continue;
                    }
                    try (Stream<Path> files = Files.walk(folder, 6)) {
                        files.filter(Files::isRegularFile).filter(MusicPlayer::supported).limit(5000).forEach(p -> {
                            Path real = p.toAbsolutePath().normalize();
                            if (seen.add(real) && found.size() < 5000) {
                                TagReader.Tags tags = TagReader.read(real);
                                found.add(PlayerTrack.file(real, tags.title(), tags.artist(), tags.album(), 0));
                            }
                        });
                    } catch (Exception ignored) {
                        // нет доступа к части папки
                    }
                }
                found.sort((a, b) -> {
                    int c = a.artist.compareToIgnoreCase(b.artist);
                    return c != 0 ? c : a.title.compareToIgnoreCase(b.title);
                });
                library = List.copyOf(found);
                // длительности досчитываем отдельно, список уже виден
                for (PlayerTrack track : found) {
                    try (AudioDecoder d = open(track)) {
                        track.durationMs = d.durationMs();
                    } catch (Exception ignored) {
                    }
                }
            } finally {
                scanning = false;
            }
        }, "ChromaVisuals-MusicScan");
        t.setDaemon(true);
        t.start();
    }

    private static boolean supported(Path p) {
        String n = p.getFileName().toString().toLowerCase(Locale.ROOT);
        int dot = n.lastIndexOf('.');
        return dot > 0 && EXTENSIONS.contains(n.substring(dot + 1));
    }

    // ------------------------------------------------------------------ библиотека

    public static List<PlayerTrack> library() {
        return library;
    }

    public static boolean scanning() {
        return scanning;
    }

    public static List<PlayerTrack> favoriteTracks() {
        List<PlayerTrack> out = new ArrayList<>();
        for (PlayerTrack t : library) {
            if (favorites.contains(t.id())) {
                out.add(t);
            }
        }
        synchronized (favoriteOnline) {
            out.addAll(favoriteOnline.values());
        }
        return out;
    }

    public static List<PlayerTrack> favoriteStations() {
        synchronized (favoriteStations) {
            return new ArrayList<>(favoriteStations.values());
        }
    }

    public static boolean isFavorite(PlayerTrack t) {
        if (t.isOnline()) {
            return favoriteOnline.containsKey(t.id());
        }
        return t.isRadio() ? favoriteStations.containsKey(t.url) : favorites.contains(t.id());
    }

    public static void toggleFavorite(PlayerTrack t) {
        if (t.isOnline()) {
            if (favoriteOnline.remove(t.id()) == null) {
                favoriteOnline.put(t.id(), t);
            }
        } else if (t.isRadio()) {
            if (favoriteStations.remove(t.url) == null) {
                favoriteStations.put(t.url, t);
            }
        } else if (!favorites.remove(t.id())) {
            favorites.add(t.id());
        }
        save();
    }

    public static List<PlayerTrack> filter(List<PlayerTrack> list, String query) {
        String q = query == null ? "" : query.strip().toLowerCase(Locale.ROOT);
        if (q.isEmpty()) {
            return list;
        }
        String[] words = q.split("\\s+");
        List<PlayerTrack> out = new ArrayList<>();
        for (PlayerTrack t : list) {
            if (t.matches(words)) {
                out.add(t);
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ управление

    /** Играть список, начиная с трека start. */
    public static void playList(List<PlayerTrack> list, int start) {
        synchronized (LOCK) {
            queue = new ArrayList<>(list);
            history.clear();
            index = Math.max(0, Math.min(start, queue.size() - 1));
            failures = 0;
        }
        startCurrent();
    }

    public static void togglePause() {
        if (current == null) {
            List<PlayerTrack> lib = library;
            if (!lib.isEmpty()) {
                playList(lib, shuffle ? RANDOM.nextInt(lib.size()) : 0);
            }
            return;
        }
        if (paused && !status.isEmpty()) {
            startCurrent(); // после ошибки «играть» пробует трек заново
            return;
        }
        paused = !paused;
    }

    public static void stop() {
        synchronized (LOCK) {
            generation++;
            current = null;
            paused = false;
            positionMs = 0;
            level = 0f;
        }
    }

    public static void next() {
        advance(true, false);
    }

    public static void previous() {
        if (current != null && !current.isRadio() && positionMs > 3000) {
            seek(0);
            return;
        }
        synchronized (LOCK) {
            if (queue.isEmpty()) {
                return;
            }
            if (shuffle && !history.isEmpty()) {
                index = history.remove(history.size() - 1);
            } else {
                index = Math.floorMod(index - 1, queue.size());
            }
        }
        startCurrent();
    }

    private static void advance(boolean manual, boolean afterEnd) {
        synchronized (LOCK) {
            if (queue.isEmpty()) {
                return;
            }
            if (afterEnd && repeat == REPEAT_ONE && !manual) {
                // тот же трек
            } else if (shuffle && queue.size() > 1) {
                history.add(index);
                if (history.size() > 200) {
                    history.remove(0);
                }
                int n;
                do {
                    n = RANDOM.nextInt(queue.size());
                } while (n == index);
                index = n;
            } else if (index + 1 < queue.size()) {
                index++;
            } else if (repeat != REPEAT_OFF || manual) {
                index = 0;
            } else {
                stop();
                return;
            }
        }
        startCurrent();
    }

    public static void seek(long ms) {
        if (current != null && !current.isRadio()) {
            seekRequest = Math.max(0, ms);
        }
    }

    public static void setVolume(float v) {
        volume = Math.max(0f, Math.min(1f, v));
    }

    public static void toggleShuffle() {
        shuffle = !shuffle;
        save();
    }

    public static void cycleRepeat() {
        repeat = (repeat + 1) % 3;
        save();
    }

    // ------------------------------------------------------------------ состояние для интерфейса

    public static PlayerTrack current() {
        return current;
    }

    public static boolean isPlaying() {
        return current != null && !paused;
    }

    public static boolean isPaused() {
        return paused;
    }

    public static boolean shuffle() {
        return shuffle;
    }

    public static int repeat() {
        return repeat;
    }

    public static float volume() {
        return volume;
    }

    public static long position() {
        return positionMs;
    }

    public static long duration() {
        return durationMs;
    }

    public static float level() {
        return level;
    }

    public static String status() {
        return status;
    }

    public static String coverPath() {
        return coverPath;
    }

    /** Название с учётом радио: для станции берём то, что сейчас играет в эфире. */
    public static String[] nowPlaying() {
        PlayerTrack t = current;
        if (t == null) {
            return null;
        }
        if (t.isRadio()) {
            String s = streamTitle;
            int dash = s.indexOf(" - ");
            if (dash > 0) {
                return new String[]{s.substring(dash + 3).strip(), s.substring(0, dash).strip(), t.title};
            }
            return new String[]{s.isEmpty() ? t.title : s, s.isEmpty() ? "Radio" : t.title, t.title};
        }
        return new String[]{t.title, t.artist, t.album};
    }

    /** Трек для виджета музыки, текста песен и Discord. */
    public static MediaSession.Track asSession() {
        String[] np = nowPlaying();
        if (np == null) {
            return null;
        }
        return new MediaSession.Track("ChromaVisuals", np[1], np[0], np[2], !paused, positionMs, durationMs,
                System.nanoTime(), true);
    }

    // ------------------------------------------------------------------ воспроизведение

    private static AudioDecoder open(PlayerTrack t) throws Exception {
        if (t.isOnline()) {
            String url = t.url;
            return new Mp3Decoder((from, len) -> OnlineMusic.open(url, from, len), t.durationMs);
        }
        return switch (t.extension()) {
            case "mp3" -> new Mp3Decoder(t.file);
            case "ogg" -> new OggDecoder(t.file);
            default -> new WavDecoder(t.file);
        };
    }

    private static AudioDecoder openRadio(PlayerTrack t) throws Exception {
        String url = t.url;
        HttpURLConnection c = null;
        for (int redirects = 0; redirects < 5; redirects++) {
            c = (HttpURLConnection) URI.create(url).toURL().openConnection();
            c.setConnectTimeout(6000);
            c.setReadTimeout(15000);
            c.setInstanceFollowRedirects(false);
            c.setRequestProperty("User-Agent", "ChromaVisuals");
            c.setRequestProperty("Icy-MetaData", "1");
            int code = c.getResponseCode();
            if (code / 100 == 3 && c.getHeaderField("Location") != null) {
                url = URI.create(url).resolve(c.getHeaderField("Location")).toString();
                c.disconnect();
                continue;
            }
            if (code != 200) {
                throw new Exception("HTTP " + code);
            }
            break;
        }
        int metaInt = 0;
        try {
            metaInt = Integer.parseInt(c.getHeaderField("icy-metaint").strip());
        } catch (Exception ignored) {
        }
        streamTitle = "";
        return new Mp3Decoder(new IcyStream(c.getInputStream(), metaInt, title -> streamTitle = title));
    }

    private static void startCurrent() {
        PlayerTrack track;
        int gen;
        synchronized (LOCK) {
            if (index < 0 || index >= queue.size()) {
                return;
            }
            track = queue.get(index);
            gen = ++generation;
            current = track;
            paused = false;
            positionMs = 0;
            durationMs = track.durationMs;
            seekRequest = -1;
            status = track.isRadio() || track.isOnline() ? "Connecting..." : "";
            coverPath = null;
        }
        Thread t = new Thread(() -> playLoop(track, gen), "ChromaVisuals-MusicPlayer");
        t.setDaemon(true);
        t.start();
    }

    private static void playLoop(PlayerTrack track, int gen) {
        AudioDecoder decoder = null;
        SourceDataLine line = null;
        boolean finished = false;
        try {
            decoder = track.isRadio() ? openRadio(track) : open(track);
            if (gen != generation) {
                return;
            }
            if (!track.isRadio()) {
                track.durationMs = decoder.durationMs();
                durationMs = decoder.durationMs();
                if (track.isOnline()) {
                    Thread cover = new Thread(() -> loadCover(track), "ChromaVisuals-Cover");
                    cover.setDaemon(true);
                    cover.start();
                } else {
                    loadCover(track);
                }
            }
            int rate = decoder.sampleRate();
            int ch = decoder.channels();
            AudioFormat format = new AudioFormat(rate, 16, ch, true, false);
            line = AudioSystem.getSourceDataLine(format);
            line.open(format, (rate / 4) * ch * 2); // ~250 мс буфера, кратно размеру кадра
            line.start();
            status = "";
            failures = 0;

            short[] samples = new short[8192];
            byte[] bytes = new byte[samples.length * 2];
            long baseMs = 0;
            long baseFrames = line.getLongFramePosition();
            boolean stopped = false;

            while (gen == generation) {
                if (paused) {
                    if (!stopped) {
                        line.stop();
                        stopped = true;
                    }
                    level = 0f;
                    Thread.sleep(20);
                    continue;
                }
                if (stopped) {
                    line.start();
                    stopped = false;
                }
                long seekTo = seekRequest;
                if (seekTo >= 0) {
                    seekRequest = -1;
                    if (decoder.seek(seekTo)) {
                        line.flush();
                        baseMs = seekTo;
                        baseFrames = line.getLongFramePosition();
                    }
                }
                int n = decoder.read(samples);
                if (n < 0) {
                    finished = true;
                    break;
                }
                float vol = volume * volume; // слух воспринимает громкость нелинейно
                int peak = 0;
                for (int i = 0; i < n; i++) {
                    int s = Math.round(samples[i] * vol);
                    int a = Math.abs(s);
                    if (a > peak) {
                        peak = a;
                    }
                    bytes[i * 2] = (byte) s;
                    bytes[i * 2 + 1] = (byte) (s >> 8);
                }
                level = level * 0.6f + Math.min(1f, peak / 32768f / Math.max(0.05f, vol)) * 0.4f;
                line.write(bytes, 0, n * 2);
                positionMs = baseMs + (line.getLongFramePosition() - baseFrames) * 1000L / rate;
            }
            if (finished && gen == generation) {
                line.drain();
            }
        } catch (Exception e) {
            if (gen == generation) {
                String msg = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
                status = "Can't play: " + msg;
                failures++;
                // у онлайн-треков ошибка обычно сетевая: не перебираем весь список
                finished = !track.isRadio() && failures < (track.isOnline() ? 3 : Math.max(3, queueSize()));
                if (track.isRadio() || !finished) {
                    paused = true; // дальше не пробуем: кнопка снова показывает «играть»
                }
            }
        } finally {
            if (line != null) {
                try {
                    line.stop();
                    line.close();
                } catch (Exception ignored) {
                }
            }
            if (decoder != null) {
                decoder.close();
            }
            level = 0f;
        }
        if (finished && gen == generation) {
            if (track.isRadio()) {
                // поток оборвался: переподключаемся
                startCurrent();
            } else {
                advance(false, true);
            }
        }
    }

    private static int queueSize() {
        synchronized (LOCK) {
            return queue.size();
        }
    }

    private static void loadCover(PlayerTrack track) {
        try {
            Path dir = coverCache();
            Path out = dir.resolve(Integer.toHexString(track.id().hashCode()) + ".img");
            if (track.isOnline()) {
                if (track.coverUrl.isEmpty()) {
                    return;
                }
                if (!Files.isRegularFile(out)) {
                    Files.createDirectories(dir);
                    Path tmp = dir.resolve(out.getFileName() + ".part");
                    try (java.io.InputStream in = OnlineMusic.open(track.coverUrl, 0, null)) {
                        Files.copy(in, tmp, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                    }
                    Files.move(tmp, out, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                }
                if (current != track) {
                    return;
                }
                coverPath = out.toString();
                MediaSession.putCover(track.artist, track.title, coverPath);
                return;
            }
            Path side = track.file.getParent();
            for (String name : new String[]{"cover.jpg", "cover.png", "folder.jpg", "folder.png"}) {
                if (side != null && Files.isRegularFile(side.resolve(name))) {
                    coverPath = side.resolve(name).toString();
                    MediaSession.putCover(track.artist, track.title, coverPath);
                    return;
                }
            }
            if (Files.isRegularFile(out) || track.extension().equals("mp3") && TagReader.extractCover(track.file, out)) {
                coverPath = out.toString();
                MediaSession.putCover(track.artist, track.title, coverPath);
            }
        } catch (Exception ignored) {
        }
    }
}
