package net.developer.chromavisuals.media;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;

/**
 * Что сейчас играет в системе и на какой секунде трек.
 *
 * Windows: системная панель медиа (Global System Media Transport Controls) - её заполняют Spotify,
 * Яндекс Музыка, браузеры (YouTube Music, VK, SoundCloud...), VLC, AIMP и другие. В отличие от заголовков
 * окон отсюда приходит не только название, но и позиция воспроизведения, без которой текст песни
 * нельзя синхронизировать.
 *
 * Работает один фоновый процесс Windows PowerShell 5.1 (только в нём есть доступ к WinRT), который
 * раз в ~0,5 с печатает состояние всех медиа-сессий. Игровой поток не ждёт ничего: читается последний
 * снимок. Процесс сам завершается, если игра закрылась (проверяет PID родителя).
 *
 * Пользователи: {@link #acquire()} / {@link #release()} - процесс живёт, пока он кому-то нужен.
 */
public final class MediaSession {

    public static final boolean WINDOWS = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows");

    /** Источники (одинаковы для виджета музыки и текста песен). */
    public static final int SOURCE_YOUTUBE_MUSIC = 0;
    public static final int SOURCE_SPOTIFY = 1;
    public static final int SOURCE_YANDEX = 2;
    public static final int SOURCE_ANY = 3;

    /** Снимок одной медиа-сессии. */
    public record Track(String appId, String artist, String title, String album, boolean playing,
                        long positionMs, long durationMs, long receivedNanos, boolean current) {

        /** Есть ли у сессии настоящая шкала времени (без неё синхронизация невозможна). */
        public boolean hasTimeline() {
            return this.durationMs > 0;
        }

        /** Позиция "сейчас" с учётом времени, прошедшего после снимка. */
        public long positionNow() {
            if (!this.playing) {
                return this.positionMs;
            }

            long elapsed=Math.max(0,(System.nanoTime()-receivedNanos)/1_000_000L);
            long pos=positionMs>Long.MAX_VALUE-elapsed?Long.MAX_VALUE:positionMs+elapsed;
            return this.durationMs > 0 ? Math.min(pos, this.durationMs) : pos;
        }

        public String key() {
            return this.artist + "\u0001" + this.title;
        }

        public String playerName() {
            String id = this.appId.toLowerCase(Locale.ROOT);

            if (id.contains("spotify")) {
                return "Spotify";
            }
            if (id.contains("yandex")) {
                return "Yandex Music";
            }
            if (id.contains("vlc")) {
                return "VLC";
            }
            if (id.contains("aimp")) {
                return "AIMP";
            }
            if (id.contains("chrome")) {
                return "Chrome";
            }
            if (id.contains("msedge")) {
                return "Edge";
            }
            if (id.contains("firefox")) {
                return "Firefox";
            }
            if (id.contains("opera")) {
                return "Opera";
            }
            if (id.contains("brave")) {
                return "Brave";
            }

            int bang = this.appId.indexOf('!');
            String name = bang > 0 ? this.appId.substring(0, bang) : this.appId;
            if (name.toLowerCase(Locale.ROOT).endsWith(".exe")) {
                name = name.substring(0, name.length() - 4);
            }
            return name;
        }

        boolean isBrowser() {
            String id = this.appId.toLowerCase(Locale.ROOT);
            return id.contains("chrome") || id.contains("msedge") || id.contains("firefox") || id.contains("opera")
                    || id.contains("brave") || id.contains("vivaldi") || id.contains("browser");
        }
    }

    private static final Object LOCK = new Object();
    private static int users;
    private static volatile Thread worker;
    private static volatile Process process;
    private static volatile List<Track> sessions = List.of();
    private static final java.util.Map<String, String> COVERS = new java.util.concurrent.ConcurrentHashMap<>();
    private static volatile long lastUpdateNanos;
    private static volatile boolean broken;

    private MediaSession() {
    }

    public static void acquire() {
        if (!WINDOWS) {
            return;
        }

        synchronized (LOCK) {
            users++;

            if (worker == null) {
                broken=false;lastUpdateNanos=0;
                worker = new Thread(MediaSession::run, "ChromaVisuals-MediaSession");
                worker.setDaemon(true);
                worker.start();
            }
        }
    }

    public static void release() {
        if (!WINDOWS) {
            return;
        }

        synchronized (LOCK) {
            users = Math.max(0, users - 1);

            if (users == 0) {
                stopWorker();
            }
        }
    }

    /** Остановка при закрытии игры. */
    public static void shutdown() {
        synchronized (LOCK) {
            users = 0;
            stopWorker();
        }
    }

    private static void stopWorker() {
        Thread t = worker;
        worker = null;

        Process p=process;
        process=null;
        if (p != null) {
            p.destroyForcibly();
        }

        if (t != null) {
            t.interrupt();
        }

        sessions=List.of();lastUpdateNanos=0;broken=false;
    }

    /** Данные свежие (процесс жив и отвечает). */
    public static boolean available() {
        return worker!=null&&!broken&&lastUpdateNanos!=0&&System.nanoTime()-lastUpdateNanos>=0&&System.nanoTime()-lastUpdateNanos<5_000_000_000L;
    }

    public static boolean isBroken() {
        return broken;
    }

    /** Лучшая сессия для источника: играющая важнее стоящей на паузе, затем текущая по мнению Windows. */
    public static Track pick(int source) {
        Track own = net.developer.chromavisuals.media.player.MusicPlayer.asSession();
        if (own != null && (own.playing() || !available())) {
            return own; // встроенный плеер важнее всего остального
        }
        return pickExternal(source);
    }

    public static Track pickExternal(int source) {
        if(!available())return null;

        Track best = null;
        int bestScore = Integer.MIN_VALUE;

        for (Track t : sessions) {
            if (t.title().isEmpty() || !matches(t, source)) {
                continue;
            }

            int score = (t.playing() ? 100 : 0) + (t.current() ? 10 : 0) + (t.hasTimeline() ? 1 : 0);

            if (score > bestScore) {
                bestScore = score;
                best = t;
            }
        }

        return best;
    }

    private static boolean matches(Track t, int source) {
        String id = t.appId().toLowerCase(Locale.ROOT);

        return switch (source) {
            case SOURCE_SPOTIFY -> id.contains("spotify");
            case SOURCE_YANDEX -> id.contains("yandex") || t.isBrowser();
            case SOURCE_YOUTUBE_MUSIC -> t.isBrowser() || id.contains("youtube");
            default -> true;
        };
    }

    /** Обложка для трека встроенного плеера. */
    public static void putCover(String artist, String title, String file) {
        COVERS.put(artist + "|" + title, file);
    }

    /** Путь к файлу обложки трека или null (обложки нет / ещё не получена). */
    public static String coverFile(Track t) {
        return t == null ? null : COVERS.get(t.artist() + "|" + t.title());
    }

    private static void run() {
        int failures = 0;

        while (worker == Thread.currentThread()) {
            long started = System.nanoTime();
            boolean gotData = runProcessOnce();

            if (worker != Thread.currentThread()) {
                break;
            }

            // Процесс упал сразу и ни разу не ответил - несколько попыток, потом считаем WinRT недоступным
            if (!gotData) {
                failures++;
                if (failures >= 3) {
                    synchronized(LOCK){if(worker==Thread.currentThread())broken=true;}
                }
            } else {
                failures = 0;
            }

            long lived = (System.nanoTime() - started) / 1_000_000L;
            try {
                Thread.sleep(lived < 5000 ? Math.min(30_000L, 2000L * failures + 1000L) : 1000L);
            } catch (InterruptedException e) {
                break;
            }
        }
    }

    private static boolean runProcessOnce() {
        boolean gotData = false;
        Process p = null;

        try {
            String script = SCRIPT.replace("__PID__", Long.toString(ProcessHandle.current().pid()));
            String encoded = Base64.getEncoder().encodeToString(script.getBytes(StandardCharsets.UTF_16LE));

            ProcessBuilder builder = new ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive",
                    "-ExecutionPolicy", "Bypass", "-WindowStyle", "Hidden", "-EncodedCommand", encoded);
            builder.redirectErrorStream(true);
            p=builder.start();
            synchronized(LOCK){if(worker!=Thread.currentThread())return false;process=p;}

            List<Track> batch = new ArrayList<>();

            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                String line;

                while ((line = reader.readLine()) != null) {
                    if (line.equals("E")) {
                        synchronized(LOCK){
                            if(worker!=Thread.currentThread())return false;
                            sessions=List.copyOf(batch);batch.clear();lastUpdateNanos=System.nanoTime();broken=false;gotData=true;
                        }
                    } else if (line.startsWith("A\u001F")) {
                        String[] f = line.split("\u001F", -1);
                        if (f.length >= 3) {
                            synchronized(LOCK){if(worker!=Thread.currentThread())return false;COVERS.put(f[1],f[2]);}
                        }
                    } else if (line.startsWith("S\u001F")) {
                        Track t = parse(line);
                        if (t != null && batch.size()<256) {
                            batch.add(t);
                        }
                    }
                }
            }
        } catch (Exception ignored) {
            // нет PowerShell или процесс был остановлен
        } finally {
            if (p != null) {
                p.destroyForcibly();
            }
            synchronized(LOCK){if(process==p){process=null;sessions=List.of();lastUpdateNanos=0;}}
        }

        return gotData;
    }

    static Track parse(String line) {
        String[] f = line.split("\u001F", -1);

        if (f.length < 10) {
            return null;
        }

        try {
            long position = Math.max(0L, Long.parseLong(f[3].trim()));
            long age = Long.parseLong(f[4].trim());
            long duration = Math.max(0L, Long.parseLong(f[5].trim()));
            boolean playing = f[2].trim().equalsIgnoreCase("Playing");

            // Позиция обновлена плеером age мс назад: при воспроизведении переносим её на момент снимка.
            // Слишком старые/кривые метки (до 1970 года и т.п.) игнорируем.
            if (playing && age > 0 && age < 6L * 3600_000L) {
                position=position>Long.MAX_VALUE-age?Long.MAX_VALUE:position+age;
            }
            if (duration > 0) {
                position = Math.min(position, duration);
            }

            return new Track(f[1].trim(), f[7].trim(), f[8].trim(), f[9].trim(), playing,
                    position, duration, System.nanoTime(), f[6].trim().equals("1"));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static final String SCRIPT = String.join("\n",
            "$ErrorActionPreference = 'SilentlyContinue'",
            "[Console]::OutputEncoding = [System.Text.Encoding]::UTF8",
            "Add-Type -AssemblyName System.Runtime.WindowsRuntime",
            "$asTaskGeneric = ([System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object { $_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1' })[0]",
            "function Await($op, $type) { $t = $asTaskGeneric.MakeGenericMethod($type).Invoke($null, @($op)); $null = $t.Wait(2000); if ($t.IsCompleted) { return $t.Result } return $null }",
            "$null = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager,Windows.Media.Control,ContentType=WindowsRuntime]",
            "$mgrType = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager]",
            "$propType = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties]",
            "$mgr = Await ($mgrType::RequestAsync()) $mgrType",
            "if ($null -eq $mgr) { exit 2 }",
            "$sep = [string][char]31",
            "$thumbDone = @{}",
            "$tmp = Join-Path $env:TEMP 'chromavisuals_covers'",
            "$null = New-Item -ItemType Directory -Force -Path $tmp",
            "$null = [Windows.Storage.Streams.DataReader,Windows.Storage.Streams,ContentType=WindowsRuntime]",
            "$rsType = [Windows.Storage.Streams.IRandomAccessStreamWithContentType]",
            "$parentPid = __PID__",
            "$i = 0",
            "while ($true) {",
            "  if (($i % 10) -eq 0 -and -not (Get-Process -Id $parentPid -ErrorAction SilentlyContinue)) { exit 0 }",
            "  $i++",
            "  $cur = $mgr.GetCurrentSession()",
            "  $curId = ''",
            "  if ($cur) { $curId = $cur.SourceAppUserModelId }",
            "  foreach ($s in $mgr.GetSessions()) {",
            "    $p = Await ($s.TryGetMediaPropertiesAsync()) $propType",
            "    if ($null -eq $p) { continue }",
            "    $tl = $s.GetTimelineProperties()",
            "    $pb = $s.GetPlaybackInfo()",
            "    $age = [int64]([DateTimeOffset]::Now - $tl.LastUpdatedTime).TotalMilliseconds",
            "    $isCur = 0",
            "    if ($s.SourceAppUserModelId -eq $curId) { $isCur = 1 }",
            "    $artist = ($p.Artist -replace '[\\r\\n\\x1F]', ' ')",
            "    $title = ($p.Title -replace '[\\r\\n\\x1F]', ' ')",
            "    $f = @('S', $s.SourceAppUserModelId, [string]$pb.PlaybackStatus, [int64]$tl.Position.TotalMilliseconds, $age, [int64]$tl.EndTime.TotalMilliseconds, $isCur, $artist, $title, ($p.AlbumTitle -replace '[\\r\\n\\x1F]', ' '))",
            "    [Console]::Out.WriteLine(($f -join $sep))",
            "    $key = $artist.Trim() + '|' + $title.Trim()",
            "    if ($p.Thumbnail -and $title -and -not $thumbDone.ContainsKey($key)) {",
            "      $thumbDone[$key] = 1",
            "      try {",
            "        $rs = Await ($p.Thumbnail.OpenReadAsync()) $rsType",
            "        if ($rs -and $rs.Size -gt 0) {",
            "          $size = [uint32]$rs.Size",
            "          $dr = New-Object Windows.Storage.Streams.DataReader($rs.GetInputStreamAt(0))",
            "          $null = Await ($dr.LoadAsync($size)) ([uint32])",
            "          $bytes = New-Object byte[] $size",
            "          $dr.ReadBytes($bytes)",
            "          $file = Join-Path $tmp ('c' + ([string]$key.GetHashCode()).Replace('-', 'n') + '.img')",
            "          [IO.File]::WriteAllBytes($file, $bytes)",
            "          [Console]::Out.WriteLine(('A' + $sep + $key + $sep + $file))",
            "          $rs.Dispose()",
            "        }",
            "      } catch {}",
            "    }",
            "  }",
            "  [Console]::Out.WriteLine('E')",
            "  [Console]::Out.Flush()",
            "  Start-Sleep -Milliseconds 450",
            "}");
}
