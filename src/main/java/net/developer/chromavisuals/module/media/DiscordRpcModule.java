package net.developer.chromavisuals.module.media;

import com.google.gson.JsonArray;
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

import java.util.Objects;

/**
 * Discord Rich Presence: в профиле Discord видно, что вы играете - одиночная игра или сервер,
 * измерение, здоровье или текущий трек, время в игре и голова вашего скина.
 * Нужен ID приложения из Discord Developer Portal (бесплатно, 1 минута).
 */
public class DiscordRpcModule extends Module {

    /**
     * Встроенное приложение ChromaVisuals в Discord Developer Portal: игрокам ничего не нужно настраивать.
     * В приложении в Rich Presence → Art Assets загружена картинка с ключом {@link #DEFAULT_IMAGE}.
     */
    private static final String DEFAULT_APP_ID = "1582514150150508636";
    private static final String DEFAULT_IMAGE = "logo";

    private final TextSetting appId = register(new TextSetting("Application ID",
            "Your own Discord app ID. Empty = ChromaVisuals",
            "", "empty = ChromaVisuals", 24));
    private final TextSetting largeImage = register(new TextSetting("Large Image",
            "Image name from your app or an https link. Empty = logo",
            "", "empty = skin head", 200));
    private final BooleanSetting showServer = register(new BooleanSetting("Show Server Address",
            "Show which server you play on (off: just \"Multiplayer\")", false));
    private final BooleanSetting showWorld = register(new BooleanSetting("Show World Name",
            "Show the name of your singleplayer world", true));
    private final ModeSetting secondLine = register(new ModeSetting("Second Line",
            "Second line: the playing track or the dimension",
            new String[]{"Dimension", "Health", "Music", "Off"}, 0));
    private final BooleanSetting head = register(new BooleanSetting("Skin Head",
            "Small picture of your skin's head with your nickname", true));
    private final BooleanSetting elapsed = register(new BooleanSetting("Elapsed Time",
            "Show how long you have been in this world", true));
    private final BooleanSetting players = register(new BooleanSetting("Player Count",
            "Show the number of players on the server, e.g. (12 of 100)", true));
    private final BooleanSetting recording = register(new BooleanSetting("Show Recording",
            "Show \"Recording a video\" while the Video Recorder is on", true));

    private final BooleanSetting priority = register(new BooleanSetting("Priority Over Other Apps",
            "Keep this status on top of other activities like launchers: it is placed again every half a minute, "
                    + "so Discord sees it as the newest one", true));

    private final ModeSetting language = register(new ModeSetting("Status Language",
            "Language of the text your friends see in Discord", new String[]{"English", "Русский"}, 0));

    private volatile String pending;
    private volatile boolean running;
    private volatile Thread worker;
    private long sessionStart;
    private String sessionKey = "";
    private int ticks;
    private boolean usesMedia;
    private boolean askForId;

    public DiscordRpcModule() {
        super("Discord RPC", "Show your game in Discord", Category.MEDIA, true);
    }

    @Override
    protected void onEnable() {
        this.running = true;
        this.pending = null;
        this.ticks = 0;
        this.worker = new Thread(this::loop, "ChromaVisuals-DiscordRPC");
        this.worker.setDaemon(true);
        this.worker.start();
        this.askForId = true;
    }

    private static void notify(String title, String text, boolean error) {
        Minecraft.getInstance().execute(() -> NotificationsModule.push(title, text,
                error ? 0xFFE5484D : 0xFF5865F2, new ItemStack(error ? Items.BARRIER : Items.NAME_TAG)));
    }

    @Override
    protected void onDisable() {
        this.running=false;
        Thread t=worker;worker=null;
        if(t!=null)t.interrupt();
        this.setMedia(false);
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
        this.setMedia(this.secondLine.get().equals("Music"));
        if (this.askForId && Minecraft.getInstance().player != null) {
            this.askForId = false;
            if (this.effectiveId().isBlank()) {
                notify("Discord RPC", "Paste your Application ID in the settings", false);
            }
        }
        if (this.ticks++ % 20 != 0) {
            return;
        }
        this.pending = this.build(Minecraft.getInstance()).toString();
    }

    private String effectiveId() {
        String own = this.appId.get().trim();
        return own.isEmpty() ? DEFAULT_APP_ID : own;
    }

    private String t(String en, String ru) {
        return this.language.index() == 1 ? ru : en;
    }

    private JsonObject build(Minecraft mc) {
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
                details = this.showWorld.get() ? t("Singleplayer", "Одиночная игра") + " · " + world : t("Singleplayer", "Одиночная игра");
                key = "sp:" + world;
            } else if (server != null) {
                details = this.showServer.get() && !net.developer.chromavisuals.module.overview.StreamerModeModule.hideServer() ? t("Playing on ", "Играет на ") + server.ip : t("Multiplayer", "Сетевая игра");
                key = "mp:" + server.ip;
                if (this.players.get() && server.players != null && server.players.max() > 0) {
                    JsonObject party = new JsonObject();
                    party.addProperty("id", Integer.toHexString(Objects.hash(server.ip)));
                    JsonArray size = new JsonArray();
                    int online = mc.getConnection() != null ? mc.getConnection().getOnlinePlayers().size() : server.players.online();
                    size.add(Math.max(1, online));
                    size.add(Math.max(online, server.players.max()));
                    party.add("size", size);
                    a.add("party", party);
                }
            } else {
                details = t("Multiplayer", "Сетевая игра");
                key = "mp";
            }

            String dim = this.dimension(mc.level);
            state = switch (this.secondLine.get()) {
                case "Health" -> "❤ " + Math.round(mc.player.getHealth()) + "/" + Math.round(mc.player.getMaxHealth()) + " · " + dim;
                case "Music" -> {
                    MediaSession.Track t = MediaSession.pick(MediaSession.SOURCE_ANY);
                    yield t != null && t.playing()
                            ? "♪ " + (t.artist().isEmpty() ? t.title() : t.artist() + " - " + t.title())
                            : dim;
                }
                case "Off" -> null;
                default -> dim;
            };
        }

        if (this.recording.get() && VideoRecorder.isRecording()) {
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
        if (this.elapsed.get()) {
            JsonObject ts = new JsonObject();
            ts.addProperty("start", this.sessionStart);
            a.add("timestamps", ts);
        }

        JsonObject assets = new JsonObject();
        boolean hideName = net.developer.chromavisuals.module.overview.StreamerModeModule.hideName();
        String name = hideName ? net.developer.chromavisuals.module.overview.StreamerModeModule.fakeName() : mc.getUser().getName();
        String headUrl = "https://mc-heads.net/avatar/" + mc.getUser().getProfileId().toString().replace("-", "") + "/128";
        String large = this.largeImage.get().trim();
        if (large.isEmpty() && this.appId.get().isBlank() && !DEFAULT_APP_ID.isEmpty()) {
            large = DEFAULT_IMAGE; // логотип мода из встроенного приложения
        }
        if (large.isEmpty() && hideName) {
            large = DEFAULT_IMAGE; // голову скина на стриме не показываем
        }
        if (large.isEmpty()) {
            assets.addProperty("large_image", headUrl);
            assets.addProperty("large_text", name);
        } else {
            assets.addProperty("large_image", large);
            assets.addProperty("large_text", "Minecraft " + SharedConstants.getCurrentVersion().name());
            if (this.head.get() && !hideName) {
                assets.addProperty("small_image", headUrl);
                assets.addProperty("small_text", name);
            }
        }
        a.add("assets", assets);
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

        while(running&&worker==Thread.currentThread()){
            try {
                Thread.sleep(1000);
            } catch (InterruptedException e) {
                break;
            }
            if(!running||worker!=Thread.currentThread())break;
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
                    ipc=DiscordIpc.connect(id);
                    if(!running||worker!=Thread.currentThread())break;
                    usedId = id;
                    sent = null;
                    lastError = null;
                    String user = ipc.user;
                    notify("Discord connected", user == null ? "Rich Presence is on" : user, false);
                } catch (Exception e) {
                    nextTry = now + 15_000;
                    String msg = e.getMessage() == null ? "Discord is not running" : e.getMessage();
                    if (!msg.equals(lastError) && !msg.startsWith("Discord is not")) {
                        notify("Discord RPC error", msg, true);
                    }
                    lastError = msg;
                    continue;
                }
            }
            String want = this.pending;
            // Приоритет: раз в 30 секунд снимаем и ставим статус заново, чтобы он был самым свежим
            boolean reassert = want != null && want.equals(sent) && this.priority.get() && now - lastSend >= 30_000;
            if (want == null || (want.equals(sent) && !reassert) || now - lastSend < 5000) {
                continue;
            }
            try {
                if (reassert) {
                    ipc.setActivity(null);
                }
                ipc.setActivity(JsonParser.parseString(want).getAsJsonObject());
                sent = want;
                lastSend = now;
            } catch (Exception e) {
                ipc.close();
                ipc = null;
                nextTry = now + 5000;
            }
        }

        if (ipc != null) {
            try {
                if(worker==null||worker==Thread.currentThread())ipc.setActivity(null);
            } catch (Exception ignored) {
                // Discord уже закрыт
            }
            ipc.close();
        }
    }

}
