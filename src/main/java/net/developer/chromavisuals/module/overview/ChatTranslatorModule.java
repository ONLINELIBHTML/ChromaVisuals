package net.developer.chromavisuals.module.overview;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ModeSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Автоперевод чата: сообщения на других языках получают строку перевода под собой.
 * Переводит бесплатный сервис Google Translate (текст сообщения отправляется туда).
 * Сообщения на вашем языке не трогаются.
 */
public class ChatTranslatorModule extends Module {

    private static final String[] LANG_NAMES = {"Russian", "English", "Ukrainian", "German", "Spanish", "French",
            "Polish", "Portuguese", "Turkish", "Chinese", "Japanese"};
    private static final String[] LANG_CODES = {"ru", "en", "uk", "de", "es", "fr", "pl", "pt", "tr", "zh-CN", "ja"};

    private final ModeSetting target = register(new ModeSetting("Translate To", "Your language", LANG_NAMES, 0));
    private final BooleanSetting serverMessages = register(new BooleanSetting("Server Messages",
            "Also translate server and plugin messages (many servers send player chat this way)", true));
    private final BooleanSetting skipMine = register(new BooleanSetting("Skip My Messages", "Do not translate what you write", true));
    private final ModeSetting onlyFrom = register(new ModeSetting("Only From",
            "Translate only messages in this language. Any: every language that is not yours", withAny(), 0));
    private final NumberSetting minLength = register(new NumberSetting("Min Length",
            "Shorter messages are skipped: slang and nicknames are often detected wrong", 2, 30, 1, 10, " ch."));
    private final NumberSetting confidence = register(new NumberSetting("Confidence",
            "How sure the language detection must be before a message is translated", 0, 100, 5, 60, "%"));

    private static final java.util.regex.Pattern URL = java.util.regex.Pattern.compile("(https?://|www\\.)\\S+");
    /** "<Ник> текст", "[Ранг] Ник: текст", "Ник » текст" и т.п. */
    private static final java.util.regex.Pattern PREFIX = java.util.regex.Pattern.compile(
            "^(?:\\[[^\\]]{1,24}\\]\\s*)*(?:<[^>]{1,32}>|[\\w\\[\\]~*.]{1,32}\\s*(?::|»|>>|->|\\|))\\s+");

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build();
    private final ExecutorService pool = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "ChromaVisuals-Translator");
        t.setDaemon(true);
        return t;
    });
    private final AtomicInteger queued = new AtomicInteger();
    private final Map<String, String> cache = new LinkedHashMap<>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, String> eldest) {
            return this.size() > 300;
        }
    };

    public ChatTranslatorModule() {
        super("Chat Translator", "Messages in other languages get a translation line below (uses Google Translate)",
                Category.WORLD, false);

        ClientReceiveMessageEvents.CHAT.register((message, signed, sender, params, time) -> {
            if (!this.isEnabled()) {
                return;
            }
            if (this.skipMine.get() && sender != null && Minecraft.getInstance().player != null) {
                UUID me = Minecraft.getInstance().player.getUUID();
                if (me.equals(sender.id())) {
                    return;
                }
            }
            String text = signed != null ? signed.signedContent() : message.getString();
            this.translate(text);
        });

        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (!this.isEnabled() || overlay || !this.serverMessages.get()) {
                return;
            }
            String text = PREFIX.matcher(message.getString()).replaceFirst("");
            Minecraft mc = Minecraft.getInstance();
            if (this.skipMine.get() && mc.player != null && text.contains(mc.player.getName().getString())
                    && text.indexOf(mc.player.getName().getString()) < 24) {
                return; // похоже на наше собственное сообщение в формате сервера
            }
            this.translate(text);
        });
    }

    private void translate(String raw) {
        String text = raw == null ? "" : URL.matcher(raw).replaceAll(" ").strip();
        if (text.length() < Math.max(2, Math.round(this.minLength.get())) || text.length() > 400 || text.startsWith("↳") || !hasLetters(text)) {
            return;
        }
        if (this.queued.get() > 8) {
            return; // чат летит слишком быстро - не копим очередь
        }

        String lang = LANG_CODES[Math.min(this.target.index(), LANG_CODES.length - 1)];
        String key = lang + "\u0001" + text;
        String cached;
        synchronized (this.cache) {
            cached = this.cache.get(key);
        }
        if (cached != null) {
            show(cached);
            return;
        }

        this.queued.incrementAndGet();
        this.pool.execute(() -> {
            try {
                String result = this.request(text, lang);
                synchronized (this.cache) {
                    this.cache.put(key, result == null ? "" : result);
                }
                show(result);
            } finally {
                this.queued.decrementAndGet();
            }
        });
    }

    private String request(String text, String lang) {
        try {
            String url = "https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&dt=t&tl="
                    + URLEncoder.encode(lang, StandardCharsets.UTF_8) + "&q=" + URLEncoder.encode(text, StandardCharsets.UTF_8);
            HttpRequest req = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(6))
                    .header("User-Agent", "Mozilla/5.0").GET().build();
            HttpResponse<String> resp = this.http.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (resp.statusCode() != 200) {
                return null;
            }
            JsonArray root = JsonParser.parseString(resp.body()).getAsJsonArray();
            String detected = root.size() > 2 && root.get(2).isJsonPrimitive() ? root.get(2).getAsString() : "";
            if (detected.isEmpty() || detected.equalsIgnoreCase(lang) || lang.startsWith(detected)) {
                return null;
            }
            // уверенность определения языка: короткий сленг часто «узнаётся» как случайный язык
            if (root.size() > 6 && root.get(6).isJsonPrimitive()
                    && root.get(6).getAsDouble() * 100 < this.confidence.get()) {
                return null;
            }
            if (this.onlyFrom.index() > 0) {
                String want = LANG_CODES[this.onlyFrom.index() - 1];
                if (!want.toLowerCase().startsWith(detected.toLowerCase())) {
                    return null;
                }
            }
            StringBuilder out = new StringBuilder();
            for (JsonElement part : root.get(0).getAsJsonArray()) {
                JsonArray arr = part.getAsJsonArray();
                if (!arr.get(0).isJsonNull()) {
                    out.append(arr.get(0).getAsString());
                }
            }
            String result = out.toString().strip();
            if (result.isEmpty() || result.equalsIgnoreCase(text)) {
                return null;
            }
            return "[" + detected + "] " + result;
        } catch (Exception e) {
            return null;
        }
    }

    private static String[] withAny() {
        String[] out = new String[LANG_NAMES.length + 1];
        out[0] = "Any";
        System.arraycopy(LANG_NAMES, 0, out, 1, LANG_NAMES.length);
        return out;
    }

    private static void show(String translated) {
        if (translated == null || translated.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            if (mc.gui != null) {
                mc.gui.getChat().addClientSystemMessage(Component.literal("↳ " + translated)
                        .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
            }
        });
    }

    private static boolean hasLetters(String s) {
        int letters = 0;
        for (int i = 0; i < s.length(); i++) {
            if (Character.isLetter(s.charAt(i)) && ++letters >= 2) {
                return true;
            }
        }
        return false;
    }
}
