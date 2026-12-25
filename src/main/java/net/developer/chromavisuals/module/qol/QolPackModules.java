package net.developer.chromavisuals.module.qol;

import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ModeSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.api.module.TextSetting;
import net.developer.chromavisuals.media.MediaSession;
import net.developer.chromavisuals.module.hud.NotificationsModule;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWVidMode;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;

/** Функции для удобства. Ничего не дают в игре, только экономят время. */
public final class QolPackModules {

    private QolPackModules() {
    }

    /** Кнопка «Переподключиться» на экране отключения от сервера. */
    public static final class ReconnectButtonModule extends Module {
        private final NumberSetting autoDelay = register(new NumberSetting("Auto Reconnect", "Reconnect by itself after this many seconds (0 = off)", 0, 60, 1, 0, " s"));
        private ServerData last;
        private long shownAt;
        private Button button;

        public ReconnectButtonModule() {
            super("Reconnect Button", "Reconnect button after a kick", Category.OVERVIEW, false);
            ClientPlayConnectionEvents.JOIN.register((handler, sender, mc) -> {
                ServerData server = mc.getCurrentServer();
                this.last = server != null && !server.isRealm() ? server : null;
            });
            ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
                if (!this.isEnabled() || !(screen instanceof DisconnectedScreen) || this.last == null) {
                    this.button = null;
                    return;
                }
                ServerData data = this.last;
                this.shownAt = System.currentTimeMillis();
                this.button = Button.builder(Component.literal(this.label(mc)), b -> this.connect(mc))
                        .bounds(w / 2 - 100, h - 30, 200, 20).build();
                Screens.getWidgets(screen).add(this.button);
                ScreenEvents.afterTick(screen).register(s -> {
                    int delay = Math.round(this.autoDelay.get());
                    if (!this.isEnabled() || this.button == null || delay <= 0) {
                        return;
                    }
                    this.button.setMessage(Component.literal(this.label(mc)));
                    if (System.currentTimeMillis() - this.shownAt >= delay * 1000L && mc.screen == s) {
                        this.connect(mc);
                    }
                });
                this.last = data;
            });
        }

        private String label(Minecraft mc) {
            String text = net.developer.chromavisuals.Translations.description("Reconnect");
            int delay = Math.round(this.autoDelay.get());
            if (delay > 0) {
                long left = Math.max(0, delay - (System.currentTimeMillis() - this.shownAt) / 1000);
                text += " (" + left + ")";
            }
            return text;
        }

        @Override protected void onDisable() {
            if (this.button != null) this.button.active = false;
            this.button = null;
        }

        private void connect(Minecraft mc) {
            if (!this.isEnabled() || this.button == null) return;
            ServerData data = this.last;
            this.button = null;
            if (data == null) {
                return;
            }
            ConnectScreen.startConnecting(new TitleScreen(), mc, ServerAddress.parseString(data.ip), data, false, null);
        }
    }

    /** Чат хранит больше сообщений, чем стандартные 100. */
    public static final class ChatHistoryModule extends Module {
        private static ChatHistoryModule instance;
        private final NumberSetting size = register(new NumberSetting("Lines", "How many chat messages to keep", 100, 2000, 50, 500, ""));

        public ChatHistoryModule() {
            super("Chat History+", "Longer chat history", Category.OVERVIEW, false);
            instance = this;
        }

        public static int limit(int vanilla) {
            ChatHistoryModule m = instance;
            return m != null && m.isEnabled() ? Math.max(vanilla, Math.round(m.size.get())) : vanilla;
        }
    }

    /** Глушит выбранные надоедливые звуки. */
    public static final class SoundFiltersModule extends Module {
        private static SoundFiltersModule instance;
        private final BooleanSetting explosions = register(new BooleanSetting("Explosions", "Mute explosion sounds", false));
        private final BooleanSetting thunder = register(new BooleanSetting("Thunder", "Mute thunder", false));
        private final BooleanSetting rain = register(new BooleanSetting("Rain", "Mute rain", false));
        private final BooleanSetting portals = register(new BooleanSetting("Portals", "Mute the Nether portal hum", true));
        private final BooleanSetting villagers = register(new BooleanSetting("Villagers", "Mute villager sounds", false));
        private final BooleanSetting endermen = register(new BooleanSetting("Endermen", "Mute endermen", false));
        private final BooleanSetting bosses = register(new BooleanSetting("Boss Sounds", "Mute wither spawn and dragon death sounds", false));
        private final TextSetting custom = register(new TextSetting("Custom", "Your own list of sound ids or parts of ids, separated by commas", "", "entity.cow, block.anvil", 200));
        private String customCache = "";
        private String[] customParts = new String[0];

        public SoundFiltersModule() {
            super("Sound Filters", "Mute annoying sounds", Category.OVERVIEW, false);
            instance = this;
        }

        public static boolean blocked(Identifier id) {
            SoundFiltersModule m = instance;
            if (m == null || !m.isEnabled() || id == null) {
                return false;
            }
            String p = id.getPath();
            if (m.explosions.get() && p.contains("explode")) {
                return true;
            }
            if (m.thunder.get() && p.startsWith("entity.lightning_bolt")) {
                return true;
            }
            if (m.rain.get() && p.startsWith("weather.rain")) {
                return true;
            }
            if (m.portals.get() && p.equals("block.portal.ambient")) {
                return true;
            }
            if (m.villagers.get() && (p.startsWith("entity.villager") || p.startsWith("entity.wandering_trader"))) {
                return true;
            }
            if (m.endermen.get() && p.startsWith("entity.enderman")) {
                return true;
            }
            if (m.bosses.get() && (p.equals("entity.wither.spawn") || p.equals("entity.ender_dragon.death"))) {
                return true;
            }
            String text = m.custom.get();
            if (!text.equals(m.customCache)) {
                m.customCache = text;
                List<String> parts = new ArrayList<>();
                for (String s : text.split(",")) {
                    String t = s.trim().toLowerCase(Locale.ROOT);
                    if (!t.isEmpty()) {
                        parts.add(t);
                    }
                }
                m.customParts = parts.toArray(new String[0]);
            }
            String full = id.toString();
            for (String part : m.customParts) {
                if (full.contains(part)) {
                    return true;
                }
            }
            return false;
        }
    }

    /** Снижает FPS, когда вы долго ничего не делаете. */
    public static final class AfkFpsModule extends Module {
        private static AfkFpsModule instance;
        private final NumberSetting fps = register(new NumberSetting("FPS", "FPS limit while you are AFK", 5, 60, 1, 15, ""));
        private final NumberSetting after = register(new NumberSetting("After", "Seconds without any action", 10, 600, 10, 60, " s"));
        private long lastActive = System.currentTimeMillis();
        private Vec3 lastPos = Vec3.ZERO;
        private float lastYaw;
        private float lastPitch;
        private double lastMouseX;
        private double lastMouseY;

        public AfkFpsModule() {
            super("AFK FPS Limit", "Lower FPS while AFK", Category.PERFORMANCE, false);
            instance = this;
        }

        @Override protected void onEnable() {
            this.lastActive = System.currentTimeMillis();
        }

        @Override
        public void onTick() {
            Minecraft mc = Minecraft.getInstance();
            LocalPlayer p = mc.player;
            double mx = mc.mouseHandler.xpos();
            double my = mc.mouseHandler.ypos();
            boolean active = mx != this.lastMouseX || my != this.lastMouseY;
            this.lastMouseX = mx;
            this.lastMouseY = my;
            if (p != null) {
                active |= p.position().distanceToSqr(this.lastPos) > 0.0004 || Math.abs(p.getYRot() - this.lastYaw) > 0.1f
                        || Math.abs(p.getXRot() - this.lastPitch) > 0.1f || p.swinging || p.isUsingItem();
                this.lastPos = p.position();
                this.lastYaw = p.getYRot();
                this.lastPitch = p.getXRot();
            }
            if (active) {
                this.lastActive = System.currentTimeMillis();
            }
        }

        /** Лимит FPS сейчас, 0 = без лимита. */
        public static int limit() {
            AfkFpsModule m = instance;
            if (m == null || !m.isEnabled()) {
                return 0;
            }
            return System.currentTimeMillis() - m.lastActive > m.after.get() * 1000L ? Math.round(m.fps.get()) : 0;
        }
    }

    /** F5 пропускает вид спереди. */
    public static final class SkipFrontViewModule extends Module {
        private static SkipFrontViewModule instance;

        public SkipFrontViewModule() {
            super("Skip Front View", "F5 skips the front view", Category.OVERVIEW, false);
            instance = this;
        }

        public static boolean active() {
            return instance != null && instance.isEnabled();
        }
    }

    /** Звук игры затихает, когда окно не в фокусе. */
    public static final class MuteUnfocusedModule extends Module {
        private final NumberSetting volume = register(new NumberSetting("Volume", "Game volume while the window is in the background", 0, 1, 0.05f, 0, ""));
        private float gain = 1f;

        public MuteUnfocusedModule() {
            super("Mute When Unfocused", "Quieter game in other windows", Category.OVERVIEW, false);
        }

        @Override
        public void onTick() {
            Minecraft mc = Minecraft.getInstance();
            float target = mc.isWindowActive() ? 1f : this.volume.get();
            if (Math.abs(target - this.gain) < 0.001f) {
                return;
            }
            this.gain += Math.signum(target - this.gain) * Math.min(Math.abs(target - this.gain), 0.1f);
            apply(this.gain);
        }

        @Override
        protected void onDisable() {
            this.gain = 1f;
            apply(1f);
        }

        private static void apply(float g) {
            Minecraft mc = Minecraft.getInstance();
            // Attenuate only the actual master output, without replacing the
            // player's configured master or per-category slider values.
            float base = mc.options.getSoundSourceVolume(SoundSource.MASTER);
            mc.getSoundManager().updateCategoryVolume(SoundSource.MASTER, base * g);
        }
    }

    /** Окно без рамки на весь экран: быстрый Alt+Tab, как у оконного режима. */
    public static final class BorderlessWindowModule extends Module {
        private int[] saved;
        private boolean originalFullscreen;
        private int originalDecorated;

        public BorderlessWindowModule() {
            super("Borderless Window", "Borderless fullscreen", Category.PERFORMANCE, false);
        }

        @Override
        protected void onEnable() {
            Minecraft mc = Minecraft.getInstance();
            long h = mc.getWindow().handle();
            originalFullscreen = mc.getWindow().isFullscreen();
            originalDecorated = GLFW.glfwGetWindowAttrib(h, GLFW.GLFW_DECORATED);
            if (originalFullscreen) {
                mc.getWindow().toggleFullScreen();
                mc.options.fullscreen().set(false);
            }
            int[] x = new int[1];
            int[] y = new int[1];
            int[] w = new int[1];
            int[] ht = new int[1];
            GLFW.glfwGetWindowPos(h, x, y);
            GLFW.glfwGetWindowSize(h, w, ht);
            this.saved = new int[]{x[0], y[0], w[0], ht[0]};
            long monitor = GLFW.glfwGetPrimaryMonitor();
            // окно на том мониторе, где оно сейчас (по центру окна)
            org.lwjgl.PointerBuffer monitors = GLFW.glfwGetMonitors();
            if (monitors != null) {
                int cx = x[0] + w[0] / 2;
                int cy = y[0] + ht[0] / 2;
                for (int i = 0; i < monitors.limit(); i++) {
                    long m = monitors.get(i);
                    GLFWVidMode mode = GLFW.glfwGetVideoMode(m);
                    int[] mx = new int[1];
                    int[] my = new int[1];
                    GLFW.glfwGetMonitorPos(m, mx, my);
                    if (mode != null && cx >= mx[0] && cx < mx[0] + mode.width() && cy >= my[0] && cy < my[0] + mode.height()) {
                        monitor = m;
                    }
                }
            }
            GLFWVidMode mode = GLFW.glfwGetVideoMode(monitor);
            if (mode == null) {
                this.setEnabled(false);
                return;
            }
            int[] mx = new int[1];
            int[] my = new int[1];
            GLFW.glfwGetMonitorPos(monitor, mx, my);
            GLFW.glfwSetWindowAttrib(h, GLFW.GLFW_DECORATED, GLFW.GLFW_FALSE);
            GLFW.glfwSetWindowPos(h, mx[0], my[0]);
            GLFW.glfwSetWindowSize(h, mode.width(), mode.height());
        }

        @Override
        protected void onDisable() { restoreWindow(); }

        @Override public void onClientStopping() { restoreWindow(); }

        private void restoreWindow() {
            if (saved == null) return;
            Minecraft mc = Minecraft.getInstance();
            long h = mc.getWindow().handle();
            GLFW.glfwSetWindowAttrib(h, GLFW.GLFW_DECORATED, originalDecorated);
            GLFW.glfwSetWindowPos(h, saved[0], saved[1]);
            GLFW.glfwSetWindowSize(h, saved[2], saved[3]);
            if (originalFullscreen && !mc.getWindow().isFullscreen()) {
                mc.getWindow().toggleFullScreen();
                mc.options.fullscreen().set(true);
            }
            saved = null;
        }
    }

    /** Открывает чат с вашими координатами: осталось нажать Enter. */
    public static final class ShareCoordinatesModule extends Module {
        public ShareCoordinatesModule() {
            super("Share Coordinates", "Key: your coordinates to chat", Category.WORLD, false);
        }

        @Override
        protected void onEnable() {
            Minecraft mc = Minecraft.getInstance();
            LocalPlayer p = mc.player;
            if (p != null && mc.level != null) {
                String dim = mc.level.dimension().identifier().getPath().replace("the_", "");
                String text = "X: " + p.getBlockX() + " Y: " + p.getBlockY() + " Z: " + p.getBlockZ() + " (" + dim + ")";
                mc.setScreen(new ChatScreen(text, false));
            }
            this.setEnabled(false);
        }
    }

    /** Уведомление при смене трека в плеере. */
    public static final class TrackToastModule extends Module {
        private final ModeSetting source = register(new ModeSetting("Source", "Which player to follow", new String[]{"YouTube Music", "Spotify", "Yandex Music", "Any"}, 3));
        private String lastKey;
        private int timer;

        public TrackToastModule() {
            super("Track Change Toast", "Toast when the song changes", Category.MEDIA, false);
        }

        @Override
        protected void onEnable() {
            MediaSession.acquire();
            this.lastKey = null;
        }

        @Override
        protected void onDisable() {
            MediaSession.release();
        }

        @Override
        public void onTick() {
            if (++this.timer < 10) {
                return;
            }
            this.timer = 0;
            MediaSession.Track t = MediaSession.pick(this.source.index());
            if (t == null || t.title() == null || t.title().isBlank() || !t.playing()) {
                return;
            }
            String key = t.artist() + "\u0000" + t.title();
            if (this.lastKey != null && !this.lastKey.equals(key)) {
                String text = t.artist() == null || t.artist().isBlank() ? t.title() : t.artist() + " - " + t.title();
                NotificationsModule.push("Now playing", text, 0xFF1DB954, new ItemStack(Items.MUSIC_DISC_CAT));
            }
            this.lastKey = key;
        }
    }

    /** Медиа-клавиша Windows (плей/пауза, следующий, предыдущий трек). */
    public abstract static class MediaKeyModule extends Module {
        private final int vk;

        MediaKeyModule(String name, String desc, int vk) {
            super(name, desc, Category.MEDIA, false);
            this.vk = vk;
        }

        @Override
        protected void onEnable() {
            // встроенный плеер управляется напрямую
            if (MediaKeyRouting.localPlayback(this.vk)
                    && net.developer.chromavisuals.media.player.MusicPlayer.current() != null) {
                switch (this.vk) {
                    case 0xB0 -> net.developer.chromavisuals.media.player.MusicPlayer.next();
                    case 0xB1 -> net.developer.chromavisuals.media.player.MusicPlayer.previous();
                    default -> net.developer.chromavisuals.media.player.MusicPlayer.togglePause();
                }
            } else if (MediaSession.WINDOWS) {
                press(this.vk);
            }
            this.setEnabled(false);
        }

        private static void press(int vk) {
            String script = "$k = Add-Type -MemberDefinition '[DllImport(\"user32.dll\")] public static extern void keybd_event(byte b, byte s, uint f, UIntPtr e);' -Name K -Namespace Cv -PassThru;"
                    + "$k::keybd_event(" + vk + ", 0, 1, [UIntPtr]::Zero);"
                    + "$k::keybd_event(" + vk + ", 0, 3, [UIntPtr]::Zero)";
            String encoded = Base64.getEncoder().encodeToString(script.getBytes(StandardCharsets.UTF_16LE));
            Thread thread = new Thread(() -> {
                try {
                    new ProcessBuilder("powershell", "-NoProfile", "-NonInteractive", "-WindowStyle", "Hidden", "-EncodedCommand", encoded)
                            .redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start().waitFor();
                } catch (Exception ignored) {
                    // нет PowerShell - ничего не делаем
                }
            }, "ChromaVisuals media key");
            thread.setDaemon(true);
            thread.start();
        }
    }

    public static final class PlayPauseModule extends MediaKeyModule {
        public PlayPauseModule() {
            super("Play/Pause", "Key: play or pause music", 0xB3);
        }
    }

    public static final class NextTrackModule extends MediaKeyModule {
        public NextTrackModule() {
            super("Next Track", "Key: next song", 0xB0);
        }
    }

    public static final class PreviousTrackModule extends MediaKeyModule {
        public PreviousTrackModule() {
            super("Previous Track", "Key: previous song", 0xB1);
        }
    }
}
