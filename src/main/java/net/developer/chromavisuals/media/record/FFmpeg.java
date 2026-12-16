package net.developer.chromavisuals.media.record;

import net.developer.chromavisuals.media.MediaSession;
import net.fabricmc.loader.api.FabricLoader;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Поиск FFmpeg, его загрузка (Windows: сборка BtbN с GitHub, проверка SHA-256) и выбор кодировщика.
 * Порядок поиска: config/chromavisuals/ffmpeg → PATH.
 */
public final class FFmpeg {

    private static final String RELEASE = "https://github.com/BtbN/FFmpeg-Builds/releases/download/latest/";
    private static final String ZIP = "ffmpeg-master-latest-win64-gpl-shared.zip";

    /** Ход загрузки 0..1, или -1 если загрузка не идёт. */
    public static volatile float downloadProgress = -1f;
    public static volatile String downloadError;

    private static volatile String cachedPath;
    private static volatile String cachedEncoder;
    private static volatile String cachedEncoderFor;

    private FFmpeg() {
    }

    public static Path localDir() {
        return FabricLoader.getInstance().getConfigDir().resolve("chromavisuals").resolve("ffmpeg");
    }

    private static Path localExe() {
        return localDir().resolve(MediaSession.WINDOWS ? "ffmpeg.exe" : "ffmpeg");
    }

    /** Путь к работающему ffmpeg или null. Медленно (запускает процесс) - только вне потока рендера. */
    public static String find() {
        String c = cachedPath;
        if (c != null) {
            return c;
        }
        List<String> candidates = new ArrayList<>();
        if (Files.isRegularFile(localExe())) {
            candidates.add(localExe().toAbsolutePath().toString());
        }
        candidates.add("ffmpeg");
        for (String cand : candidates) {
            if (works(cand)) {
                cachedPath = cand;
                return cand;
            }
        }
        return null;
    }

    private static boolean works(String exe) {
        try {
            Process p = new ProcessBuilder(exe, "-hide_banner", "-version").redirectErrorStream(true).start();
            p.getInputStream().transferTo(OutputStream.nullOutputStream());
            return p.waitFor(10, TimeUnit.SECONDS) && p.exitValue() == 0;
        } catch (Exception e) {
            return false;
        }
    }

    public static boolean canDownload() {
        return MediaSession.WINDOWS;
    }

    /** Источник сборки: архив и файл с его SHA-256. */
    private record Source(String zip, String checksums, String name) {
    }

    /**
     * Откуда качать, по порядку. Если первый источник недоступен (ссылка сменилась, GitHub заблокирован
     * провайдером и т.п.), пробуем следующий.
     */
    private static final List<Source> SOURCES = List.of(
            new Source(RELEASE + ZIP, RELEASE + "checksums.sha256", ZIP),
            new Source(RELEASE + "ffmpeg-master-latest-win64-gpl.zip", RELEASE + "checksums.sha256", "ffmpeg-master-latest-win64-gpl.zip"),
            new Source("https://www.gyan.dev/ffmpeg/builds/ffmpeg-release-essentials.zip",
                    "https://www.gyan.dev/ffmpeg/builds/ffmpeg-release-essentials.zip.sha256", null));

    /** Скачивает FFmpeg в config/chromavisuals/ffmpeg (Windows). Блокирующий вызов. */
    public static boolean download() {
        downloadError = null;
        StringBuilder errors = new StringBuilder();
        for (Source source : SOURCES) {
            try {
                if (downloadFrom(source)) {
                    downloadError = null;
                    return true;
                }
            } catch (Exception e) {
                String msg = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
                if (errors.length() > 0) {
                    errors.append("; ");
                }
                errors.append(msg);
            }
        }
        downloadError = errors.length() == 0 ? "download failed" : errors.toString();
        return false;
    }

    /** Ищет контрольную сумму файла: строки вида "hash  name", "hash *name" или просто "hash". */
    private static String expectedHash(String sums, String name) {
        for (String line : sums.split("\n")) {
            String[] f = line.trim().split("\\s+");
            if (f.length == 0 || f[0].length() != 64) {
                continue;
            }
            if (name == null && f.length == 1) {
                return f[0].toLowerCase(Locale.ROOT);
            }
            if (f.length >= 2) {
                String file = f[f.length - 1].replace("*", "");
                int slash = file.lastIndexOf('/');
                file = file.substring(slash + 1);
                if (name == null || file.equals(name)) {
                    return f[0].toLowerCase(Locale.ROOT);
                }
            }
        }
        return null;
    }

    private static boolean downloadFrom(Source source) throws Exception {
        downloadProgress = 0f;
        Path dir = localDir();
        Path tmp = dir.resolve("download.zip");
        try {
            Files.createDirectories(dir);
            HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.ALWAYS)
                    .connectTimeout(Duration.ofSeconds(20)).build();

            // Ожидаемая контрольная сумма
            HttpResponse<String> sumsResp = http.send(HttpRequest.newBuilder(URI.create(source.checksums()))
                    .header("User-Agent", "ChromaVisuals").timeout(Duration.ofSeconds(30)).build(),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (sumsResp.statusCode() != 200) {
                throw new IllegalStateException("checksums HTTP " + sumsResp.statusCode());
            }
            String expected = expectedHash(sumsResp.body(), source.name());
            if (expected == null) {
                throw new IllegalStateException("checksum not found");
            }

            HttpResponse<InputStream> resp = http.send(HttpRequest.newBuilder(URI.create(source.zip()))
                    .header("User-Agent", "ChromaVisuals").build(), HttpResponse.BodyHandlers.ofInputStream());
            if (resp.statusCode() != 200) {
                throw new IllegalStateException("HTTP " + resp.statusCode());
            }
            long total = resp.headers().firstValueAsLong("content-length").orElse(-1L);
            MessageDigest sha = MessageDigest.getInstance("SHA-256");
            try (InputStream in = resp.body(); OutputStream out = Files.newOutputStream(tmp)) {
                byte[] buf = new byte[1 << 16];
                long done = 0;
                int n;
                while ((n = in.read(buf)) > 0) {
                    out.write(buf, 0, n);
                    sha.update(buf, 0, n);
                    done += n;
                    if (total > 0) {
                        downloadProgress = Math.min(0.99f, done / (float) total);
                    }
                }
            }
            String actual = HexFormat.of().formatHex(sha.digest());
            if (!actual.equals(expected)) {
                throw new IllegalStateException("checksum mismatch");
            }

            // Из архива нужны только bin/*.exe и bin/*.dll
            int extracted = 0;
            try (ZipInputStream zip = new ZipInputStream(Files.newInputStream(tmp))) {
                ZipEntry e;
                while ((e = zip.getNextEntry()) != null) {
                    String name = e.getName().replace('\\', '/');
                    int slash = name.lastIndexOf('/');
                    String file = name.substring(slash + 1);
                    if (e.isDirectory() || !name.contains("/bin/") || file.isEmpty()
                            || file.contains("..") || !(file.endsWith(".dll") || file.equals("ffmpeg.exe"))) {
                        continue;
                    }
                    Files.copy(zip, dir.resolve(file), StandardCopyOption.REPLACE_EXISTING);
                    extracted++;
                }
            }
            if (extracted == 0 || !Files.isRegularFile(localExe())) {
                throw new IllegalStateException("ffmpeg.exe not in archive");
            }
            cachedPath = null;
            if (find() == null) {
                throw new IllegalStateException("ffmpeg.exe does not start");
            }
            return true;
        } finally {
            try {
                Files.deleteIfExists(tmp);
            } catch (Exception ignored) {
                // не страшно
            }
            downloadProgress = -1f;
        }
    }

    private static final String VAAPI_DEVICE = "/dev/dri/renderD128";

    /**
     * Лучший рабочий кодировщик H.264. {@code wanted}: Auto, NVIDIA, AMD, Intel, Windows, CPU.
     * В Auto порядок зависит от видеокарты, на которой идёт игра: на ноутбуке со встроенной Intel
     * кодирует Quick Sync той же встройки (дискретная не просыпается), на AMD - AMF.
     * Аппаратные проверяются пробным кодированием: наличие в списке ещё не значит, что есть видеокарта.
     * "h264_qsv:lp" - Quick Sync в режиме low power (отдельный блок кодирования, почти не грузит встройку).
     */
    public static String encoder(String exe, String wanted, GpuInfo.Kind gpu) {
        String key = wanted + "/" + gpu;
        if (key.equals(cachedEncoderFor) && cachedEncoder != null) {
            return cachedEncoder;
        }
        List<String> order = new ArrayList<>();
        switch (wanted) {
            case "NVIDIA" -> order.add("h264_nvenc");
            case "AMD" -> order.add("h264_amf");
            case "Intel" -> order.addAll(List.of("h264_qsv:lp", "h264_qsv"));
            case "Windows" -> order.add("h264_mf");
            case "CPU" -> {
            }
            default -> {
                switch (gpu) {
                    case INTEL_INTEGRATED, INTEL_ARC -> order.addAll(List.of("h264_qsv:lp", "h264_qsv", "h264_mf", "h264_vaapi", "h264_nvenc", "h264_amf"));
                    case AMD_INTEGRATED, AMD -> order.addAll(List.of("h264_amf", "h264_mf", "h264_vaapi", "h264_nvenc", "h264_qsv"));
                    case NVIDIA -> order.addAll(List.of("h264_nvenc", "h264_qsv:lp", "h264_qsv", "h264_amf", "h264_mf"));
                    default -> order.addAll(List.of("h264_nvenc", "h264_amf", "h264_qsv:lp", "h264_qsv", "h264_mf", "h264_vaapi"));
                }
            }
        }
        String result = "libx264";
        for (String enc : order) {
            if (enc.equals("h264_mf") && !MediaSession.WINDOWS) {
                continue;
            }
            if (enc.equals("h264_vaapi") && (MediaSession.WINDOWS || !Files.exists(Path.of(VAAPI_DEVICE)))) {
                continue;
            }
            if (probe(exe, enc)) {
                result = enc;
                break;
            }
        }
        if (!isHardware(result) && !probe(exe, "libx264")) {
            result = "mpeg4";
        }
        cachedEncoder = result;
        cachedEncoderFor = key;
        return result;
    }

    private static boolean probe(String exe, String enc) {
        try {
            List<String> cmd = new ArrayList<>(List.of(exe, "-hide_banner", "-loglevel", "error"));
            cmd.addAll(inputArgs(enc));
            cmd.addAll(List.of("-f", "lavfi", "-i", "color=c=black:s=320x240:r=30", "-frames:v", "5", "-pix_fmt", "nv12"));
            cmd.addAll(encoderArgs(enc, 0, 0, 30, 320, 240));
            cmd.addAll(List.of("-f", "null", "-"));
            Process p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
            p.getInputStream().transferTo(OutputStream.nullOutputStream());
            return p.waitFor(15, TimeUnit.SECONDS) && p.exitValue() == 0;
        } catch (Exception e) {
            return false;
        }
    }

    /** Кодирует видеокарта (процессор почти не нагружается). */
    public static boolean isHardware(String enc) {
        return enc.startsWith("h264_");
    }

    /** Параметры, которые ставятся до -i (устройство VAAPI на Linux). */
    public static List<String> inputArgs(String enc) {
        return enc.equals("h264_vaapi") ? List.of("-vaapi_device", VAAPI_DEVICE) : List.of();
    }

    /**
     * Параметры кодировщика (вход - кадры NV12). quality: 0 - Low, 1 - Medium, 2 - High.
     * speed: 0 - самый быстрый (слабые ПК, встройки), 1 - обычный, 2 - качество.
     */
    public static List<String> encoderArgs(String enc, int quality, int speed, int fps, int w, int h) {
        List<String> a = new ArrayList<>();
        int q = new int[]{28, 23, 19}[quality];
        // битрейт для кодировщиков без режима постоянного качества: ~0.06–0.14 бит на пиксель
        long bitrate = Math.round(w * (double) h * fps * new double[]{0.06, 0.09, 0.14}[quality]);
        switch (enc) {
            case "h264_nvenc" -> a.addAll(List.of("-c:v", enc, "-preset", new String[]{"p1", "p4", "p5"}[speed],
                    "-rc", "vbr", "-cq", String.valueOf(q), "-b:v", "0"));
            case "h264_amf" -> a.addAll(List.of("-c:v", enc, "-usage", speed == 0 ? "lowlatency" : "transcoding",
                    "-quality", new String[]{"speed", "balanced", "quality"}[speed],
                    "-rc", "cqp", "-qp_i", String.valueOf(q), "-qp_p", String.valueOf(q)));
            case "h264_qsv", "h264_qsv:lp" -> {
                a.addAll(List.of("-c:v", "h264_qsv", "-preset", new String[]{"veryfast", "faster", "medium"}[speed],
                        "-global_quality", String.valueOf(q)));
                if (enc.endsWith(":lp")) {
                    a.addAll(List.of("-low_power", "1"));
                }
            }
            case "h264_mf" -> a.addAll(List.of("-c:v", enc, "-hw_encoding", "1", "-rate_control", "cbr",
                    "-b:v", String.valueOf(bitrate), "-scenario", "display_remoting"));
            case "h264_vaapi" -> a.addAll(List.of("-vf", "format=nv12,hwupload", "-c:v", enc,
                    "-rc_mode", "CQP", "-qp", String.valueOf(q)));
            case "libx264" -> {
                a.addAll(List.of("-c:v", enc, "-preset", new String[]{"ultrafast", "superfast", "veryfast"}[speed],
                        "-crf", String.valueOf(q - 2 + (speed == 0 ? 2 : 0))));
                if (speed == 0) {
                    a.addAll(List.of("-tune", "zerolatency"));
                }
            }
            default -> a.addAll(List.of("-c:v", enc, "-pix_fmt", "yuv420p", "-q:v", String.valueOf(new int[]{8, 5, 3}[quality])));
        }
        a.addAll(List.of("-g", String.valueOf(fps * 2),
                "-colorspace", "bt709", "-color_primaries", "bt709", "-color_trc", "bt709", "-color_range", "tv"));
        return a;
    }

    /** Название кодировщика для уведомлений. */
    public static String pretty(String enc) {
        return switch (enc) {
            case "h264_nvenc" -> "NVIDIA NVENC";
            case "h264_amf" -> "AMD AMF";
            case "h264_qsv:lp" -> "Intel Quick Sync (low power)";
            case "h264_qsv" -> "Intel Quick Sync";
            case "h264_mf" -> "Windows (Media Foundation)";
            case "h264_vaapi" -> "VA-API";
            case "libx264" -> "CPU (x264)";
            default -> "CPU (" + enc + ")";
        };
    }
}
