package net.developer.chromavisuals.module.media;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ModeSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.TextSetting;
import net.developer.chromavisuals.media.MediaSession;
import net.developer.chromavisuals.media.discord.DiscordIpc;
import net.developer.chromavisuals.media.record.VideoRecorder;
import net.developer.chromavisuals.module.hud.NotificationsModule;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

import net.fabricmc.loader.api.FabricLoader;
import net.developer.chromavisuals.Translations;
import net.developer.chromavisuals.module.overview.StreamerModeModule;

/** Optional Discord Rich Presence, gated by separate device-local permission. */
public class DiscordRpcModule extends Module {

    /** Built-in Discord application with the ChromaVisuals logo asset. */
    private static final String DEFAULT_APP_ID = "1582514150150508636";
    private final DiscordPermission permission = new DiscordPermission(FabricLoader.getInstance().getConfigDir()
            .resolve("chromavisuals").resolve("discord-permission.txt"));

    private final BooleanSetting allowSharing = register(localFlag("Allow Discord Sharing",
            "Explicitly allow Discord to receive your game activity. Review the local sharing options below; Discord may display data to others.", DiscordPermission.ALLOW));

    private final TextSetting appId = register(new TextSetting("Application ID",
            "Your own Discord app ID. Empty = ChromaVisuals",
            "", "empty = ChromaVisuals", 24));
    private final TextSetting largeImage = register(new TextSetting("Large Image",
            "Image asset key or HTTPS link (separate URL permission required). Empty = built-in logo if available.",
            "", "empty = logo", 200));
    private final BooleanSetting showServer = register(localFlag("Show Server Address",
            "Share the server address in Discord; Streamer Mode can hide it.", DiscordPermission.SERVER));
    private final BooleanSetting showWorld = register(localFlag("Show World Name",
            "Share the singleplayer world name in Discord; hidden during Streamer Mode.", DiscordPermission.WORLD));
    private final ModeSetting secondLine = register(new ModeSetting("Second Line",
            "Share dimension, health, or current music metadata with Discord. Off sends no second line.",
            new String[]{"Dimension", "Health", "Music", "Off"}, DiscordPermission.LINE_OFF) {
        @Override public int index() { return permission.state().line(); }
        @Override public String get() { return modes()[index()]; }
        @Override public void setIndex(int index) {
            if (Math.clamp(index, 0, DiscordPermission.LINE_OFF) == index()) return;
            stopWorker();
            if (!permission.setLine(index)) permissionError();
        }
        @Override public void next() { setIndex((index()+1)%modes().length); }
        // Local scope cannot be granted or changed by the ordinary config/profile import.
        public boolean portable() { return false; }
        @Override public String serialize() { return "3"; }
        @Override public void deserialize(String raw) {}
    });
    private final BooleanSetting head = register(localFlag("Skin Head",
            "Share your Minecraft nickname and UUID-based avatar URL; Discord may fetch the image from mc-heads.net.", DiscordPermission.HEAD));
    private final BooleanSetting elapsed = register(localFlag("Elapsed Time",
            "Share when you entered the current game session.", DiscordPermission.ELAPSED));
    private final BooleanSetting players = register(localFlag("Player Count",
            "Share player counts as text only, never a server-derived party ID.", DiscordPermission.PLAYERS));
    private final BooleanSetting recording = register(localFlag("Show Recording",
            "Share when you are recording a video.", DiscordPermission.RECORDING));
    private final BooleanSetting externalImage = register(localFlag("Allow External Image URL",
            "Allow Discord to fetch the configured HTTPS picture. The remote image host may receive requests.", DiscordPermission.IMAGE_URL));

    private final BooleanSetting priority = register(new BooleanSetting("Priority Over Other Apps",
            "Keep this status on top of other activities like launchers: it is placed again every half a minute, "
                    + "so Discord sees it as the newest one", true));

    private final ModeSetting language = register(new ModeSetting("Status Language",
            "Language of the text your friends see in Discord", new String[]{"English", "Русский"}, 0));

    private record Streaming(boolean active, boolean hideName, boolean hideServer) {}
    private record Pending(DiscordPermission.State permission, String json) {}
    private volatile Pending pending;
    private Streaming stream;
    private java.lang.ref.WeakReference<Level> lastWorld = new java.lang.ref.WeakReference<>(null);
    private boolean inWorld;
    private volatile boolean running;
    private volatile Thread worker;
    private long sessionStart;
    private String sessionKey = "";
    private int ticks;
    private boolean usesMedia;

    public DiscordRpcModule() {
        super("Discord RPC", "Show game activity in Discord (local permission required)", Category.MEDIA, false);
        // The regular module tick stops at the title screen; retire stale world status there too.
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (mc.player == null) onTick();
        });
    }

    private BooleanSetting localFlag(String name, String description, int flag) {
        return new BooleanSetting(name, description, false) {
            @Override public boolean get() { return permission.state().has(flag); }
            @Override public void set(boolean value) {
                if (value == get()) return;
                stopWorker();
                if (!permission.setFlag(flag, value)) permissionError();
            }
            @Override public void toggle() { set(!get()); }
            // The device-local marker, never a config value, authorizes sharing.
            public boolean portable() { return false; }
            @Override public String serialize() { return "false"; }
            @Override public void deserialize(String raw) {}
        };
    }

    private static void permissionError() {
        notify("Discord RPC", Translations.description("Could not save the local Discord permission. Sharing is off for this session; check file permissions before restarting."), true);
    }

    @Override
    protected void onEnable() {
        // A legacy saved enabled=true or a scene may enable the card but cannot start IPC.
        // Only the separate device permission + an active module allow the tick to start it.
        ticks = 0;
    }

    private boolean canWork() {
        return running && worker == Thread.currentThread() && permission.state().has(DiscordPermission.ALLOW);
    }

    private void startWorker() {
        // Do not overlap an old worker still clearing its previous activity.
        if (worker != null) return;
        pending = null;
        ticks = 0;
        running = true;
        Thread t = new Thread(this::loop, "ChromaVisuals-DiscordRPC");
        t.setDaemon(true);
        worker = t;
        t.start();
    }

    private static void notify(String title, String text, boolean error) {
        Minecraft.getInstance().execute(() -> NotificationsModule.push(title, text,
                error ? 0xFFE5484D : 0xFF5865F2, new ItemStack(error ? Items.BARRIER : Items.NAME_TAG)));
    }

    private void stopWorker() {
        running = false;
        pending = null;
        Thread t = worker;
        if (t != null) t.interrupt();
        setMedia(false);
    }

    @Override
    protected void onDisable() {
        stopWorker();
    }

    @Override
    public void onClientStopping() {
        this.onDisable();
    }

    private void setMedia(boolean on) {
        if (on != this.usesMedia) {
            this.usesMedia = on;
            if (on) {
                MediaSession.acquire();
            } else {
                MediaSession.release();
            }
        }
    }

    @Override
    public void onTick() {
        DiscordPermission.State scope = permission.state();
        if (!isEnabled() || !scope.has(DiscordPermission.ALLOW)) {
            if (running) stopWorker();
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        Level current = mc.player == null ? null : mc.level;
        boolean playing = current != null;
        if (playing != inWorld || (playing && current != lastWorld.get())) {
            inWorld = playing;
            lastWorld = new java.lang.ref.WeakReference<>(current);
            sessionKey = "";
            if (running) stopWorker();
        }
        // A privacy-level change must invalidate queued text and clear the previous presence.
        Streaming now = new Streaming(StreamerModeModule.active(), StreamerModeModule.hideName(), StreamerModeModule.hideServer());
        if (!now.equals(stream)) {
            stream = now;
            if (running) stopWorker();
        }
        if (worker == null) startWorker();
        if (!running) return;
        setMedia(scope.line() == 2 && !now.active());
        if (ticks++ % 20 != 0) return;
        pending = new Pending(scope, build(mc, scope, now).toString());
    }

    private String effectiveId() {
        String own = this.appId.get().trim();
        return own.isEmpty() ? DEFAULT_APP_ID : own;
    }

    private String t(String en, String ru) {
        return this.language.index() == 1 ? ru : en;
    }

    private JsonObject build(Minecraft mc, DiscordPermission.State scope, Streaming stream) {
        JsonObject a = new JsonObject();
        String details;
        String state = null;
        String key;

        if (mc.level == null || mc.player == null) {
            details = t("In the main menu", "В главном меню");
            key = "menu";
        } else {
            ServerData server = mc.getCurrentServer();
            if (mc.hasSingleplayerServer() && mc.getSingleplayerServer() != null) {
                String world = mc.getSingleplayerServer().getWorldData().getLevelName();
                details = DiscordPresencePolicy.singleplayer(t("Singleplayer", "Одиночная игра"), scope.has(DiscordPermission.WORLD), stream.active(), () -> world);
                key = "sp:" + world;
            } else if (server != null) {
                key = "mp:" + server.ip; // local session timer only, never part of the activity payload
                int online = -1, max = 0;
                if (scope.has(DiscordPermission.PLAYERS) && !stream.hideServer() && server.players != null) {
                    online = mc.getConnection() != null ? mc.getConnection().getOnlinePlayers().size() : server.players.online();
                    max = server.players.max();
                }
                details = DiscordPresencePolicy.multiplayer(t("Multiplayer", "Сетевая игра"), t("Playing on ", "Играет на "),
                        scope.has(DiscordPermission.SERVER), stream.hideServer(), scope.has(DiscordPermission.PLAYERS),
                        () -> server.ip, online, max);
            } else {
                details = t("Multiplayer", "Сетевая игра");
                key = "mp";
            }

            String dim = scope.line() == DiscordPermission.LINE_OFF || stream.active() ? "" : dimension(mc.level);
            state = switch (stream.active() ? DiscordPermission.LINE_OFF : scope.line()) {
                case 1 -> "❤ " + Math.round(mc.player.getHealth()) + "/" + Math.round(mc.player.getMaxHealth()) + " · " + dim;
                case 2 -> {
                    MediaSession.Track t = MediaSession.pick(MediaSession.SOURCE_ANY);
                    yield t != null && t.playing()
                            ? "♪ " + (t.artist().isEmpty() ? t.title() : t.artist() + " - " + t.title())
                            : dim;
                }
                case DiscordPermission.LINE_OFF -> null;
                default -> dim;
            };
        }

        if (scope.has(DiscordPermission.RECORDING) && !stream.active() && VideoRecorder.isRecording()) {
            state = state == null ? t("● Recording a video", "● Записывает видео") : "● REC · " + state;
        }

        if (!key.equals(this.sessionKey)) {
            this.sessionKey = key;
            this.sessionStart = System.currentTimeMillis() / 1000L;
        }

        a.addProperty("details", clip(details));
        if (state != null) {
            a.addProperty("state", clip(state));
        }
        if (scope.has(DiscordPermission.ELAPSED) && !stream.active()) {
            JsonObject ts = new JsonObject();
            ts.addProperty("start", this.sessionStart);
            a.add("timestamps", ts);
        }

        JsonObject assets = DiscordPresencePolicy.assets(this.largeImage.get(), this.appId.get().isBlank(),
                scope.has(DiscordPermission.HEAD), scope.has(DiscordPermission.IMAGE_URL), stream.active(), stream.hideName(),
                "Minecraft " + SharedConstants.getCurrentVersion().name(),
                () -> "https://mc-heads.net/avatar/" + mc.getUser().getProfileId().toString().replace("-", "") + "/128",
                () -> mc.getUser().getName());
        if (assets.size() > 0) a.add("assets", assets);
        a.addProperty("type", 0);
        return a;
    }

    private String dimension(Level level) {
        Identifier id = level.dimension().identifier();
        if (Level.OVERWORLD.equals(level.dimension())) {
            return t("Overworld", "Верхний мир");
        }
        if (Level.NETHER.equals(level.dimension())) {
            return t("The Nether", "Незер");
        }
        if (Level.END.equals(level.dimension())) {
            return t("The End", "Энд");
        }
        String p = id.getPath().replace('_', ' ');
        return p.isEmpty() ? "Unknown" : Character.toUpperCase(p.charAt(0)) + p.substring(1);
    }

    private static String clip(String s) {
        if (s.length() < 2) {
            s = s + "  ";
        }
        return s.length() > 128 ? s.substring(0, 127) + "…" : s;
    }

    private void loop() {
        DiscordIpc ipc = null;
        String sent = null;
        String usedId = null;
        long nextTry = 0;
        long lastSend = 0;
        String lastError = null;

        try {
            while(canWork()){
                try {
                    Thread.sleep(1000);
                } catch (InterruptedException e) {
                    break;
                }
                if(!canWork())break;
                String id=this.effectiveId();
                if (!id.matches("\\d{15,22}")) {
                    if (ipc != null) {
                        ipc.close();
                        ipc = null;
                    }
                    continue;
                }
                if (ipc != null && !id.equals(usedId)) {
                    ipc.close();
                    ipc = null;
                }
                long now = System.currentTimeMillis();
                if (ipc == null) {
                    if (now < nextTry) {
                        continue;
                    }
                    try {
                        if(!canWork())break;
                        ipc=DiscordIpc.connect(id);
                        if(!canWork())break;
                        usedId = id;
                        sent = null;
                        lastError = null;
                        notify("Discord connected", "Rich Presence is on", false);
                    } catch (Exception e) {
                        nextTry = now + 15_000;
                        String msg = e.getMessage() == null ? "Discord is not running" : e.getMessage();
                        if (canWork() && !msg.equals(lastError) && !msg.startsWith("Discord is not")) {
                            notify("Discord RPC error", "Could not connect to Discord", true);
                        }
                        lastError = msg;
                        continue;
                    }
                }
                Pending queued = this.pending;
                if (queued == null || queued.permission() != permission.state() || !canWork()) continue;
                String want = queued.json();
                // Приоритет: раз в 30 секунд снимаем и ставим статус заново, чтобы он был самым свежим
                boolean reassert = want != null && want.equals(sent) && this.priority.get() && now - lastSend >= 30_000;
                if (want == null || (want.equals(sent) && !reassert) || now - lastSend < 5000) {
                    continue;
                }
                try {
                    if (reassert) {
                        ipc.setActivity(null);
                    }
                    if (!canWork() || queued.permission() != permission.state() || queued != pending) continue;
                    ipc.setActivity(JsonParser.parseString(want).getAsJsonObject());
                    sent = want;
                    lastSend = now;
                } catch (Exception e) {
                    ipc.close();
                    ipc = null;
                    nextTry = now + 5000;
                }
            }

        } finally {
            if (ipc != null) {
                try {
                    // Clear only the activity owned by this worker. No other worker can start until exit.
                    ipc.setActivity(null);
                } catch (Exception ignored) {
                    // Discord may already be closed.
                } finally {
                    ipc.close();
                }
            }
            if (worker == Thread.currentThread()) {
                running = false;
                worker = null;
            }
        }
    }

}
