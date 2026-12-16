package net.developer.chromavisuals.module.overview;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ModeSetting;
import net.developer.chromavisuals.api.module.Module;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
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
import java.util.HashMap;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Автоперевод чата: сообщения на других языках получают строку перевода под собой.
 * Переводит бесплатный сервис Google Translate (текст сообщения отправляется туда).
 * Сообщения на вашем языке не трогаются. Сленг и сокращения раскрываются перед переводом,
 * а "!en текст" отправляет ваше сообщение уже переведённым.
 */
public class ChatTranslatorModule extends Module {

    private static final String[] LANG_NAMES = {"Russian", "English", "Ukrainian", "German", "Spanish", "French",
            "Polish", "Portuguese", "Turkish", "Chinese", "Japanese"};
    private static final String[] LANG_CODES = {"ru", "en", "uk", "de", "es", "fr", "pl", "pt", "tr", "zh-CN", "ja"};

    private final ModeSetting target = register(new ModeSetting("Translate To", "Your language", LANG_NAMES, 0));
    private final BooleanSetting serverMessages = register(new BooleanSetting("Server Messages",
            "Also translate server and plugin messages", true));
    private final BooleanSetting skipMine = register(new BooleanSetting("Skip My Messages", "Do not translate what you write", true));
    private final ModeSetting onlyFrom = register(new ModeSetting("Only From",
            "Translate only this language. Any: everything not in yours", withAny(), 0));
    private final BooleanSetting slang = register(new BooleanSetting("Understand Slang",
            "Expands gg, idk, wsg, спс and similar before translating", true));
    private final BooleanSetting outgoing = register(new BooleanSetting("Translate My Messages",
            "Start a message with !en, !de, !es... to send it translated", true));
    private final BooleanSetting showLang = register(new BooleanSetting("Show Language", "Shows which language the message was in", true));

    private static final Pattern URL = Pattern.compile("(https?://|www\\.)\\S+");
    private static final Pattern FORMAT = Pattern.compile("[§&][0-9a-fk-orA-FK-OR]");
    private static final Pattern REPEATS = Pattern.compile("(\\p{L})\\1{2,}");
    private static final Pattern WORD = Pattern.compile("[\\p{L}\\p{N}']+");
    private static final Pattern OUT_PREFIX = Pattern.compile("^!([a-zA-Z]{2}(?:-[a-zA-Z]{2})?)\\s+(.+)$");
    /** "<Ник> текст", "[Ранг] Ник: текст", "Ник » текст" и т.п. */
    private static final Pattern PREFIX = Pattern.compile(
            "^(?:\\[[^\\]]{1,24}\\]\\s*)*(?:<[^>]{1,32}>|[\\w\\[\\]~*.]{1,32}\\s*(?::|»|>>|->|\\|))\\s+");

    /** Сокращения и сленг, которые переводчик сам по себе не понимает. */
    private static final Map<String, String> SLANG = new HashMap<>();

    static {
        String[] pairs = {
                // английский
                "gg", "good game", "wp", "well played", "ggwp", "good game well played", "gl", "good luck", "hf", "have fun",
                "glhf", "good luck have fun", "ez", "easy", "wsg", "what's good", "wsp", "what's up", "sup", "what's up",
                "wassup", "what's up", "idk", "I don't know", "idc", "I don't care", "ik", "I know", "lol", "haha",
                "lmao", "hahaha", "lmfao", "hahaha", "rofl", "hahaha", "u", "you", "ur", "your", "r", "are", "ty", "thank you",
                "tysm", "thank you so much", "thx", "thanks", "np", "no problem", "pls", "please", "plz", "please",
                "brb", "be right back", "tbh", "to be honest", "imo", "in my opinion", "btw", "by the way", "rn", "right now",
                "nvm", "never mind", "ngl", "not gonna lie", "wyd", "what are you doing", "hbu", "how about you",
                "wbu", "what about you", "k", "ok", "kk", "ok", "sry", "sorry", "cya", "see you", "gn", "good night",
                "gm", "good morning", "omg", "oh my god", "afk", "away from keyboard", "irl", "in real life", "fr", "for real",
                "smh", "shaking my head", "dw", "don't worry", "ofc", "of course", "bc", "because", "cuz", "because",
                "tho", "though", "wanna", "want to", "gonna", "going to", "gotta", "got to", "ima", "I'm going to",
                "im", "I'm", "dont", "don't", "cant", "can't", "wont", "won't", "pvp", "fight", "noob", "beginner",
                "bro", "bro", "w", "win", "l", "loss", "ggs", "good games", "tp", "teleport", "pog", "awesome", "sus", "suspicious",
                // русский
                "спс", "спасибо", "пж", "пожалуйста", "пжл", "пожалуйста", "плз", "пожалуйста", "кд", "как дела",
                "норм", "нормально", "щас", "сейчас", "ща", "сейчас", "чё", "что", "чо", "что", "шо", "что", "прив", "привет",
                "пон", "понятно", "хз", "не знаю", "мб", "может быть", "оч", "очень", "тож", "тоже", "нзч", "не за что",
                "лан", "ладно", "кст", "кстати", "имхо", "по-моему", "сорян", "извини", "го", "пойдём", "изи", "легко",
                // украинский
                "дяк", "дякую", "шо", "що",
                // испанский и португальский
                "q", "que", "xq", "porque", "pq", "porque", "tmb", "también", "tb", "también", "xd", "jaja",
                "vc", "você", "tbm", "também", "blz", "beleza", "kkk", "hahaha",
                // немецкий и французский
                "vllt", "vielleicht", "kp", "keine Ahnung", "mdr", "haha", "slt", "salut", "cv", "ça va", "jsp", "je sais pas",
                "stp", "s'il te plaît", "pk", "pourquoi",
        };
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            SLANG.putIfAbsent(pairs[i], pairs[i + 1]);
        }
    }

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4))
            .followRedirects(HttpClient.Redirect.NEVER).build();
    private final ExecutorService pool = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "ChromaVisuals-Translator");
        t.setDaemon(true);
        return t;
    });
    private final AtomicInteger queued = new AtomicInteger();
    /** До этого момента основной адрес Google не трогаем: он ответил «слишком много запросов». */
    private volatile long mainBlockedUntil;
    private final Map<String, String> cache = new LinkedHashMap<>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, String> eldest) {
            return this.size() > 400;
        }
    };

    public ChatTranslatorModule() {
        super("Chat Translator", "Translates chat into your language",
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
            if (this.skipMine.get() && mc.player != null) {
                String me = mc.player.getName().getString();
                int at = message.getString().indexOf(me);
                if (at >= 0 && at < 24) {
                    return; // похоже на наше собственное сообщение в формате сервера
                }
            }
            this.translate(text);
        });

        // "!en привет всем" уходит в чат уже переведённым
        ClientSendMessageEvents.ALLOW_CHAT.register(message -> {
            if (!this.isEnabled() || !this.outgoing.get()) {
                return true;
            }
            Matcher m = OUT_PREFIX.matcher(message.strip());
            if (!m.matches()) {
                return true;
            }
            String lang = normalizeCode(m.group(1));
            String body = m.group(2);
            this.pool.execute(() -> {
                Result r = this.request(this.prepare(body), lang);
                String send = r != null && !r.text.isBlank() ? r.text : body;
                if (send.length() > 256) {
                    send = send.substring(0, 256);
                }
                String fin = send;
                Minecraft mc = Minecraft.getInstance();
                mc.execute(() -> {
                    if (mc.getConnection() != null) {
                        mc.getConnection().sendChat(fin);
                    }
                    if (r == null) {
                        show("translation failed, sent as is");
                    }
                });
            });
            return false;
        });
    }

    private void translate(String raw) {
        String text = raw == null ? "" : FORMAT.matcher(URL.matcher(raw).replaceAll(" ")).replaceAll("").strip();
        if (text.length() > 500 || text.startsWith("↳") || !hasLetters(text)) {
            return;
        }
        if (this.queued.get() > 12) {
            return; // чат летит слишком быстро, не копим очередь
        }

        String lang = LANG_CODES[Math.min(this.target.index(), LANG_CODES.length - 1)];
        String key = lang + "\u0001" + this.onlyFrom.index() + "\u0001" + text;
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
                String line = this.lineFor(text, lang);
                synchronized (this.cache) {
                    this.cache.put(key, line == null ? "" : line);
                }
                show(line);
            } finally {
                this.queued.decrementAndGet();
            }
        });
    }

    /** Готовая строка для чата или null, если переводить нечего. */
    private String lineFor(String original, String lang) {
        String prepared = this.prepare(original);
        Result r = this.request(prepared, lang);
        if (r == null) {
            return null;
        }
        // Короткий сленг Google часто «узнаёт» как случайный язык. Если он не уверен,
        // пробуем язык по алфавиту сообщения и берём тот вариант, что реально перевёлся.
        if (r.confidence < 0.6) {
            String guess = guessByScript(prepared, lang);
            if (guess != null && sameLang(guess, lang)) {
                return null; // алфавит ваш, Google просто ошибся с языком
            }
            if (guess != null && !sameLang(guess, r.lang)) {
                Result alt = this.request(prepared, lang, guess);
                if (alt != null && !alt.text.isBlank() && !same(alt.text, prepared)) {
                    r = alt;
                }
            }
        }
        if (r.lang.isEmpty() || sameLang(r.lang, lang)) {
            return null;
        }
        if (this.onlyFrom.index() > 0 && !sameLang(r.lang, LANG_CODES[this.onlyFrom.index() - 1])) {
            return null;
        }
        if (r.text.isBlank() || same(r.text, original) || same(r.text, prepared)) {
            return null;
        }
        return this.showLang.get() ? "[" + langName(r.lang) + "] " + r.text : r.text;
    }

    /** Убирает растянутые буквы и раскрывает сленг. */
    private String prepare(String text) {
        String out = REPEATS.matcher(text).replaceAll("$1$1");
        if (!this.slang.get()) {
            return out;
        }
        Matcher m = WORD.matcher(out);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            String word = m.group();
            String rep = SLANG.get(word.toLowerCase(Locale.ROOT));
            m.appendReplacement(sb, Matcher.quoteReplacement(rep != null ? rep : word));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    private record Result(String text, String lang, double confidence) {
    }

    private Result request(String text, String lang) {
        return this.request(text, lang, "auto");
    }

    /** Несколько попыток с паузой: бесплатный Google иногда отвечает «слишком много запросов». */
    private Result request(String text, String lang, String from) {
        for (int attempt = 0; attempt < 3; attempt++) {
            if (System.currentTimeMillis() >= this.mainBlockedUntil) {
                Result r = this.requestMain(text, lang, from);
                if (r != null) {
                    return r;
                }
            }
            Result r = this.requestBackup(text, lang, from);
            if (r != null) {
                return r;
            }
            try {
                Thread.sleep(500L * (attempt + 1) * (attempt + 1));
            } catch (InterruptedException e) {
                return null;
            }
        }
        return null;
    }

    private String get(String url) throws Exception {
        HttpRequest req = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(6))
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64)").GET().build();
        HttpResponse<String> resp = this.http.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (resp.statusCode() == 429 || resp.statusCode() / 100 == 3) {
            return null;
        }
        if (resp.statusCode() != 200) {
            return null;
        }
        String body = resp.body();
        return body != null && body.startsWith("[") ? body : null;
    }

    private Result requestMain(String text, String lang, String from) {
        try {
            String body = this.get("https://translate.googleapis.com/translate_a/single?client=gtx&dt=t&sl="
                    + enc(from) + "&tl=" + enc(lang) + "&q=" + enc(text));
            if (body == null) {
                this.mainBlockedUntil = System.currentTimeMillis() + 20_000;
                return null;
            }
            JsonArray root = JsonParser.parseString(body).getAsJsonArray();
            StringBuilder out = new StringBuilder();
            if (root.get(0).isJsonArray()) {
                for (JsonElement part : root.get(0).getAsJsonArray()) {
                    JsonArray arr = part.getAsJsonArray();
                    if (!arr.get(0).isJsonNull()) {
                        out.append(arr.get(0).getAsString());
                    }
                }
            }
            String detected = root.size() > 2 && root.get(2).isJsonPrimitive() ? root.get(2).getAsString() : from;
            double conf = root.size() > 6 && root.get(6).isJsonPrimitive() ? root.get(6).getAsDouble() : 1.0;
            if (!"auto".equals(from)) {
                detected = from;
                conf = 1.0;
            }
            return new Result(out.toString().strip(), detected, conf);
        } catch (Exception e) {
            return null;
        }
    }

    /** Запасной адрес Google: ответ вида [["перевод","en"]] или ["перевод"]. */
    private Result requestBackup(String text, String lang, String from) {
        try {
            String body = this.get("https://clients5.google.com/translate_a/t?client=dict-chrome-ex&sl="
                    + enc(from) + "&tl=" + enc(lang) + "&q=" + enc(text));
            if (body == null) {
                return null;
            }
            JsonArray root = JsonParser.parseString(body).getAsJsonArray();
            if (root.isEmpty()) {
                return null;
            }
            JsonElement first = root.get(0);
            String out;
            String detected = from;
            if (first.isJsonArray()) {
                JsonArray arr = first.getAsJsonArray();
                out = arr.get(0).getAsString();
                if (arr.size() > 1 && arr.get(1).isJsonPrimitive()) {
                    detected = arr.get(1).getAsString();
                }
            } else {
                out = first.getAsString();
            }
            return new Result(out.strip(), "auto".equals(detected) ? "" : detected, 0.7);
        } catch (Exception e) {
            return null;
        }
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }

    /** Язык по алфавиту, когда Google сомневается. */
    private static String guessByScript(String text, String target) {
        int latin = 0, cyr = 0, han = 0, kana = 0, hangul = 0, ukr = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            Character.UnicodeScript sc = Character.UnicodeScript.of(c);
            switch (sc) {
                case LATIN -> latin++;
                case CYRILLIC -> {
                    cyr++;
                    if ("іїєґІЇЄҐ".indexOf(c) >= 0) {
                        ukr++;
                    }
                }
                case HAN -> han++;
                case HIRAGANA, KATAKANA -> kana++;
                case HANGUL -> hangul++;
                default -> {
                }
            }
        }
        if (kana > 0) {
            return "ja";
        }
        if (hangul > 0) {
            return "ko";
        }
        if (han > 0) {
            return "zh-CN";
        }
        if (cyr > latin) {
            return ukr > 0 ? "uk" : "ru";
        }
        if (latin > 0) {
            return target.equals("en") ? null : "en";
        }
        return null;
    }

    private static boolean same(String a, String b) {
        return a.replaceAll("[\\p{P}\\s]+", "").equalsIgnoreCase(b.replaceAll("[\\p{P}\\s]+", ""));
    }

    private static boolean sameLang(String a, String b) {
        String x = a.toLowerCase(Locale.ROOT), y = b.toLowerCase(Locale.ROOT);
        return x.equals(y) || x.startsWith(y + "-") || y.startsWith(x + "-")
                || (x.startsWith("zh") && y.startsWith("zh"));
    }

    private static String normalizeCode(String code) {
        String c = code.toLowerCase(Locale.ROOT);
        return switch (c) {
            case "ua" -> "uk";
            case "cn", "zh" -> "zh-CN";
            case "jp" -> "ja";
            case "kr" -> "ko";
            case "br" -> "pt";
            default -> c;
        };
    }

    private static String langName(String code) {
        String c = code.toLowerCase(Locale.ROOT);
        for (int i = 0; i < LANG_CODES.length; i++) {
            if (sameLang(c, LANG_CODES[i])) {
                return LANG_NAMES[i];
            }
        }
        String name = Locale.forLanguageTag(code).getDisplayLanguage(Locale.ENGLISH);
        return name.isEmpty() ? code.toUpperCase(Locale.ROOT) : name;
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
