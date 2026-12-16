package net.developer.chromavisuals.module.media;

import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.Translations;
import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.HudDraggable;
import net.developer.chromavisuals.api.module.KeybindSetting;
import net.developer.chromavisuals.api.module.ModeSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.client.ActionKey;
import net.developer.chromavisuals.client.HudStyle;
import net.developer.chromavisuals.client.ModFont;
import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.developer.chromavisuals.media.record.FFmpeg;
import net.developer.chromavisuals.media.record.SystemAudio;
import net.developer.chromavisuals.media.record.VideoRecorder;
import net.developer.chromavisuals.module.hud.NotificationsModule;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;

import java.util.Locale;

/**
 * Запись видео прямо из игры (F9): кадры берутся с видеокарты и сжимаются FFmpeg
 * аппаратным кодировщиком (NVIDIA / AMD / Intel) или процессором. На Windows пишется и звук системы.
 * Видео сохраняются в .minecraft/videos.
 */
public class VideoRecorderModule extends Module implements HudDraggable {

    private final KeybindSetting recordKey = register(new KeybindSetting("Record Key", GLFW.GLFW_KEY_F9));
    private final KeybindSetting replayKey = register(new KeybindSetting("Save Replay Key", GLFW.GLFW_KEY_F10));
    private final BooleanSetting replayBuffer = register(new BooleanSetting("Replay Buffer",
            "Keep recording the last seconds in the background, so you can save what just happened with the Save "
                    + "Replay Key (F10). Uses the same preset as normal recording", false));
    private final ModeSetting replayLength = register(new ModeSetting("Replay Length",
            "How many last seconds the Save Replay Key saves", new String[]{"15 s", "30 s", "60 s", "120 s"}, 1));
    private final ModeSetting preset = register(new ModeSetting("Preset",
            "Auto picks settings for your PC and video card. Weak PC: 480p 30 FPS (720p with a video card encoder) and the "
                    + "fastest compression. Integrated GPU: for built-in Intel HD/UHD/Iris and AMD Vega/Radeon Graphics, "
                    + "720p 30 FPS through the built-in encoder. Custom: use FPS, Resolution and Quality below",
            new String[]{"Auto", "Weak PC", "Integrated GPU", "Balanced", "Quality", "Custom"}, 0));
    private final ModeSetting fps = register(new ModeSetting("FPS", "Frames per second of the video (Custom preset)",
            new String[]{"24", "30", "60"}, 1));
    private final ModeSetting resolution = register(new ModeSetting("Resolution",
            "Video height (Custom preset). Native = the size of the game window",
            new String[]{"Native", "1440p", "1080p", "720p", "480p", "360p"}, 3));
    private final ModeSetting quality = register(new ModeSetting("Quality",
            "Higher quality means bigger files (Custom preset)", new String[]{"Low", "Medium", "High"}, 1));
    private final ModeSetting encoder = register(new ModeSetting("Encoder",
            "Auto picks your video card's encoder (NVIDIA, AMD, Intel, or the Windows one that works on almost any PC) "
                    + "and falls back to the CPU",
            new String[]{"Auto", "NVIDIA", "AMD", "Intel", "Windows", "CPU"}, 0));
    private final BooleanSetting sound = register(new BooleanSetting("System Sound",
            "Record everything you hear: game, music, voice chat (Windows)", true));
    private final BooleanSetting download = register(new BooleanSetting("Auto-download FFmpeg",
            "Allow downloading FFmpeg once (about 90 MB) from the official BtbN builds on GitHub if it is missing", false));
    private final BooleanSetting indicator = register(new BooleanSetting("REC Indicator",
            "Show the red REC mark with the time (it is also visible in the video)", true));
    private final NumberSetting x = register(new NumberSetting("Indicator X", "Horizontal position (-1 = centered)", -1, 4000, 1, -1, " px"));
    private final NumberSetting y = register(new NumberSetting("Indicator Y", "Vertical position", 0, 4000, 1, 6, " px"));

    private int lastWidth = 90;
    private boolean pendingRecord;
    private long nextReplayTry;
    private int seenFailures;
    private String lastVideo;
    private long lastVideoAt;

    public VideoRecorderModule() {
        super("Video Recorder", "Record videos right in the game with the Record Key (F9), or save the last 30 seconds "
                + "with F10 (Replay Buffer). Uses your video card, saves to the videos folder, with system sound on Windows",
                Category.MEDIA, true);
        this.x.setVisible(false);
        this.y.setVisible(false);
        this.sound.setVisible(SystemAudio.supported());
        this.download.setVisible(FFmpeg.canDownload());
        VideoRecorder.setListener(msg -> {
            boolean good = msg[0].startsWith("Video saved") || msg[0].startsWith("Recording started")
                    || msg[0].startsWith("Replay");
            ItemStack icon = new ItemStack(msg[0].startsWith("Video saved") || msg[0].startsWith("Replay saved")
                    ? Items.PAINTING : msg[0].startsWith("Replay") ? Items.CLOCK : Items.SPYGLASS);
            String text = msg[1];
            if (msg[2] != null) {
                this.lastVideo = msg[2];
                this.lastVideoAt = System.currentTimeMillis();
                text = text + "  ·  Alt+O";
            }
            NotificationsModule.push(msg[0], text, good ? 0xFF3DD68C : 0xFFE5484D, icon);
            if (!good && !msg[0].startsWith("Downloading") && !msg[0].startsWith("Saving")) {
                // ошибки пишем и в чат: уведомление быстро исчезает (или уведомления выключены)
                net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
                if (mc.gui != null && mc.level != null) {
                    mc.gui.getChat().addClientSystemMessage(net.minecraft.network.chat.Component.literal("[Video Recorder] ")
                            .withStyle(net.minecraft.ChatFormatting.RED)
                            .append(net.minecraft.network.chat.Component.literal(Translations.description(msg[0])
                                    + (text.isEmpty() ? "" : ": " + Translations.description(text))).withStyle(net.minecraft.ChatFormatting.GRAY)));
                }
            }
        });
    }

    private VideoRecorder.Options options() {
        return this.options(0);
    }

    private int replaySecondsSetting() {
        return Integer.parseInt(this.replayLength.get().replace(" s", ""));
    }

    private VideoRecorder.Options options(int replaySeconds) {
        int h = switch (this.resolution.get()) {
            case "1440p" -> 1440;
            case "1080p" -> 1080;
            case "720p" -> 720;
            case "480p" -> 480;
            case "360p" -> 360;
            default -> 100_000;
        };
        return new VideoRecorder.Options(this.preset.get(), Integer.parseInt(this.fps.get()), h, this.quality.index(),
                this.encoder.get(), this.sound.get(), this.download.get(), replaySeconds);
    }

    @Override
    public void onTick() {
        Minecraft mc = Minecraft.getInstance();
        long now = System.currentTimeMillis();
        if (VideoRecorder.failures() != this.seenFailures) {
            // не получилось запустить - не пытаемся запустить буфер повтора каждую секунду
            this.seenFailures = VideoRecorder.failures();
            this.nextReplayTry = now + 5 * 60_000L;
        }

        if (ActionKey.pressed(this.recordKey)) {
            if (VideoRecorder.replayMode()) {
                // обычная запись вместо буфера повтора; буфер вернётся после неё
                this.pendingRecord = true;
                VideoRecorder.stop();
            } else {
                VideoRecorder.toggle(this.options());
            }
        }
        if (this.pendingRecord && VideoRecorder.state() == VideoRecorder.State.IDLE) {
            this.pendingRecord = false;
            VideoRecorder.start(this.options());
        }

        if (ActionKey.pressed(this.replayKey)) {
            if (VideoRecorder.isReplay()) {
                if (VideoRecorder.replaySaving()) {
                    NotificationsModule.push("Saving the replay…", "", 0xFFFFC14D, new ItemStack(Items.CLOCK));
                } else {
                    VideoRecorder.saveReplay();
                    NotificationsModule.push("Saving the replay…", "Last " + VideoRecorder.replaySeconds() + " s",
                            0xFF3DD68C, new ItemStack(Items.CLOCK));
                }
            } else if (VideoRecorder.isRecording()) {
                NotificationsModule.push("Replay buffer is paused", "Stop the recording (F9) first", 0xFFFFC14D,
                        new ItemStack(Items.CLOCK));
            } else if (!this.replayBuffer.get()) {
                this.replayBuffer.set(true);
                this.nextReplayTry = 0;
                NotificationsModule.push("Replay buffer on", "Press it again in a few seconds to save a clip",
                        0xFF3DD68C, new ItemStack(Items.CLOCK));
            } else {
                NotificationsModule.push("Replay buffer is starting", "Try again in a few seconds", 0xFFFFC14D,
                        new ItemStack(Items.CLOCK));
            }
        }

        // буфер повтора работает, пока вы в мире
        boolean wantReplay = this.replayBuffer.get() && mc.level != null && !this.pendingRecord;
        if (wantReplay && VideoRecorder.state() == VideoRecorder.State.IDLE && now >= this.nextReplayTry) {
            this.nextReplayTry = now + 3000;
            VideoRecorder.start(this.options(this.replaySecondsSetting()));
        } else if (VideoRecorder.isReplay() && (!wantReplay
                || VideoRecorder.replaySeconds() != this.replaySecondsSetting())) {
            VideoRecorder.stop();
        }
        if (this.lastVideo != null && System.currentTimeMillis() - this.lastVideoAt < 10_000
                && mc.screen == null && ActionKey.altDown(mc) && ActionKey.isDown(mc, GLFW.GLFW_KEY_O)) {
            this.lastVideo = null;
            try {
                Util.getPlatform().openPath(VideoRecorder.videosDir());
            } catch (Exception ignored) {
                // нет файлового менеджера
            }
        }
    }

    @Override
    protected void onDisable() {
        VideoRecorder.stop();
    }

    @Override
    public void onClientStopping() {
        VideoRecorder.stop();
    }

    private String line() {
        return switch (VideoRecorder.state()) {
            case RECORDING -> {
                if (VideoRecorder.isReplay()) {
                    yield VideoRecorder.replaySaving() ? Translations.description("Saving the replay…")
                            : "REPLAY  " + VideoRecorder.replaySeconds() + "s";
                }
                long s = VideoRecorder.elapsedMillis() / 1000;
                yield "REC  " + (s / 3600 > 0 ? s / 3600 + ":" : "") + String.format(Locale.ROOT, "%02d:%02d", s / 60 % 60, s % 60);
            }
            case PREPARING -> FFmpeg.downloadProgress >= 0
                    ? Translations.description("Downloading FFmpeg") + " " + Math.round(FFmpeg.downloadProgress * 100) + "%"
                    : Translations.description(VideoRecorder.status());
            case SAVING -> Translations.description("Saving…");
            default -> "";
        };
    }

    @Override
    public void renderHud(GuiGraphicsExtractor g, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        VideoRecorder.State st = VideoRecorder.state();
        if (st == VideoRecorder.State.IDLE || mc.options.hideGui || !ModConfig.hudEnabled) {
            return;
        }
        // буфер повтора: метка только когда он готовится или сохраняет клип
        if (VideoRecorder.replayMode() && !VideoRecorder.replaySaving()
                && st != VideoRecorder.State.PREPARING) {
            if (!this.indicator.get()) {
                return;
            }
        }
        if (st == VideoRecorder.State.RECORDING && !this.indicator.get()) {
            return;
        }
        Font font = mc.font;
        String text = this.line();
        String sub = st == VideoRecorder.State.RECORDING && !VideoRecorder.replaySaving()
                ? VideoRecorder.outputHeight() + "p" + VideoRecorder.fps() : "";
        int w = 18 + ModFont.width(font, text) + (sub.isEmpty() ? 6 : ModFont.width(font, sub) + 14);
        this.lastWidth = w;
        int px = this.hudX();
        int py = Math.round(this.y.get());
        HudStyle.island(g, px, py, w, 16, 1f);

        float pulse = 0.5f + 0.5f * (float) Math.cos(System.currentTimeMillis() / 300.0);
        int dot = VideoRecorder.replayMode()
                ? UiTheme.withAlpha(0xFF3DD68C, 0.5f + 0.5f * pulse)
                : st == VideoRecorder.State.RECORDING
                ? UiTheme.withAlpha(0xFFFF3B3B, 0.45f + 0.55f * pulse)
                : UiTheme.withAlpha(0xFFFFC14D, 0.6f + 0.4f * pulse);
        UiTheme.rrect(g, px + 6, py + 5, 6, 6, 3, dot);
        ModFont.draw(g, font, text, px + 16, py + 4, 0xFFFFFFFF, false);
        if (!sub.isEmpty()) {
            ModFont.draw(g, font, sub, px + 16 + ModFont.width(font, text) + 8, py + 4, UiTheme.TEXT_FAINT, false);
        }
    }

    @Override
    public String hudLabel() {
        return this.name();
    }

    @Override
    public int hudX() {
        int x = Math.round(this.x.get());
        if (x < 0) {
            return (Minecraft.getInstance().getWindow().getGuiScaledWidth() - this.lastWidth) / 2;
        }
        return x;
    }

    @Override
    public int hudY() {
        return Math.round(this.y.get());
    }

    @Override
    public int hudWidth() {
        return this.lastWidth;
    }

    @Override
    public int hudHeight() {
        return 16;
    }

    @Override
    public void setHudPosition(int hx, int hy) {
        this.x.set(hx);
        this.y.set(hy);
    }
}
