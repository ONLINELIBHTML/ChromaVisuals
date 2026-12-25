package net.developer.chromavisuals.module.qol;

import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ModeSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.media.MediaSession;
import net.developer.chromavisuals.module.hud.NotificationsModule;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/** Ещё функции для удобства. */
public final class QolPack2Modules {

    private QolPack2Modules() {
    }

    /** Заменяет :heart: и другие коды на символы в ваших сообщениях. */
    public static final class ChatEmojisModule extends Module {
        private static final Map<String, String> EMOJI = new LinkedHashMap<>();

        static {
            EMOJI.put(":heart:", "❤");
            EMOJI.put(":star:", "★");
            EMOJI.put(":check:", "✔");
            EMOJI.put(":x:", "✖");
            EMOJI.put(":smile:", "☺");
            EMOJI.put(":sad:", "☹");
            EMOJI.put(":sun:", "☀");
            EMOJI.put(":cloud:", "☁");
            EMOJI.put(":snow:", "❄");
            EMOJI.put(":music:", "♫");
            EMOJI.put(":note:", "♪");
            EMOJI.put(":arrow:", "➜");
            EMOJI.put(":skull:", "☠");
            EMOJI.put(":sword:", "⚔");
            EMOJI.put(":peace:", "☮");
            EMOJI.put(":flower:", "✿");
            EMOJI.put(":shrug:", "¯\\_(ツ)_/¯");
            EMOJI.put(":tableflip:", "(╯°□°)╯︵ ┻━┻");
            EMOJI.put(":lenny:", "( ͡° ͜ʖ ͡°)");
            EMOJI.put(":wave:", "(•◡•)/");
        }

        private static ChatEmojisModule instance;
        private final net.developer.chromavisuals.api.module.BooleanSetting picker = register(new net.developer.chromavisuals.api.module.BooleanSetting(
                "Emoji Panel", "A smile button above the chat line opens a panel with ready emojis. Click one to insert it", true));
        private final net.developer.chromavisuals.api.module.BooleanSetting codes = register(new net.developer.chromavisuals.api.module.BooleanSetting(
                "Codes", "Also turn codes like :heart: into symbols when you send", true));

        /** Показывать ли панель эмодзи в чате. */
        public static boolean pickerEnabled() {
            return instance != null && instance.isEnabled() && instance.picker.get();
        }

        public ChatEmojisModule() {
            super("Chat Emojis", "Emoji panel in chat and :heart: codes", Category.OVERVIEW, false);
            instance = this;
            ClientSendMessageEvents.MODIFY_CHAT.register(message -> {
                if (!this.isEnabled() || !this.codes.get() || message.indexOf(':') < 0) {
                    return message;
                }
                String out = message;
                for (Map.Entry<String, String> e : EMOJI.entrySet()) {
                    out = out.replace(e.getKey(), e.getValue());
                }
                return out;
            });
        }
    }

    /** Сообщение, начатое с «=», считается как пример и не уходит на сервер. */
    public static final class ChatCalculatorModule extends Module {
        public ChatCalculatorModule() {
            super("Chat Calculator", "Type =2*64 in chat to calculate", Category.OVERVIEW, false);
            ClientSendMessageEvents.ALLOW_CHAT.register(message -> {
                if (!this.isEnabled() || !message.startsWith("=") || message.length() < 2) {
                    return true;
                }
                Component reply;
                try {
                    double v = new Parser(message.substring(1)).parse();
                    reply = Component.literal("= " + format(v)).withStyle(ChatFormatting.AQUA);
                    if (Math.abs(v) >= 64 && v == Math.floor(v) && Math.abs(v) < 1e9) {
                        long n = (long) Math.abs(v);
                        reply = reply.copy().append(Component.literal("  (" + n / 64 + " stacks + " + n % 64 + ")").withStyle(ChatFormatting.GRAY));
                    }
                } catch (RuntimeException ex) {
                    // не пример (например смайлик «=)»): отправляем как обычно
                    return true;
                }
                Minecraft.getInstance().gui.getChat().addClientSystemMessage(Component.literal(message.substring(1).trim() + " ").withStyle(ChatFormatting.GRAY).append(reply));
                return false;
            });
        }

        private static String format(double v) {
            if (Double.isNaN(v)) return "undefined";
            if (Double.isInfinite(v)) return v < 0 ? "-∞" : "∞";
            return new BigDecimal(v).setScale(6, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
        }

        /** Простой разбор выражения: + - * / % ^, скобки, sqrt, pi. */
        private static final class Parser {
            private final String s;
            private int pos;

            Parser(String s) {
                this.s = s.replace(" ", "").replace(',', '.').toLowerCase(Locale.ROOT).replace('x', '*').replace(':', '/');
            }

            double parse() {
                double v = this.expr();
                if (this.pos != this.s.length()) {
                    throw new IllegalArgumentException();
                }
                return v;
            }

            private boolean eat(char c) {
                if (this.pos < this.s.length() && this.s.charAt(this.pos) == c) {
                    this.pos++;
                    return true;
                }
                return false;
            }

            private double expr() {
                double v = this.term();
                while (true) {
                    if (this.eat('+')) {
                        v += this.term();
                    } else if (this.eat('-')) {
                        v -= this.term();
                    } else {
                        return v;
                    }
                }
            }

            private double term() {
                double v = this.unary();
                while (true) {
                    if (this.eat('*')) {
                        v *= this.unary();
                    } else if (this.eat('/')) {
                        v /= this.unary();
                    } else if (this.eat('%')) {
                        v %= this.unary();
                    } else {
                        return v;
                    }
                }
            }

            private double power() {
                double base = this.primary();
                // Exponentiation binds more tightly than a unary sign and is right-associative.
                // Parse the exponent through unary to support a negative exponent (2^-2).
                if (this.eat('^')) {
                    return Math.pow(base, this.unary());
                }
                return base;
            }

            private double unary() {
                if (this.eat('-')) {
                    return -this.unary();
                }
                if (this.eat('+')) {
                    return this.unary();
                }
                return this.power();
            }

            private double primary() {
                if (this.eat('(')) {
                    double v = this.expr();
                    if (!this.eat(')')) {
                        throw new IllegalArgumentException();
                    }
                    return v;
                }
                if (this.s.startsWith("sqrt", this.pos)) {
                    this.pos += 4;
                    return Math.sqrt(this.unary());
                }
                if (this.s.startsWith("pi", this.pos)) {
                    this.pos += 2;
                    return Math.PI;
                }
                int start = this.pos;
                while (this.pos < this.s.length() && (Character.isDigit(this.s.charAt(this.pos)) || this.s.charAt(this.pos) == '.')) {
                    this.pos++;
                }
                if (start == this.pos) {
                    throw new IllegalArgumentException();
                }
                return Double.parseDouble(this.s.substring(start, this.pos));
            }
        }
    }

    /** Очищает чат по клавише. */
    public static final class ClearChatModule extends Module {
        public ClearChatModule() {
            super("Clear Chat", "Key to clear the chat", Category.OVERVIEW, false);
        }

        @Override
        protected void onEnable() {
            Minecraft mc = Minecraft.getInstance();
            if (mc.gui != null) {
                mc.gui.getChat().clearMessages(false);
            }
            this.setEnabled(false);
        }
    }

    /** Скриншот в момент смерти. */
    public static final class DeathScreenshotModule extends Module {
        private boolean wasDead;
        private int delay = -1;
        private Object world, owner;
        private final net.developer.chromavisuals.api.module.FolderSetting folder = register(
                new net.developer.chromavisuals.api.module.FolderSetting("Save Folder",
                        "Where death screenshots are saved",
                        () -> Minecraft.getInstance().gameDirectory.toPath().resolve("screenshots").resolve("deaths")));

        public DeathScreenshotModule() {
            super("Death Screenshot", "Screenshot when you die", Category.OVERVIEW, false);
        }

        @Override protected void onDisable() {
            world = owner = null;
            wasDead = false;
            delay = -1;
        }

        @Override
        public void onTick() {
            Minecraft mc = Minecraft.getInstance();
            LocalPlayer p = mc.player;
            if (p == null || mc.level == null) {
                this.onDisable();
                return;
            }
            boolean dead = p.isDeadOrDying();
            if (world != mc.level || owner != p) {
                world = mc.level;
                owner = p;
                wasDead = dead;
                delay = -1;
            }
            if (dead && !this.wasDead) {
                // через 2 тика, чтобы на снимке был экран смерти
                this.delay = 2;
            }
            this.wasDead = dead;
            if (this.delay > 0 && --this.delay == 0) {
                this.delay = -1;
                java.nio.file.Path file = this.folder.folder().resolve("death_"
                        + new java.text.SimpleDateFormat("yyyy-MM-dd_HH.mm.ss").format(new java.util.Date()) + ".png");
                Screenshot.takeScreenshot(mc.getMainRenderTarget(), image -> net.minecraft.util.Util.ioPool().execute(() -> {
                    try (image) {
                        image.writeToFile(file);
                        mc.execute(() -> mc.gui.getChat().addClientSystemMessage(Component.literal(
                                net.developer.chromavisuals.Translations.ui("Death screenshot saved:") + " " + file)));
                    } catch (Exception e) {
                        mc.execute(() -> mc.gui.getChat().addClientSystemMessage(Component.literal(
                                net.developer.chromavisuals.Translations.ui("Could not save the death screenshot"))
                                .withStyle(ChatFormatting.RED)));
                    }
                }));
            }
        }
    }

    /** Пинг цифрами в списке игроков (Tab). */
    public static final class TabPingModule extends Module {
        private static TabPingModule instance;
        private final BooleanSetting colors = register(new BooleanSetting("Colors", "Color the number by how good the ping is", true));

        public TabPingModule() {
            super("Tab Ping Numbers", "Ping in ms in the Tab list", Category.OVERVIEW, false);
            instance = this;
        }

        public static boolean active() {
            return instance != null && instance.isEnabled();
        }

        public static int color(int ping) {
            if (instance == null || !instance.colors.get()) {
                return 0xFFFFFFFF;
            }
            return ping < 80 ? 0xFF5BDA6A : ping < 160 ? 0xFFF2D14A : ping < 300 ? 0xFFF59E3D : 0xFFE5484D;
        }
    }

    public static final class VolumeUpModule extends QolPackModules.MediaKeyModule {
        public VolumeUpModule() {
            super("Volume Up", "Key: PC volume up (Windows)", 0xAF);
        }
    }

    public static final class VolumeDownModule extends QolPackModules.MediaKeyModule {
        public VolumeDownModule() {
            super("Volume Down", "Key: PC volume down (Windows)", 0xAE);
        }
    }

    public static final class MutePcModule extends QolPackModules.MediaKeyModule {
        public MutePcModule() {
            super("Mute PC", "Key: mute your PC (Windows)", 0xAD);
        }
    }

    /** Открывает чат с названием песни, которая сейчас играет. */
    public static final class ShareTrackModule extends Module {
        private final ModeSetting source = register(new ModeSetting("Source", "Which player to follow", new String[]{"YouTube Music", "Spotify", "Yandex Music", "Any"}, 3));
        private int wait;
        private Object connection;
        private boolean borrowed;

        public ShareTrackModule() {
            super("Share Track", "Key: send the current song to chat", Category.MEDIA, false);
        }

        @Override
        protected void onEnable() {
            this.connection = Minecraft.getInstance().getConnection();
            if (connection == null) {
                this.setEnabled(false);
                return;
            }
            MediaSession.acquire();
            borrowed = true;
            this.wait = 60;
        }

        @Override
        protected void onDisable() {
            if (borrowed) MediaSession.release();
            borrowed = false;
            connection = null;
        }

        @Override
        public void onTick() {
            if (connection != Minecraft.getInstance().getConnection()) {
                this.setEnabled(false);
                return;
            }
            MediaSession.Track t = MediaSession.pick(this.source.index());
            if (t != null && t.title() != null && !t.title().isBlank()) {
                String text = "♫ " + (t.artist() == null || t.artist().isBlank() ? t.title() : t.artist() + " - " + t.title());
                Minecraft.getInstance().setScreen(new ChatScreen(text, false));
                this.setEnabled(false);
            } else if (--this.wait <= 0) {
                NotificationsModule.push("Share Track", "Nothing is playing", 0xFFE5484D, new ItemStack(Items.MUSIC_DISC_CAT));
                this.setEnabled(false);
            }
        }
    }

    /** Уведомление, когда пинг резко вырос. */
    public static final class PingAlertModule extends Module {
        private final net.developer.chromavisuals.api.module.NumberSetting threshold = register(
                new net.developer.chromavisuals.api.module.NumberSetting("Threshold", "Warn when ping goes above this", 100, 1000, 25, 250, " ms"));
        private boolean warned;
        private int timer;
        private Object connection;

        public PingAlertModule() {
            super("Ping Alert", "Alert when your ping spikes", Category.PERFORMANCE, false);
        }

        @Override protected void onDisable() {
            connection = null;
            warned = false;
            timer = 0;
        }

        @Override
        public void onTick() {
            Minecraft mc = Minecraft.getInstance();
            if (connection != mc.getConnection()) {
                connection = mc.getConnection();
                warned = false;
                timer = 0;
            }
            if (mc.getConnection() == null || mc.player == null || mc.isLocalServer() || ++this.timer < 20) {
                return;
            }
            this.timer = 0;
            net.minecraft.client.multiplayer.PlayerInfo info = mc.getConnection().getPlayerInfo(mc.player.getUUID());
            if (info == null) {
                return;
            }
            int ping = info.getLatency();
            if (ping > this.threshold.get() && !this.warned) {
                this.warned = true;
                NotificationsModule.push("High ping", ping + " ms", 0xFFF59E3D, new ItemStack(Items.REDSTONE_TORCH));
            } else if (ping < this.threshold.get() * 0.7f) {
                this.warned = false;
            }
        }
    }

    /** Уведомление о начале нового игрового дня. */
    public static final class NewDayToastModule extends Module {
        private long lastDay = -1;
        private Object world;

        public NewDayToastModule() {
            super("New Day Toast", "Day number every morning", Category.WORLD, false);
        }

        @Override protected void onDisable() {
            world = null;
            lastDay = -1;
        }

        @Override
        public void onTick() {
            Minecraft mc = Minecraft.getInstance();
            if (world != mc.level) {
                world = mc.level;
                lastDay = -1;
            }
            if (mc.level == null || mc.level.dimension() != net.minecraft.world.level.Level.OVERWORLD) {
                this.lastDay = -1;
                return;
            }
            long day = mc.level.getDefaultClockTime() / 24000L;
            if (this.lastDay >= 0 && day > this.lastDay) {
                NotificationsModule.push("New day", "Day " + (day + 1), 0xFFFFD166, new ItemStack(Items.CLOCK));
            }
            this.lastDay = day;
        }
    }
}
