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
    private static final Map<String, PlayerTrack> favoriteOnline = Collections.synchronizedMap(new LinkedHashMap<>());
    private static volatile String extraFolder = "";
    private static volatile boolean systemFolder = true;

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
    private static volatile String coverPath;
    private static int failures;
    private static boolean loaded, scanAgain;
    private static SourceDataLine activeLine;
    private static Thread activeWorker;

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
        if(extra==null)extra="";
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
                volume=PlaybackMath.volume(o.get("volume").getAsFloat());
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
        final List<Path> scanFolders;
        synchronized(LOCK){
            if(scanning){scanAgain=true;return;}
            scanning=true;scanAgain=false;scanFolders=folders();
        }
        Thread t = new Thread(() -> {
            try {
                List<PlayerTrack> found = new ArrayList<>();
                Set<Path> seen = new LinkedHashSet<>();
                for(Path folder:scanFolders) {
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
                boolean again;
                synchronized(LOCK){scanning=false;again=scanAgain;scanAgain=false;}
                if(again)rescan();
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

    public static boolean isFavorite(PlayerTrack t) {
        if (t.isOnline()) {
            return favoriteOnline.containsKey(t.id());
        }
        return favorites.contains(t.id());
    }

    public static void toggleFavorite(PlayerTrack t) {
        if (t.isOnline()) {
            if (favoriteOnline.remove(t.id()) == null) {
                favoriteOnline.put(t.id(), t);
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
            failures=0;
            if(queue.isEmpty()){stop();return;}
            startCurrentLocked();
        }
    }

    public static void togglePause() {
        synchronized(LOCK) {
            if(current==null){List<PlayerTrack> lib=library;if(!lib.isEmpty())playList(lib,shuffle?RANDOM.nextInt(lib.size()):0);return;}
            if(paused&&!status.isEmpty()){startCurrentLocked();return;}
            paused=!paused;
            if(paused)level=0;
        }
    }

    private static void invalidateLocked() {
        generation++;
        SourceDataLine old=activeLine;
        Thread t=activeWorker;
        activeLine=null;activeWorker=null;
        if(t!=null&&t!=Thread.currentThread())t.interrupt();
        if(old!=null) {
            Thread close=new Thread(()->closeLine(old), "ChromaVisuals-MusicClose");
            close.setDaemon(true);close.start();
        }
    }
    private static void closeLine(SourceDataLine line) {
        try {line.stop();line.flush();line.close();}catch(RuntimeException ignored){}
    }
    public static void stop() {
        synchronized(LOCK) {
            invalidateLocked();current=null;
            paused=false;positionMs=durationMs=0;level=0;seekRequest=-1;status="";coverPath=null;
        }
    }

    public static void next(){advance(true,false,-1);}
    public static void previous() {
        synchronized(LOCK) {
            if(current!=null&&positionMs>3000){seek(0);return;}
            if(queue.isEmpty())return;
            if(shuffle&&!history.isEmpty())index=history.remove(history.size()-1);
            else index=Math.floorMod(index-1,queue.size());
            startCurrentLocked();
        }
    }
    private static void advance(boolean manual,boolean afterEnd,int expectedGen) {
        synchronized(LOCK) {
            if((expectedGen>=0&&expectedGen!=generation)||queue.isEmpty())return;
            if(afterEnd&&repeat==REPEAT_ONE&&!manual) {
                // same track
            } else if(shuffle&&queue.size()>1) {
                history.add(index);if(history.size()>200)history.remove(0);
                int n;do{n=RANDOM.nextInt(queue.size());}while(n==index);index=n;
            } else if(index+1<queue.size())index++;
            else if(repeat!=REPEAT_OFF||manual)index=0;
            else {stop();return;}
            startCurrentLocked();
        }
    }
    public static void seek(long ms) {
        synchronized(LOCK){
            if(current!=null)seekRequest=durationMs>0?Math.max(0,Math.min(ms,durationMs)):Math.max(0,ms);
        }
    }
    public static void setVolume(float v){volume=PlaybackMath.volume(v);}

    public static void toggleShuffle() {
        shuffle = !shuffle;
        save();
    }

    public static void cycleRepeat() {
        repeat = (repeat + 1) % 3;
        save();
    }

    // ------------------------------------------------------------------ состояние для интерфейса

    /** Очередь воспроизведения (копия) и номер играющего в ней. */
    public static List<PlayerTrack> queue() {
        synchronized (LOCK) {
            return new ArrayList<>(queue);
        }
    }

    public static int queueIndex() {
        synchronized (LOCK) {
            return index;
        }
    }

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
        return isPlaying()&&status.isEmpty()?level:0f;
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
        return new String[]{t.title, t.artist, t.album};
    }

    /** Трек для виджета музыки, текста песен и Discord. */
    public static MediaSession.Track asSession() {
        synchronized(LOCK){
            PlayerTrack t=current;
            return t==null?null:new MediaSession.Track("ChromaVisuals",t.artist,t.title,t.album,!paused&&status.isEmpty(),positionMs,durationMs,System.nanoTime(),true);
        }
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

    /** Caller holds LOCK; a generation owns exactly its worker, UI state and active line. */
    private static void startCurrentLocked() {
        if(index<0||index>=queue.size())return;
        invalidateLocked();
        PlayerTrack track=queue.get(index);
        int gen=generation;
        current=track;paused=false;positionMs=0;durationMs=track.durationMs;level=0;
        seekRequest=-1;status=track.isOnline()?"Connecting...":"";coverPath=null;
        Thread t=new Thread(()->playLoop(track,gen),"ChromaVisuals-MusicPlayer");
        activeWorker=t;t.setDaemon(true);t.start();
    }

    private static void playLoop(PlayerTrack track,int gen) {
        AudioDecoder decoder=null;SourceDataLine line=null;boolean finished=false;
        try {
            decoder=open(track);
            synchronized(LOCK){
                if(gen!=generation)return;
                track.durationMs=decoder.durationMs();durationMs=decoder.durationMs();
            }
            Thread cover=new Thread(()->loadCover(track,gen),"ChromaVisuals-Cover");
            cover.setDaemon(true);cover.start();
            int rate=decoder.sampleRate(),ch=decoder.channels();
            if(rate<=0||ch<=0||ch>8)throw new java.io.IOException("Unsupported PCM format");
            AudioFormat format=new AudioFormat(rate,16,ch,true,false);
            line=AudioSystem.getSourceDataLine(format);
            line.open(format,Math.max(1,rate/4)*ch*2);
            synchronized(LOCK){if(gen!=generation)return;activeLine=line;}
            line.start();
            synchronized(LOCK){if(gen!=generation)return;status="";}
            short[] samples=new short[8192];byte[] bytes=new byte[samples.length*2];
            long baseMs=0,baseFrames=line.getLongFramePosition();
            boolean stopped=false;
            while(gen==generation) {
                long seekTo;
                synchronized(LOCK){if(gen!=generation)break;seekTo=seekRequest;seekRequest=-1;}
                if(seekTo>=0&&decoder.seek(seekTo)) {
                    if(gen!=generation)break;
                    line.flush();baseMs=seekTo;baseFrames=line.getLongFramePosition();
                    synchronized(LOCK){if(gen!=generation)break;positionMs=seekTo;level=0;}
                }
                if(paused) {
                    if(!stopped){line.stop();stopped=true;}
                    synchronized(LOCK){if(gen!=generation)break;level=0;}
                    Thread.sleep(20);continue;
                }
                if(stopped){line.start();stopped=false;}
                int n=decoder.read(samples);
                if(gen!=generation)break;
                if(n<0){finished=true;break;}
                if(n==0){Thread.sleep(5);continue;}
                n=(n/ch)*ch;
                if(n==0)continue;
                float vol=volume*volume;int peak=0;
                for(int i=0;i<n;i++){
                    int v=Math.round(samples[i]*vol);
                    peak=Math.max(peak,Math.abs(v));
                    bytes[i*2]=(byte)v;bytes[i*2+1]=(byte)(v>>8);
                }
                if(gen!=generation)break;
                line.write(bytes,0,n*2);
                long pos=baseMs+(line.getLongFramePosition()-baseFrames)*1000L/rate;
                synchronized(LOCK){
                    if(gen!=generation)break;
                    failures=0;
                    level=paused?0f:PlaybackMath.followPeak(level,peak);
                    positionMs=durationMs>0?Math.max(0,Math.min(durationMs,pos)):Math.max(0,pos);
                }
            }
            if(finished&&gen==generation)line.drain();
        } catch(Exception ex) {
            synchronized(LOCK){
                if(gen==generation){
                    String msg=ex.getMessage()==null?ex.getClass().getSimpleName():ex.getMessage();
                    status="Can't play: "+msg;
                    failures++;finished=failures<(track.isOnline()?3:Math.max(3,queue.size()));
                    if(!finished)paused=true;
                }
            }
        } finally {
            if(line!=null)closeLine(line);
            if(decoder!=null)decoder.close();
            synchronized(LOCK) {
                if(gen==generation) {
                    if(activeLine==line)activeLine=null;
                    if(activeWorker==Thread.currentThread())activeWorker=null;
                    level=0;
                }
            }
        }
        if(finished)advance(false,true,gen);
    }

    private static int queueSize() {
        synchronized (LOCK) {
            return queue.size();
        }
    }

    private static void loadCover(PlayerTrack track,int gen) {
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
                        // обложка не больше 8 МБ: больше обложек не бывает, а огромный ответ забил бы диск
                        byte[] data = in.readNBytes(8 * 1024 * 1024 + 1);
                        if (data.length > 8 * 1024 * 1024) {
                            return;
                        }
                        Files.write(tmp, data);
                    }
                    Files.move(tmp, out, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                }
                publishCover(track,gen,out.toString());
                return;
            }
            Path side = track.file.getParent();
            for (String name : new String[]{"cover.jpg", "cover.png", "folder.jpg", "folder.png"}) {
                if (side != null && Files.isRegularFile(side.resolve(name))) {
                    publishCover(track,gen,side.resolve(name).toString());
                    return;
                }
            }
            if (Files.isRegularFile(out) || track.extension().equals("mp3") && TagReader.extractCover(track.file, out)) {
                publishCover(track,gen,out.toString());
            }
        } catch (Exception ignored) {
        }
    }
    private static void publishCover(PlayerTrack track,int gen,String file){
        synchronized(LOCK){
            if(gen!=generation||current!=track)return;
            coverPath=file;MediaSession.putCover(track.artist,track.title,file);
        }
    }
}
