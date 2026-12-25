package net.developer.chromavisuals.media.record;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.textures.TextureFormat;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.developer.chromavisuals.media.MediaSession;
import net.minecraft.resources.Identifier;
import org.lwjgl.system.MemoryStack;
import net.minecraft.client.Minecraft;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.OptionalInt;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Запись видео: каждый нужный кадр копируется из основного буфера кадра в буфер видеокарты,
 * асинхронно читается (без остановки рендера) и отправляется в ffmpeg через stdin.
 * Если игра выдаёт меньше кадров, чем нужно, или ffmpeg не успевает - кадр повторяется,
 * поэтому видео всегда идёт в реальном времени и звук не расходится с картинкой.
 */
public final class VideoRecorder {

    public enum State { IDLE, PREPARING, RECORDING, SAVING }

    /** Настройки одной записи. */
    public record Options(String preset, int fps, int maxHeight, int quality, String encoder, boolean audio,
                          boolean autoDownload, int replaySeconds) {
    }

    private static final int SLOTS = 3;
    private static final int POOL = 6;

    private static volatile State state = State.IDLE;
    private static volatile boolean cancelPreparing;
    private static volatile String status = "";
    private static volatile Consumer<String[]> listener = m -> {
    };

    // --- запись ---
    private static Options options;
    private static int width;
    private static int height;
    private static int outW;
    private static int outH;
    private static int recFps = 30;
    private static String presetUsed = "";
    private static GpuInfo.Kind gpuKind = GpuInfo.Kind.UNKNOWN;
    // буфер повтора: запись идёт по кругу кусками по 2 с, по клавише склеиваются последние N секунд
    private static final int SEGMENT = 2;
    private static volatile boolean replay;
    private static int replaySeconds;
    private static int replayWrap;
    private static Path replayDir;
    private static final java.util.concurrent.atomic.AtomicBoolean replaySaving = new java.util.concurrent.atomic.AtomicBoolean();
    private static boolean replayAnnounced;
    private static volatile int failures;
    // ресурсы видеокарты для перевода кадра в YUV
    private static RenderPipeline yuvPipeline;
    private static GpuTexture yuvTexture;
    private static GpuTextureView yuvView;
    private static GpuBuffer yuvInfo;
    private static long startNanos;
    private static long startMillis;
    private static long stopNanos;
    private static long nextIndex;
    private static Process ffmpeg;
    private static OutputStream pipe;
    private static Thread writer;
    private static SystemAudio audio;
    private static Path videoTmp;
    private static Path audioTmp;
    private static Path output;
    private static String ffmpegExe;
    private static String encoderName;
    private static volatile long framesWritten;
    private static volatile long framesDropped;

    private static final Slot[] slots = new Slot[SLOTS];
    private static BlockingQueue<byte[]> pool;
    private static BlockingQueue<Frame> queue;

    private record Frame(byte[] data, long nanos) {
    }

    private static final class Slot {
        GpuBuffer buffer;
        boolean busy;
        boolean dispose;
    }

    private VideoRecorder() {
    }

    public static State state() {
        return state;
    }

    public static String status() {
        return status;
    }

    /** Идёт обычная запись (не буфер повтора). */
    public static boolean isRecording() {
        return state == State.RECORDING && !replay;
    }

    /** Работает буфер повтора. */
    public static boolean isReplay() {
        return state == State.RECORDING && replay;
    }

    /** Буфер повтора, включая подготовку и остановку. */
    public static boolean replayMode() {
        return replay && state != State.IDLE;
    }

    public static boolean replaySaving() {
        return replaySaving.get();
    }

    public static int replaySeconds() {
        return replaySeconds;
    }

    public static int failures() {
        return failures;
    }

    public static long elapsedMillis() {
        return state == State.RECORDING ? (System.nanoTime() - startNanos) / 1_000_000L : 0L;
    }

    public static String encoderName() {
        return encoderName;
    }

    public static int outputHeight() {
        return outH;
    }

    public static int fps() {
        return recFps;
    }

    public static String preset() {
        return presetUsed;
    }

    public static long dropped() {
        return framesDropped;
    }

    /** Получает сообщения {заголовок, текст, путь или null}. */
    public static void setListener(Consumer<String[]> l) {
        listener = l;
    }

    private static void say(String title, String text, String path) {
        Minecraft.getInstance().execute(() -> listener.accept(new String[]{title, text, path}));
    }

    /** Своя папка для видео (настройка Video Recorder) или null. */
    public static java.util.function.Supplier<Path> folder;

    public static Path defaultVideosDir() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("videos");
    }

    public static Path videosDir() {
        java.util.function.Supplier<Path> f = folder;
        return f != null ? f.get() : defaultVideosDir();
    }

    /** Начать запись (с потока рендера). */
    public static synchronized void start(Options opts) {
        if (state != State.IDLE) {
            return;
        }
        RenderTarget target = Minecraft.getInstance().getMainRenderTarget();
        options = opts;
        replay = opts.replaySeconds() > 0;
        replaySeconds = opts.replaySeconds();
        try {
            gpuKind = GpuInfo.classify(RenderSystem.getDevice().getVendor(), RenderSystem.getDevice().getRenderer());
        } catch (Exception e) {
            gpuKind = GpuInfo.Kind.UNKNOWN;
        }
        width = target.width;
        height = target.height;
        cancelPreparing=false;
        replayDir=null;
        stopNanos=0;
        state = State.PREPARING;
        status = "Preparing…";
        Thread t = new Thread(VideoRecorder::prepare, "ChromaVisuals-RecorderStart");
        t.setDaemon(true);
        t.start();
    }

    private static void prepare() {
        try {
            if(cancelPreparing){abortPreparation();return;}
            String exe = FFmpeg.find();
            if (exe == null && FFmpeg.canDownload() && options.autoDownload) {
                status = "Downloading FFmpeg…";
                say("Downloading FFmpeg", "Only once, about 90 MB", null);
                if (!FFmpeg.download()) {
                    fail("Could not download FFmpeg", FFmpeg.downloadError
                            + ". Download ffmpeg.exe by hand and put it into config/chromavisuals/ffmpeg");
                    return;
                }
                exe=FFmpeg.find();
            }
            if(cancelPreparing){abortPreparation();return;}
            if (exe == null) {
                fail("FFmpeg not found", FFmpeg.canDownload()
                        ? "Turn on Auto-download FFmpeg or put ffmpeg.exe into config/chromavisuals/ffmpeg"
                        : "Install ffmpeg (for example: sudo apt install ffmpeg)");
                return;
            }
            status = "Checking encoder…";
            String enc = FFmpeg.encoder(exe, options.encoder, gpuKind);
            ffmpegExe = exe;
            encoderName = enc;
            choosePreset(enc);
            if(cancelPreparing){abortPreparation();return;}

            Path dir = videosDir();
            Files.createDirectories(dir);
            String base = "ChromaVisuals_" + new SimpleDateFormat("yyyy-MM-dd_HH.mm.ss", Locale.ROOT).format(new Date());
            output = dir.resolve(base + ".mp4");
            videoTmp = dir.resolve("." + base + ".video.mkv");
            audioTmp = dir.resolve("." + base + ".audio.raw");

            // Кадр уже уменьшен и переведён в NV12 на видеокарте - ffmpeg только сжимает
            List<String> cmd = new ArrayList<>(List.of(exe, "-hide_banner", "-loglevel", "error", "-y"));
            cmd.addAll(FFmpeg.inputArgs(enc));
            cmd.addAll(List.of("-f", "rawvideo", "-pix_fmt", "nv12", "-s", outW + "x" + outH,
                    "-r", String.valueOf(recFps), "-i", "-"));
            cmd.addAll(FFmpeg.encoderArgs(enc, quality, speed, recFps, outW, outH));
            cmd.add("-an");
            if (replay) {
                replayDir=Files.createTempDirectory(dir,".chromavisuals-replay-");
                replayWrap = replaySeconds / SEGMENT + 4;
                cmd.addAll(List.of("-force_key_frames", "expr:gte(t,n_forced*" + SEGMENT + ")",
                        "-f", "segment", "-segment_time", String.valueOf(SEGMENT), "-segment_wrap", String.valueOf(replayWrap),
                        "-segment_format", "mpegts", "-reset_timestamps", "1",
                        "-segment_list", replayDir.resolve("list.csv").toString(), "-segment_list_type", "csv",
                        replayDir.resolve("seg%03d.ts").toString()));
            } else {
                cmd.add(videoTmp.toString());
            }

            ProcessBuilder pb = new ProcessBuilder(cmd);
            pb.redirectOutput(ProcessBuilder.Redirect.DISCARD);
            pb.redirectError(dir.resolve(".ffmpeg.log").toFile());
            if(cancelPreparing){abortPreparation();return;}
            ffmpeg=pb.start();
            pipe = new java.io.BufferedOutputStream(ffmpeg.getOutputStream(), 1 << 20);
            lowerPriority(ffmpeg.pid());

            if (options.audio && SystemAudio.supported()) {
                audio = new SystemAudio();
                if (replay) {
                    audio.start(replayDir.resolve("audio.ring"), replaySeconds + 10);
                } else {
                    audio.start(audioTmp);
                }
            }

            int frameBytes = outW * outH * 3 / 2;
            pool = new ArrayBlockingQueue<>(POOL);
            for (int i = 0; i < POOL; i++) {
                pool.add(new byte[frameBytes]);
            }
            queue = new ArrayBlockingQueue<>(POOL);
            framesWritten = 0;
            framesDropped = 0;
            nextIndex = 0;
            startMillis = System.currentTimeMillis();
            startNanos = System.nanoTime();

            synchronized(VideoRecorder.class){
                if(cancelPreparing){abortPreparation();return;}
                writer=new Thread(VideoRecorder::writeLoop,"ChromaVisuals-RecorderWriter");
                writer.setDaemon(true);
                status="";state=State.RECORDING;writer.start();
            }
            if (!replay) {
                say("Recording started", FFmpeg.pretty(enc) + "  ·  " + outH + "p" + recFps + "  ·  " + presetUsed, null);
            } else if (!replayAnnounced) {
                replayAnnounced = true;
                say("Replay buffer on", "Last " + replaySeconds + " s  ·  " + outH + "p" + recFps + "  ·  " + FFmpeg.pretty(enc), null);
            }
        } catch (Exception e) {
            fail("Recording failed", e.getMessage());
        }
    }


    private static int quality = 1;
    private static int speed = 1;

    /**
     * Выбирает размер, FPS и скорость сжатия. Auto: есть кодировщик видеокарты - качество выше;
     * кодирует процессор - смотрим на число ядер, на слабых ПК 480p30 и самый быстрый режим.
     */
    private static void choosePreset(String enc) {
        boolean hw = FFmpeg.isHardware(enc);
        int cores = Runtime.getRuntime().availableProcessors();
        String preset = options.preset;
        if (preset.equals("Auto")) {
            if (gpuKind == GpuInfo.Kind.SOFTWARE) {
                preset = "Weak PC";
            } else if (gpuKind.integrated()) {
                // встройка: видеокарта и так занята игрой, память общая - 720p30 (без кодировщика встройки - 480p)
                preset = hw ? "Integrated GPU" : "Weak PC";
            } else {
                preset = hw ? (cores >= 6 ? "Quality" : "Balanced") : (cores >= 8 ? "Balanced" : "Weak PC");
            }
            presetUsed = "Auto: " + preset;
        } else {
            presetUsed = preset;
        }
        int maxH;
        switch (preset) {
            case "Weak PC" -> {
                recFps = 30;
                maxH = hw ? 720 : 480;
                quality = 0;
                speed = 0;
            }
            case "Integrated GPU" -> {
                recFps = 30;
                maxH = 720;
                quality = 1;
                speed = 0;
            }
            case "Balanced" -> {
                recFps = hw ? 60 : 30;
                maxH = 720;
                quality = 1;
                speed = hw ? 1 : (cores >= 8 ? 1 : 0);
            }
            case "Quality" -> {
                recFps = 60;
                maxH = 1080;
                quality = 2;
                speed = hw ? 2 : 1;
            }
            default -> {
                recFps = options.fps;
                maxH = options.maxHeight;
                quality = options.quality;
                speed = hw ? 1 : (cores >= 8 ? 1 : 0);
            }
        }
        outH = Math.max(120, Math.min(maxH, height)) / 4 * 4;
        outW = Math.max(160, (int) Math.round(width * (double) outH / height)) / 8 * 8;
    }

    private static void lowerPriority(long pid) {
        Thread t = new Thread(() -> {
            try {
                ProcessBuilder pb = MediaSession.WINDOWS
                        ? new ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive", "-WindowStyle", "Hidden",
                        "-Command", "(Get-Process -Id " + pid + ").PriorityClass = 'BelowNormal'")
                        : new ProcessBuilder("renice", "-n", "10", "-p", String.valueOf(pid));
                pb.redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start().waitFor(10, TimeUnit.SECONDS);
            } catch (Exception ignored) {
                // не получилось - не страшно
            }
        }, "ChromaVisuals-RecorderPriority");
        t.setDaemon(true);
        t.start();
    }

    private static void abortPreparation(){
        // Do not publish IDLE until the cancelled preparation owns no process.
        if(ffmpeg!=null)ffmpeg.destroyForcibly();
        if(pipe!=null)try{pipe.close();}catch(IOException ignored){}
        if(audio!=null)audio.stop();
        if(replayDir!=null&&replay)deleteDir(replayDir);
        ffmpeg=null;pipe=null;audio=null;writer=null;queue=null;pool=null;replayDir=null;
        status="";state=State.IDLE;
    }
    private static void fail(String title,String text){
        boolean cancelled=cancelPreparing;
        if(!cancelled)failures++;
        abortPreparation();
        if(!cancelled)say(title,text==null?"":text,null);
    }

    /** Остановить запись и сохранить файл. */
    public static synchronized void stop() {
        if(state==State.PREPARING){cancelPreparing=true;status="Cancelling…";return;}
        if (state != State.RECORDING) {
            return;
        }
        stopNanos = System.nanoTime();
        state = State.SAVING;
        status = replay ? "" : "Saving…";
        Thread t = new Thread(replay ? VideoRecorder::finishReplay : VideoRecorder::finish, "ChromaVisuals-RecorderSave");
        t.setDaemon(true);
        t.start();
    }

    public static void toggle(Options opts) {
        if (state == State.IDLE) {
            start(opts);
        } else if(state==State.RECORDING||state==State.PREPARING){
            stop();
        }
    }

    /** Вызывается каждый кадр перед выводом на экран. */
    public static void onFrame(RenderTarget target) {
        if (state != State.RECORDING) {
            freeSlots();
            return;
        }
        if (target.width != width || target.height != height) {
            if (!replay) {
                say("Window size changed", "The recording was stopped and saved", null);
            }
            stop();
            return;
        }
        GpuTextureView source = target.getColorTextureView();
        if (source == null || pool == null) {
            return;
        }
        long now = System.nanoTime();
        long index = (now - startNanos) * recFps / 1_000_000_000L;
        if (index < nextIndex) {
            return;
        }
        nextIndex = index + 1;
        // ffmpeg не успевает - не тратим видеокарту, кадр просто повторится
        if (pool.isEmpty()) {
            framesDropped++;
            return;
        }

        Slot slot = null;
        for (int i = 0; i < SLOTS; i++) {
            if (slots[i] == null) {
                slots[i] = new Slot();
            }
            if (!slots[i].busy) {
                slot = slots[i];
                break;
            }
        }
        if (slot == null) {
            framesDropped++;
            return;
        }
        try {
            ensureGpuResources();
            long size = (long) outW * outH * 3 / 2;
            if (slot.buffer == null || slot.buffer.size() != size) {
                if (slot.buffer != null) {
                    slot.buffer.close();
                }
                slot.buffer = RenderSystem.getDevice().createBuffer(() -> "ChromaVisuals recorder",
                        GpuBuffer.USAGE_MAP_READ | GpuBuffer.USAGE_COPY_DST, size);
            }
            CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
            try (RenderPass pass = encoder.createRenderPass(() -> "ChromaVisuals recorder YUV", yuvView, OptionalInt.empty())) {
                pass.setPipeline(yuvPipeline);
                pass.bindTexture("InSampler", source, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
                pass.setUniform("RecInfo", yuvInfo);
                pass.draw(0, 3);
            }
            slot.busy = true;
            Slot s = slot;
            encoder.copyTextureToBuffer(yuvTexture, s.buffer, 0L, () -> readBack(s, now), 0);
        } catch (Exception e) {
            say("Recording failed", "GPU: " + e.getMessage(), null);
            stop();
        }
    }

    private static void ensureGpuResources() {
        if (yuvPipeline == null) {
            yuvPipeline = RenderPipeline.builder()
                    .withLocation(Identifier.fromNamespaceAndPath("chromavisuals", "pipeline/rec_yuv"))
                    .withVertexShader("core/screenquad")
                    .withFragmentShader(Identifier.fromNamespaceAndPath("chromavisuals", "core/rec_yuv"))
                    .withSampler("InSampler")
                    .withUniform("RecInfo", UniformType.UNIFORM_BUFFER)
                    .withVertexFormat(DefaultVertexFormat.EMPTY, VertexFormat.Mode.TRIANGLES)
                    .build();
        }
        int tw = outW / 4;
        int th = outH * 3 / 2;
        if (yuvTexture == null || yuvTexture.getWidth(0) != tw || yuvTexture.getHeight(0) != th) {
            closeGpuResources();
            yuvTexture = RenderSystem.getDevice().createTexture(() -> "ChromaVisuals recorder YUV",
                    GpuTexture.USAGE_RENDER_ATTACHMENT | GpuTexture.USAGE_COPY_SRC, TextureFormat.RGBA8, tw, th, 1, 1);
            yuvView = RenderSystem.getDevice().createTextureView(yuvTexture);
            try (MemoryStack stack = MemoryStack.stackPush()) {
                ByteBuffer data = Std140Builder.onStack(stack, 16).putVec4(outW, outH, height / (float) outH, 0f).get();
                yuvInfo = RenderSystem.getDevice().createBuffer(() -> "ChromaVisuals recorder info", GpuBuffer.USAGE_UNIFORM, data);
            }
        }
    }

    private static void closeGpuResources() {
        if (yuvView != null) {
            yuvView.close();
            yuvView = null;
        }
        if (yuvTexture != null) {
            yuvTexture.close();
            yuvTexture = null;
        }
        if (yuvInfo != null) {
            yuvInfo.close();
            yuvInfo = null;
        }
    }

    private static void readBack(Slot slot, long nanos) {
        try {
            if (state == State.RECORDING && pool != null) {
                byte[] bytes = pool.poll();
                if (bytes == null) {
                    framesDropped++;
                } else {
                    try (GpuBuffer.MappedView view = RenderSystem.getDevice().createCommandEncoder().mapBuffer(slot.buffer, true, false)) {
                        ByteBuffer data = view.data();
                        data.get(0, bytes, 0, Math.min(bytes.length, data.remaining()));
                    }
                    if (!queue.offer(new Frame(bytes, nanos))) {
                        pool.offer(bytes);
                        framesDropped++;
                    }
                }
            }
        } catch (Exception e) {
            framesDropped++;
        } finally {
            slot.busy = false;
            if (slot.dispose && slot.buffer != null) {
                slot.buffer.close();
                slot.buffer = null;
            }
        }
    }

    private static void freeSlots() {
        if (yuvTexture != null && state != State.PREPARING) {
            closeGpuResources();
        }
        for (int i = 0; i < SLOTS; i++) {
            Slot s = slots[i];
            if (s == null) {
                continue;
            }
            if (s.busy) {
                s.dispose = true;
            } else {
                if (s.buffer != null) {
                    s.buffer.close();
                }
                slots[i] = null;
            }
        }
    }

    private static void writeLoop() {
        byte[] last = null;
        long written = 0;
        try {
            while (true) {
                Frame f = queue.poll(50, TimeUnit.MILLISECONDS);
                if (f == null) {
                    if (state != State.RECORDING) {
                        break;
                    }
                    continue;
                }
                long index = (f.nanos - startNanos) * recFps / 1_000_000_000L;
                if (last == null) {
                    last = f.data;
                }
                while (written < index) {
                    pipe.write(last);
                    written++;
                }
                if (index + 1 < written) {
                    pool.offer(f.data);
                    continue;
                }
                pipe.write(f.data);
                written++;
                if (last != f.data) {
                    pool.offer(last);
                }
                last = f.data;
                framesWritten = written;
            }
            // Дотягиваем видео до момента остановки
            long end = (stopNanos - startNanos) * recFps / 1_000_000_000L;
            while (last != null && written < end) {
                pipe.write(last);
                written++;
            }
            framesWritten = written;
        } catch (IOException | InterruptedException e) {
            // ffmpeg закрылся - сохраним то, что есть
        } finally {
            try {
                pipe.close();
            } catch (IOException ignored) {
                // уже закрыт
            }
        }
    }

    private static void finish() {
        try {
            if (writer != null) {
                writer.join(30_000);
            }
            if (ffmpeg != null && !ffmpeg.waitFor(120, TimeUnit.SECONDS)) {
                ffmpeg.destroyForcibly();
            }
            if (audio != null) {
                audio.stop();
            }
            boolean ok = false;
            boolean hasAudio = audio != null && audio.ready() && Files.isRegularFile(audioTmp) && Files.size(audioTmp) > 0;
            if (Files.isRegularFile(videoTmp) && Files.size(videoTmp) > 0) {
                List<String> cmd = new ArrayList<>(List.of(ffmpegExe, "-hide_banner", "-loglevel", "error", "-y", "-i", videoTmp.toString()));
                if (hasAudio) {
                    double offset = (audio.startMillis() - startMillis) / 1000.0;
                    if (offset >= 0) {
                        cmd.addAll(List.of("-itsoffset", String.format(Locale.ROOT, "%.3f", offset)));
                    } else {
                        cmd.addAll(List.of("-ss", String.format(Locale.ROOT, "%.3f", -offset)));
                    }
                    cmd.addAll(List.of("-f", audio.ffmpegFormat(), "-ar", String.valueOf(audio.rate()),
                            "-ac", String.valueOf(audio.channels()), "-i", audioTmp.toString(),
                            "-map", "0:v", "-map", "1:a", "-c:v", "copy", "-c:a", "aac", "-b:a", "192k", "-ac", "2", "-shortest"));
                } else {
                    cmd.addAll(List.of("-c", "copy"));
                }
                cmd.addAll(List.of("-movflags", "+faststart", output.toString()));
                ProcessBuilder pb = new ProcessBuilder(cmd);
                pb.redirectOutput(ProcessBuilder.Redirect.DISCARD);
                pb.redirectError(ProcessBuilder.Redirect.appendTo(videosDir().resolve(".ffmpeg.log").toFile()));
                Process mux = pb.start();
                boolean done=mux.waitFor(300,TimeUnit.SECONDS);
                if(!done)mux.destroyForcibly();
                ok=done&&mux.exitValue()==0&&Files.isRegularFile(output);
            }
            if (ok) {
                Files.deleteIfExists(videoTmp);
                Files.deleteIfExists(audioTmp);
                long mb = Files.size(output) / (1024 * 1024);
                long secs = framesWritten / Math.max(1, recFps);
                say("Video saved", output.getFileName() + "  ·  " + secs / 60 + ":" + String.format(Locale.ROOT, "%02d", secs % 60)
                        + "  ·  " + mb + " MB", output.toString());
            } else if (Files.isRegularFile(videoTmp) && Files.size(videoTmp) > 0) {
                Path fallback = output.resolveSibling(output.getFileName().toString().replace(".mp4", ".mkv"));
                Files.move(videoTmp, fallback);
                say("Video saved without sound", fallback.getFileName().toString(), fallback.toString());
            } else {
                say("Recording failed", "See videos/.ffmpeg.log", null);
            }
        } catch (Exception e) {
            say("Recording failed", String.valueOf(e.getMessage()), null);
        } finally {
            ffmpeg = null;
            pipe = null;
            writer = null;
            audio = null;
            pool = null;
            queue = null;
            status = "";
            state = State.IDLE;
        }
    }

    private static void finishReplay() {
        try {
            while (replaySaving.get()) {
                Thread.sleep(100);
            }
            if (writer != null) {
                writer.join(10_000);
            }
            if (ffmpeg != null && !ffmpeg.waitFor(20, TimeUnit.SECONDS)) {
                ffmpeg.destroyForcibly();
            }
            if (audio != null) {
                audio.stop();
            }
            deleteDir(replayDir);
        } catch (Exception ignored) {
            // временные файлы удалятся при следующем запуске
        } finally {
            ffmpeg = null;
            pipe = null;
            writer = null;
            audio = null;
            pool = null;
            queue = null;
            status = "";
            state = State.IDLE;
        }
    }

    /** Сохранить последние N секунд буфера повтора. false - буфер не работает или уже сохраняется. */
    public static boolean saveReplay() {
        if (!isReplay() || !replaySaving.compareAndSet(false, true)) {
            return false;
        }
        double nowStream = (System.nanoTime() - startNanos) / 1e9;
        Thread t = new Thread(() -> {
            Path clip = null;
            try {
                clip = Files.createTempDirectory(videosDir(), ".clip");
                // Ждём, пока ffmpeg допишет кусок с моментом нажатия (до ~2 с), - так в клип
                // попадает именно то, что только что произошло, и не берутся недописанные файлы
                Path list = replayDir.resolve("list.csv");
                List<String[]> done = new ArrayList<>();
                long deadline = System.currentTimeMillis() + (SEGMENT + 3) * 1000L;
                boolean complete = false;
                while (true) {
                    done.clear();
                    if (Files.isRegularFile(list)) {
                        for (String line : Files.readAllLines(list)) {
                            String[] f = line.trim().split(",");
                            if (f.length == 3) {
                                done.add(f);
                            }
                        }
                    }
                    if (!done.isEmpty() && Double.parseDouble(done.get(done.size() - 1)[2]) >= nowStream - 0.05) {
                        complete = true;
                        break;
                    }
                    if (System.currentTimeMillis() > deadline || state != State.RECORDING) {
                        break;
                    }
                    Thread.sleep(100);
                }
                double want = nowStream - replaySeconds;

                List<String> files = new ArrayList<>();
                double clipStart = done.isEmpty() ? 0 : Double.parseDouble(done.get(done.size() - 1)[2]);
                double clipEnd = clipStart;
                int keep = replayWrap - 2; // старее этого куски уже перезаписываются
                for (int i = done.size() - 1; i >= Math.max(0, done.size() - keep); i--) {
                    String[] f = done.get(i);
                    if (Double.parseDouble(f[2]) <= want) {
                        break;
                    }
                    files.add(0, f[0]);
                    clipStart = Double.parseDouble(f[1]);
                    clipEnd = Math.max(clipEnd, Double.parseDouble(f[2]));
                }
                if (!complete) {
                    // ffmpeg не успел - берём и недописанный кусок
                    files.add(String.format(Locale.ROOT, "seg%03d.ts", done.size() % replayWrap));
                    clipEnd = nowStream;
                }

                // копируем куски, чтобы буфер мог писать дальше, пока склеиваем
                StringBuilder concat = new StringBuilder();
                int n = 0;
                for (String f : files) {
                    Path src = replayDir.resolve(f);
                    if (!Files.isRegularFile(src) || Files.size(src) == 0) {
                        continue;
                    }
                    Path dst = clip.resolve("part" + (n++) + ".ts");
                    Files.copy(src, dst);
                    concat.append("file '").append(dst.toAbsolutePath().toString().replace("\\", "/").replace("'", "'\\''")).append("'\n");
                }
                if (n == 0) {
                    throw new IOException("buffer is empty");
                }
                Path listFile = clip.resolve("list.txt");
                Files.writeString(listFile, concat.toString());

                long clipStartWall = startMillis + Math.round(clipStart * 1000);
                long clipEndWall = startMillis + Math.round(clipEnd * 1000);
                byte[] sound = audio != null && audio.ready() ? audio.sliceRing(clipStartWall, clipEndWall) : null;

                String base = "ChromaVisuals_Replay_" + new SimpleDateFormat("yyyy-MM-dd_HH.mm.ss", Locale.ROOT).format(new Date());
                Path out = videosDir().resolve(base + ".mp4");
                List<String> cmd = new ArrayList<>(List.of(ffmpegExe, "-hide_banner", "-loglevel", "error", "-y",
                        "-f", "concat", "-safe", "0", "-i", listFile.toString()));
                if (sound != null && sound.length > 0) {
                    Path raw = clip.resolve("audio.raw");
                    Files.write(raw, sound);
                    cmd.addAll(List.of("-f", audio.ffmpegFormat(), "-ar", String.valueOf(audio.rate()),
                            "-ac", String.valueOf(audio.channels()), "-i", raw.toString(),
                            "-map", "0:v", "-map", "1:a", "-c:v", "copy", "-c:a", "aac", "-b:a", "192k", "-ac", "2", "-shortest"));
                } else {
                    cmd.addAll(List.of("-c", "copy"));
                }
                cmd.addAll(List.of("-movflags", "+faststart", out.toString()));
                ProcessBuilder pb = new ProcessBuilder(cmd);
                pb.redirectOutput(ProcessBuilder.Redirect.DISCARD);
                pb.redirectError(ProcessBuilder.Redirect.appendTo(videosDir().resolve(".ffmpeg.log").toFile()));
                Process mux = pb.start();
                if (mux.waitFor(120, TimeUnit.SECONDS) && mux.exitValue() == 0 && Files.isRegularFile(out)) {
                    long secs = Math.round(clipEnd - clipStart);
                    long mb = Math.max(1, Files.size(out) / (1024 * 1024));
                    String dur = secs / 60 + ":" + String.format(Locale.ROOT, "%02d", secs % 60);
                    say("Replay saved", out.getFileName() + "  ·  " + dur + "  ·  " + mb + " MB", out.toString());
                } else {
                    mux.destroyForcibly();
                    say("Could not save the replay", "See videos/.ffmpeg.log", null);
                }
            } catch (Exception e) {
                say("Could not save the replay", String.valueOf(e.getMessage()), null);
            } finally {
                deleteDir(clip);
                replaySaving.set(false);
            }
        }, "ChromaVisuals-ReplaySave");
        t.setDaemon(true);
        t.start();
        return true;
    }

    private static void deleteDir(Path dir) {
        if (dir == null || !Files.isDirectory(dir)) {
            return;
        }
        try (var walk = Files.walk(dir)) {
            walk.sorted(java.util.Comparator.reverseOrder()).forEach(p -> {
                try {
                    Files.deleteIfExists(p);
                } catch (IOException ignored) {
                    // файл занят - удалится в следующий раз
                }
            });
        } catch (IOException ignored) {
            // нет папки
        }
    }

    /** Открыть папку с видео. */
    public static void openFolder() {
        try {
            Path dir = videosDir();
            Files.createDirectories(dir);
            File target = dir.toFile();
            net.minecraft.util.Util.getPlatform().openPath(target.toPath());
        } catch (Exception ignored) {
            // нет файлового менеджера
        }
    }
}
