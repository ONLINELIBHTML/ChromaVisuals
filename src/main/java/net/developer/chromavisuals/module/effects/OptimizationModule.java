package net.developer.chromavisuals.module.effects;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParser;
import com.google.gson.Strictness;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import com.google.gson.reflect.TypeToken;
import com.mojang.serialization.JsonOps;
import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ModeSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.compat.SodiumCompat;
import net.developer.chromavisuals.compat.SodiumOptionLease;
import net.developer.chromavisuals.config.SafeJsonFile;
import net.developer.chromavisuals.module.qol.QolPackModules;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

import java.io.IOException;
import java.io.StringReader;
import java.lang.reflect.Type;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

import static net.developer.chromavisuals.module.effects.PerformanceProfile.*;

/**
 * Оптимизация в три слоя:
 * - Настройки игры - по режиму понижаются самые дорогие параметры (дальность, частицы, облака,
 *   сглаживание, мипмапы, анизотропия, проявление чанков...). Качество никогда не поднимается выше ваших
 *   значений, а при выключении всё возвращается (резервная копия переживает вылет игры).
 * - То, чего нет в настройках игры (миксины, только пока функция включена):
 *   дальность отрисовки сущностей и блок-сущностей (сундуки, таблички, баннеры) в блоках,
 *   лимит и дальность частиц, ограничение FPS в свёрнутом/неактивном окне.
 * - Sodium проверенных версий: временные настройки с журналом владения и точечным
 *   восстановлением сохраняемых значений. Sodium Extra автоматически не меняется.
 *
 * Adaptive сначала меняет детализацию эффектов и только затем дальность прорисовки.
 */
public class OptimizationModule extends Module {

    public static OptimizationModule INSTANCE;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Type MAP_TYPE = new TypeToken<Map<String, String>>() {
    }.getType();

    private static final PerformanceProfile[] PROFILES = PerformanceProfile.values();
    public final ModeSetting mode = register(new ModeSetting(
            "Mode", "Laptop 4 GB keeps neon with a short view distance and no heavy screen effects",
            java.util.Arrays.stream(PROFILES).map(p -> p.label).toArray(String[]::new), 1, i -> this.updateVisibility()));
    private final BooleanSetting limits = register(new BooleanSetting(
            "Profile Limits", "Cap distance, density and background FPS by profile. Disable for manual sliders", true));
    private final BooleanSetting budgetFx = register(new BooleanSetting(
            "Limit Visual FX", "Limit custom particles and neon detail by profile", true));
    private final BooleanSetting skipFx = register(new BooleanSetting(
            "Skip Heavy Passes", "Skip bloom, motion blur and world shaders in low-end modes", true));

    private PerformanceProfile profile() {
        return PROFILES[mode.index()];
    }

    public final NumberSetting targetFps = register(new NumberSetting(
            "Target FPS", "Target respects the game FPS cap; Battery saver limits it to 30", 20, 240, 5, 60, " fps"));
    public final NumberSetting minRender = register(new NumberSetting(
            "Min Render Distance", "Adaptive mode never goes below this render distance", 2, 16, 1, 6, " chunks"));

    public final NumberSetting entityDistance = register(new NumberSetting(
            "Entity Distance", "Entities farther than this are not drawn. Max = no limit", 16, 160, 8, 96, " blocks"));
    public final BooleanSetting alwaysPlayers = register(new BooleanSetting(
            "Always Show Players", "Players are drawn at any distance, ignoring Entity Distance", true));
    public final NumberSetting blockEntityDistance = register(new NumberSetting(
            "Block Entity Distance", "Chests, signs, heads and beds farther than this are not drawn. Max = no limit", 16, 160, 8, 64, " blocks"));
    public final NumberSetting particleDensity = register(new NumberSetting(
            "Particle Density", "Share of particles added to the world (100% = all)", 5, 100, 5, 100, "%"));
    public final NumberSetting particleDistance = register(new NumberSetting(
            "Particle Distance", "Particles farther than this are hidden. Maximum = no limit", 8, 64, 4, 64, " blocks"));
    public final NumberSetting unfocusedFps = register(new NumberSetting(
            "Background FPS", "FPS limit while the game is in the background. Max = no limit", 5, 120, 5, 20, " fps"));
    public final BooleanSetting sodium = register(new BooleanSetting(
            "Sodium Integration", sodiumDescription(), true));

    private final Map<String, String> originals = new LinkedHashMap<>();
    private final SodiumOptionLease.Retired retiredSodium = new SodiumOptionLease.Retired();
    private boolean warnedSodiumPending;
    private boolean applied;
    private int appliedMode = -1;
    private boolean appliedSodium;
    private Set<String> appliedProtected = Set.of();
    private int ticks;
    private Adaptive controller = new Adaptive();
    private int spawned;
    private Pressure pressure = new Pressure();
    private Object sampleWorld;
    private boolean sampling;
    private int sampledTarget;
    private long sampleAt;

    private int particleLimit() {
        int limit=profile().particles;
        if (profile()==ADAPTIVE) limit >>= 2-controller.detail;
        return pressure.cap(limit);
    }

    private int adaptiveDistance = -1;
    private static boolean recovered;

    public OptimizationModule() {
        super("Optimization", "More FPS on weak PCs", Category.PERFORMANCE, false);
        INSTANCE = this;
        this.updateVisibility();
    }

    private void updateVisibility() {
        if (this.targetFps == null || this.minRender == null || this.sodium == null) {
            return; // вызов из конструктора настройки, поля ещё не созданы
        }
        boolean adaptive = this.profile() == ADAPTIVE;
        this.skipFx.setVisible(profile().detail == 0);
        this.targetFps.setVisible(adaptive);
        this.minRender.setVisible(adaptive);
        this.sodium.setVisible(SodiumCompat.SODIUM);
    }

    private static String sodiumDescription() {
        String state;
        if (SodiumCompat.SODIUM) {
            state = "detected: Sodium " + SodiumCompat.version("sodium")
                    + (SodiumCompat.SODIUM_EXTRA ? ", Sodium Extra " + SodiumCompat.version("sodium-extra") : "");
        } else {
            state = "Sodium is not installed";
        }
        return "Sodium 0.9.2/0.9.4 temporary tuning only; Sodium Extra unchanged - " + state
                + (SodiumCompat.SODIUM && !SodiumCompat.reviewedVersion() ? "; tuning unavailable for this version" : "")
                + "; if restore is pending, see the log and verify Sodium settings after restart";
    }

    private static OptimizationModule active() {
        OptimizationModule m = INSTANCE;
        return m != null && m.isEnabled() ? m : null;
    }

    public static int neonDetail(int requested) {
        OptimizationModule m = active();
        if (m == null || !m.budgetFx.get()) return requested;
        return m.pressure.detail(Math.min(requested, m.detail()));
    }

    public String summary() {
        PerformanceProfile p = profile();
        boolean ru = ModConfig.descriptionsRussian;
        String line = (isEnabled() ? (ru ? "Пределы: " : "Caps: ") : (ru ? "Выключено · " : "Off · "))
                + p.label + "  ·  " + p.chunks + (ru ? " чанков" : " chunks");
        if (!isEnabled()) return line;
        if (p == ADAPTIVE && applied && adaptiveDistance > 0) {
            line += (ru ? "  ·  Сейчас " : "  ·  Now ") + adaptiveDistance;
        }
        if (budgetFx.get()) {
            line += "  ·  " + particleLimit() + (ru ? " частиц/тик" : " FX/tick");
            if (pressure.stage() > 0) {
                line += ru ? "  ·  Снижено под нагрузкой" : "  ·  Reduced under load";
            }
        }
        if (p.detail == 0 && skipFx.get()) line += ru ? "  ·  Без постобработки" : "  ·  No post FX";
        if (p == ADAPTIVE && ModConfig.battery) {
            line += ru ? "  ·  Экономия: цель ≤30 FPS" : "  ·  Battery: target ≤30 FPS";
        }
        if (Runtime.getRuntime().maxMemory() <= 2304L * 1024 * 1024 && p != LAPTOP && p != POTATO) {
            line += ru ? "  ·  Мало памяти Java: попробуй Laptop 4 GB" : "  ·  Low Java heap: try Laptop 4 GB";
        } else if (p == LAPTOP && pressure.stage() == 2 && budgetFx.get()) {
            line += ru ? "  ·  Если всё ещё тормозит: попробуй Potato" : "  ·  Still slow? Try Potato";
        }
        return line;
    }

    public int layoutKey() {
        int key = mode.index() * 8 + (budgetFx.get() ? 4 : 0) + (skipFx.get() ? 2 : 0)
                + (isEnabled() ? 1 : 0);
        if (!isEnabled()) return key;
        key = key * 3 + (budgetFx.get() ? pressure.stage() : 0);
        key = key * 3 + (budgetFx.get() ? detail() : 0);
        key = key * 32 + (profile() == ADAPTIVE && applied ? Math.max(0, adaptiveDistance) : 0);
        return key * 2 + (ModConfig.battery ? 1 : 0);
    }

    private float limit(NumberSetting slider, int cap) {
        return limits.get() ? Math.min(slider.get(), cap) : slider.get();
    }

    private int detail() {
        return profile() == ADAPTIVE ? controller.detail : profile().detail;
    }

    public static boolean skipHeavyPasses() {
        OptimizationModule m = active();
        return m != null && m.profile().detail == 0 && m.skipFx.get();
    }

    public static boolean skipBlur() {
        OptimizationModule m = active();
        return m != null && m.profile() != BALANCED;
    }

    private boolean hasParticleRoom() {
        return spawned < particleLimit();
    }

    /** Cheap, non-reserving hint before expensive cosmetic searches. Admission still happens at spawn. */
    static boolean hasModParticleBudget() {
        OptimizationModule m = active();
        return m == null || !m.budgetFx.get() || m.hasParticleRoom();
    }

    public static boolean allowModParticle() {
        OptimizationModule m = active();
        if (m == null || !m.budgetFx.get()) return true;
        if (!m.hasParticleRoom()) return false;
        m.spawned++;
        return true;
    }

    /** true - сущность не рисовать (дальше заданной дистанции). */
    public static boolean cullEntity(Entity entity, double camX, double camY, double camZ) {
        OptimizationModule m = active();

        if (m == null || m.limit(m.entityDistance, m.profile().entities) >= m.entityDistance.max()) {
            return false;
        }

        Minecraft mc = Minecraft.getInstance();

        if (mc.player == null || entity == mc.getCameraEntity() || entity == mc.player || entity.hasPassenger(mc.player)) {
            return false;
        }

        if (entity instanceof Player && m.alwaysPlayers.get()) {
            return false;
        }

        double max = m.limit(m.entityDistance, m.profile().entities);
        return entity.distanceToSqr(camX, camY, camZ) > max * max;
    }

    /** Предел дистанции блок-сущностей в квадрате (Double.MAX_VALUE - без ограничений). */
    public static double blockEntityLimitSqr() {
        OptimizationModule m = active();

        if (m == null || m.limit(m.blockEntityDistance, m.profile().blocks) >= m.blockEntityDistance.max()) {
            return Double.MAX_VALUE;
        }

        double d = m.limit(m.blockEntityDistance, m.profile().blocks);
        return d * d;
    }

    /** true - частицу не создавать. */
    public static boolean cullParticle(double x, double y, double z) {
        OptimizationModule m = active();

        if (m == null) {
            return false;
        }

        float density = m.limit(m.particleDensity, m.profile().density) / 100.0f;
        if (density < 1.0f && ThreadLocalRandom.current().nextFloat() > density) {
            return true;
        }

        if (m.limit(m.particleDistance, m.profile().radius) >= m.particleDistance.max()) {
            return false;
        }

        var camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        if (!camera.isInitialized()) {
            return false;
        }

        double max = m.limit(m.particleDistance, m.profile().radius);
        return camera.position().distanceToSqr(x, y, z) > max * max;
    }

    /** Ограничение FPS для неактивного окна (0 - нет). */
    public static int backgroundFpsLimit() {
        OptimizationModule m = active();

        if (m == null || m.limit(m.unfocusedFps, m.profile().background) >= m.unfocusedFps.max()) {
            return 0;
        }

        return Minecraft.getInstance().isWindowActive() ? 0 : Math.round(m.limit(m.unfocusedFps, m.profile().background));
    }

    /**
     * Настройки игры и Sodium, без которых включённая функция мода не работает или выглядит иначе.
     * Пока функция включена, Optimization оставляет их как были у игрока - экономия идёт за счёт остального.
     */
    private static Set<String> protectedKeys() {
        Set<String> keys = new LinkedHashSet<>();
        var clouds = net.developer.chromavisuals.module.effects.CloudsHazeModule.active();
        if (clouds != null && !clouds.cloudsOff()) {
            // облака выключены в настройках - игра их не рисует, и Clouds & Haze нечего настраивать
            keys.add("cloudStatus");
            keys.add("cloudRange");
        }
        var sky = net.developer.chromavisuals.module.visuals.CustomSkyModule.INSTANCE;
        if (sky != null && sky.isEnabled()) {
            keys.add("extra:detailSettings.stars");
            keys.add("extra:detailSettings.skyColors");
        }
        return keys;
    }

    private static Path backupPath() {
        return FabricLoader.getInstance().getConfigDir().resolve("chromavisuals").resolve("optimization_backup.json");
    }

    private static Map<String, OptionInstance<?>> options(Options o) {
        Map<String, OptionInstance<?>> map = new LinkedHashMap<>();
        map.put("renderDistance", o.renderDistance());
        map.put("simulationDistance", o.simulationDistance());
        map.put("entityDistanceScaling", o.entityDistanceScaling());
        map.put("particles", o.particles());
        map.put("cloudStatus", o.cloudStatus());
        map.put("cloudRange", o.cloudRange());
        map.put("weatherRadius", o.weatherRadius());
        map.put("cutoutLeaves", o.cutoutLeaves());
        map.put("improvedTransparency", o.improvedTransparency());
        map.put("ambientOcclusion", o.ambientOcclusion());
        map.put("biomeBlendRadius", o.biomeBlendRadius());
        map.put("mipmapLevels", o.mipmapLevels());
        map.put("maxAnisotropyBit", o.maxAnisotropyBit());
        map.put("textureFiltering", o.textureFiltering());
        map.put("entityShadows", o.entityShadows());
        map.put("chunkSectionFadeInTime", o.chunkSectionFadeInTime());
        map.put("menuBackgroundBlurriness", o.menuBackgroundBlurriness());
        map.put("inactivityFpsLimit", o.inactivityFpsLimit());
        return map;
    }

    private static Object lowerInt(Object original, int cap) {
        return original instanceof Integer i ? Integer.valueOf(Math.min(i, cap)) : original;
    }

    private static Object lowerDouble(Object original, double cap) {
        return original instanceof Double d ? Double.valueOf(Math.min(d, cap)) : original;
    }

    private static Object off(Object original) {
        return original instanceof Boolean ? Boolean.FALSE : original;
    }

    /** Перечисление: берём "худшее по качеству" из исходного и желаемого значения (по порядку объявления). */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Object enumAtLeast(Object original, String wanted, boolean higherOrdinalIsCheaper) {
        if (!(original instanceof Enum<?> e)) {
            return original;
        }

        try {
            Enum target = Enum.valueOf((Class) e.getDeclaringClass(), wanted);
            boolean cheaper = higherOrdinalIsCheaper ? target.ordinal() > e.ordinal() : target.ordinal() < e.ordinal();
            return cheaper ? target : original;
        } catch (IllegalArgumentException ex) {
            return original;
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Object exactEnum(Object original, String wanted) {
        if (!(original instanceof Enum<?> e)) {
            return original;
        }
        try {
            return Enum.valueOf((Class) e.getDeclaringClass(), wanted);
        } catch (IllegalArgumentException ex) {
            return original;
        }
    }

    private static Object target(String key, Object original, PerformanceProfile mode) {
        boolean maximum = mode.detail == 0;
        boolean strong = mode != BALANCED;

        return switch (key) {
            case "renderDistance" -> lowerInt(original, mode.chunks);
            case "simulationDistance" -> lowerInt(original, mode.simulation);
            case "entityDistanceScaling" -> lowerDouble(original, maximum ? 0.5 : strong ? 0.75 : 1.0);
            case "particles" -> enumAtLeast(original, maximum && mode != LAPTOP ? "MINIMAL" : "DECREASED", true);
            case "cloudStatus" -> strong ? enumAtLeast(original, "OFF", false) : original;
            case "cloudRange" -> lowerInt(original, strong ? 8 : 16);
            case "weatherRadius" -> strong ? lowerInt(original, maximum ? 3 : 5) : original;
            case "cutoutLeaves", "improvedTransparency", "entityShadows" -> strong ? off(original) : original;
            case "ambientOcclusion" -> maximum ? off(original) : original;
            case "biomeBlendRadius" -> lowerInt(original, maximum ? 0 : strong ? 1 : 3);
            case "mipmapLevels" -> strong ? lowerInt(original, mode == LAPTOP ? 1 : maximum ? 0 : 2) : original;
            case "maxAnisotropyBit" -> strong ? lowerInt(original, 1) : original;
            case "textureFiltering" -> maximum ? exactEnum(original, "NONE") : original;
            case "chunkSectionFadeInTime" -> strong ? lowerDouble(original, 0.0) : original;
            case "menuBackgroundBlurriness" -> strong ? lowerInt(original, maximum ? 0 : 2) : original;
            // Сильнее экономить в фоне: снижать FPS уже при бездействии, а не только в свёрнутом окне
            case "inactivityFpsLimit" -> strong ? exactEnum(original, "AFK") : original;
            default -> original;
        };
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void setOption(OptionInstance<?> option, Object value) {
        try {
            if (!value.equals(option.get())) {
                ((OptionInstance) option).set(value);
            }
        } catch (RuntimeException e) {
            // Значение вне допустимого диапазона у этой версии игры - пропускаем настройку
        }
    }

    private static String serialize(Object value) {
        return value instanceof Enum<?> e ? e.name() : String.valueOf(value);
    }

    /** Разбирает сохранённое значение по типу текущего значения настройки. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Object parse(String text, Object current) {
        if (current instanceof Integer) {
            return Integer.valueOf(text);
        }
        if (current instanceof Double) {
            double value = Double.parseDouble(text);
            if (!Double.isFinite(value)) throw new NumberFormatException("Non-finite option backup");
            return value;
        }
        if (current instanceof Boolean) {
            if (!"true".equalsIgnoreCase(text) && !"false".equalsIgnoreCase(text)) {
                throw new IllegalArgumentException("Invalid boolean option backup");
            }
            return Boolean.valueOf(text);
        }
        if (current instanceof Enum<?> e) {
            return Enum.valueOf((Class) e.getDeclaringClass(), text);
        }
        return current;
    }

    private boolean writeOriginals(Map<String, String> backup) {
        boolean saved = SafeJsonFile.write(backupPath(), backup.isEmpty() ? "{}" : GSON.toJson(backup, MAP_TYPE));
        if (saved) this.retiredSodium.saved();
        return saved;
    }

    private void warnSodiumPending(boolean pending) {
        if (pending && !this.warnedSodiumPending) {
            System.err.println("[ChromaVisuals] Sodium restoration or journal cleanup pending; backup retained. "
                    + "After a restart, recovery may restore an older Sodium value. Review the log and verify your preferences.");
        }
        this.warnedSodiumPending = pending;
    }

    private boolean loadOriginals(Options o) {
        this.originals.clear();
        Map<String, String> backup = SafeJsonFile.load(backupPath(), text -> GSON.fromJson(text, MAP_TYPE));

        if (backup != null) {
            this.originals.putAll(backup);
        }

        // Finish pending leases before a fresh activation; unresolved originals stay in the journal.
        var optionalBefore = new LinkedHashMap<>(this.originals);
        this.retiredSodium.discard(this.originals);
        SodiumOptionLease.release(this.originals, Set.of());
        this.retiredSodium.remember(optionalBefore, this.originals);

        // Чего нет в резервной копии - берём из текущих значений и дописываем в копию
        boolean changed = !optionalBefore.equals(this.originals);
        for (Map.Entry<String, OptionInstance<?>> entry : options(o).entrySet()) {
            if (!this.originals.containsKey(entry.getKey())) {
                this.originals.put(entry.getKey(), serialize(entry.getValue().get()));
                changed = true;
            }
        }

        boolean saved = (!changed && backup != null && !this.retiredSodium.pending()) || this.writeOriginals(this.originals);
        this.warnSodiumPending(this.retiredSodium.pending()
                || SodiumOptionLease.pendingRelease(this.originals, Set.of()));
        return saved;
    }

    private Object original(String key, OptionInstance<?> option) {
        String saved = this.originals.get(key);

        if (saved == null) {
            return null;
        }

        try {
            return parse(saved, option.get());
        } catch (RuntimeException e) {
            return null;
        }
    }

    private void apply(Options o, int mode) {
        if (!this.applied && !this.loadOriginals(o)) {
            this.setEnabled(false);
            return;
        }

        PerformanceProfile effective = PROFILES[mode];
        if (this.appliedMode != mode) {
            this.adaptiveDistance = -1;
            this.controller = new Adaptive();
            this.pressure = new Pressure();
            this.sampleWorld = null;
            this.sampling = false;
            this.sampleAt = 0;
        }
        Set<String> keep = protectedKeys();

        for (Map.Entry<String, OptionInstance<?>> entry : options(o).entrySet()) {
            Object original = this.original(entry.getKey(), entry.getValue());

            if (original != null) {
                boolean adaptiveDistance = effective == ADAPTIVE && entry.getKey().equals("renderDistance") && this.adaptiveDistance > 0;
                if (!adaptiveDistance) {
                    setOption(entry.getValue(), keep.contains(entry.getKey()) ? original : target(entry.getKey(), original, effective));
                }
            }
        }

        this.applySodium(effective, keep);
        this.appliedProtected = keep;

        this.applied = true;
        this.appliedMode = mode;
    }

    private void applySodium(PerformanceProfile mode, Set<String> keep) {
        int level = mode.sodium;
        Map<String, String> wanted = this.sodium.get() ? SodiumCompat.targets(level) : Map.of();

        if (!keep.isEmpty()) {
            wanted = new LinkedHashMap<>(wanted);
            wanted.keySet().removeAll(keep);
        }
        // If a retired pair still exists on disk, first try to commit its removal.
        // No new cap while that cleanup cannot be durably recorded.
        if (this.retiredSodium.pending() && !this.writeOriginals(this.originals)) {
            var before = new LinkedHashMap<>(this.originals);
            // End other leases the new mode no longer wants even if the journal
            // is still blocked. No new cap will be acquired until it is writable.
            SodiumOptionLease.release(this.originals, wanted.keySet());
            this.retiredSodium.remember(before, this.originals);
            this.warnSodiumPending(true);
            this.appliedSodium = this.sodium.get();
            return;
        }
        var lastSaved = new LinkedHashMap<>(this.originals);
        boolean settled = SodiumOptionLease.apply(this.originals, wanted, backup -> {
            this.retiredSodium.remember(lastSaved, backup);
            boolean saved = this.writeOriginals(backup);
            if (saved) { lastSaved.clear(); lastSaved.putAll(backup); }
            return saved;
        });
        this.warnSodiumPending(!settled && (this.retiredSodium.pending()
                || SodiumOptionLease.pendingRelease(this.originals, wanted.keySet())));

        this.appliedSodium = this.sodium.get();
    }

    private static final int MAX_OPTIONS_BYTES = 1024 * 1024;

    /** Minecraft 26.1.2's Options keys (verified: all 18 codecs, two aliases). */
    private static String diskOptionKey(String backupKey) {
        return switch (backupKey) {
            case "cloudStatus" -> "renderClouds";
            case "ambientOcclusion" -> "ao";
            default -> backupKey;
        };
    }

    /** Match the game's own OptionInstance codec; preserve the literal bytes if already equal. */
    private static <T> String restoredOptionJson(String raw, OptionInstance<T> option) throws IOException {
        try (JsonReader reader = new JsonReader(new StringReader(raw))) {
            reader.setStrictness(Strictness.STRICT);
            var json = JsonParser.parseReader(reader);
            if (reader.peek() != JsonToken.END_DOCUMENT) throw new IOException("Trailing option value");
            var codec = option.codec();
            T saved = codec.parse(JsonOps.INSTANCE, json).result()
                    .orElseThrow(() -> new IOException("Invalid saved option value"));
            if (option.get().equals(saved)) return raw;
            return codec.encodeStart(JsonOps.INSTANCE, option.get()).result()
                    .orElseThrow(() -> new IOException("Cannot encode restored option value")).toString();
        }
    }

    private static byte[] readOptionsFile(Path path) throws IOException {
        if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) throw new IOException("Not a regular options file");
        try (var in = Files.newInputStream(path, StandardOpenOption.READ, LinkOption.NOFOLLOW_LINKS)) {
            byte[] bytes = in.readNBytes(MAX_OPTIONS_BYTES + 1);
            if (bytes.length > MAX_OPTIONS_BYTES) throw new IOException("Options file too large");
            return bytes;
        }
    }

    /**
     * Only repair the options Optimization owns. Options.save() would also persist
     * unrelated temporary camera/window overrides, including at client shutdown.
     * Keep the durable original-values backup unless all tracked lines are valid
     * and the repaired file has been atomically replaced and read back.
     */
    private static boolean persistRestoredOptions(Map<String, OptionInstance<?>> restored) {
        if (restored.isEmpty()) return true;
        Path path = FabricLoader.getInstance().getGameDir().resolve("options.txt");
        Path tmp = null;
        try {
            if (Files.notExists(path, LinkOption.NOFOLLOW_LINKS)) return true; // no persisted caps
            byte[] before = readOptionsFile(path);
            String text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(before)).toString();
            Map<String, OptionInstance<?>> remaining = new LinkedHashMap<>();
            for (var entry : restored.entrySet()) {
                if (remaining.put(diskOptionKey(entry.getKey()), entry.getValue()) != null)
                    throw new IOException("Duplicate tracked option mapping");
            }
            Set<String> tracked = Set.copyOf(remaining.keySet());
            StringBuilder patched = new StringBuilder(text.length());
            for (String line : text.split("(?<=\\n)|(?<=\\r)(?!\\n)", -1)) {
                int end = line.length();
                if (line.endsWith("\n")) --end;
                if (end > 0 && line.charAt(end - 1) == '\r') --end;
                int colon = line.indexOf(':');
                String key = colon >= 0 && colon < end ? line.substring(0, colon) : "";
                if (!tracked.contains(key)) {
                    patched.append(line);
                    continue;
                }
                OptionInstance<?> option = remaining.remove(key);
                if (option == null) throw new IOException("Duplicate tracked option: " + key);
                String value = restoredOptionJson(line.substring(colon + 1, end), option);
                patched.append(line, 0, colon + 1).append(value).append(line, end, line.length());
            }
            if (!remaining.isEmpty()) throw new IOException("Missing tracked option keys");
            byte[] after = patched.toString().getBytes(StandardCharsets.UTF_8);
            if (Arrays.equals(before, after)) return Arrays.equals(before, readOptionsFile(path));
            if (after.length > MAX_OPTIONS_BYTES) throw new IOException("Restored options too large");
            if (!Files.isWritable(path)) throw new IOException("Options file is not writable");

            tmp = Files.createTempFile(path.toAbsolutePath().getParent(), ".chromavisuals-options-", ".tmp");
            try (var channel = FileChannel.open(tmp, StandardOpenOption.WRITE)) {
                ByteBuffer buffer = ByteBuffer.wrap(after);
                while (buffer.hasRemaining()) {
                    if (channel.write(buffer) <= 0) throw new IOException("Incomplete options write");
                }
                channel.force(true);
            }
            try {
                Files.setPosixFilePermissions(tmp, Files.getPosixFilePermissions(path, LinkOption.NOFOLLOW_LINKS));
            } catch (UnsupportedOperationException ignored) {
                // Windows does not expose POSIX mode bits.
            }
            if (!Arrays.equals(before, readOptionsFile(path))) throw new IOException("Options file changed during restore");
            // No in-place/truncating fallback: an unsupported/failed atomic move retains the backup.
            Files.move(tmp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            tmp = null;
            if (!Arrays.equals(after, readOptionsFile(path))) throw new IOException("Restored options verification failed");
            return true;
        } catch (IOException | RuntimeException e) {
            // Do not print raw option values or file contents.
            return false;
        } finally {
            if (tmp != null) {
                try {
                    Files.deleteIfExists(tmp);
                } catch (IOException | RuntimeException ignored) {}
            }
        }
    }

    private void restore(Options o) {
        if (this.originals.isEmpty()) {
            Map<String, String> backup = SafeJsonFile.load(backupPath(), text -> GSON.fromJson(text, MAP_TYPE));
            if (backup != null) {
                this.originals.putAll(backup);
            }
        }

        var priorOptional = new LinkedHashMap<>(this.originals);
        boolean discarded = this.retiredSodium.discard(this.originals);
        if (this.originals.isEmpty()) {
            if (discarded || this.retiredSodium.pending()) this.warnSodiumPending(!this.writeOriginals(this.originals));
            return;
        }

        boolean restoredAll = true;
        Map<String, OptionInstance<?>> restored = new LinkedHashMap<>();
        for (Map.Entry<String, OptionInstance<?>> entry : options(o).entrySet()) {
            if (!this.originals.containsKey(entry.getKey())) continue;
            OptionInstance<?> option = entry.getValue();
            Object original = this.original(entry.getKey(), option);
            if (original == null) {
                restoredAll = false;
                continue;
            }
            setOption(option, original);
            if (!original.equals(option.get())) {
                restoredAll = false;
            } else {
                restored.put(entry.getKey(), option);
            }
        }

        SodiumOptionLease.release(this.originals, Set.of());
        this.retiredSodium.remember(priorOptional, this.originals);
        boolean persisted = persistRestoredOptions(restored);
        // A remaining optional lease must not cause restored vanilla options to be
        // rolled back again at a later startup. Retain only the unresolved entries
        // when vanilla restoration succeeded.
        Map<String, String> pending = new LinkedHashMap<>();
        for (var entry : this.originals.entrySet())
            if (SodiumOptionLease.isOptionalKey(entry.getKey())) pending.put(entry.getKey(), entry.getValue());
        boolean journalSaved = restoredAll && persisted && this.writeOriginals(pending);
        this.warnSodiumPending(this.retiredSodium.pending() || !pending.isEmpty());
        if (!journalSaved || !pending.isEmpty()) {
            System.err.println("[ChromaVisuals] Could not verify restored options; optimization backup retained");
        }

        // No retry in the regular tick or shutdown after an explicit disable.
        // A later startup/enable can recover the retained originals.
        this.originals.clear();
        this.applied = false;
        this.appliedMode = -1;
        this.sampling = false;
        this.sampleWorld = null;
    }

    @Override
    protected void onDisable() {
        Minecraft mc = Minecraft.getInstance();

        if (mc.options != null && applied) {
            this.restore(mc.options);
        }
    }

    @Override
    public void onClientStopping() {
        if (applied) restore(Minecraft.getInstance().options);
    }

    /** Вызывается каждый клиентский тик: восстанавливает настройки после аварийного выхода. */
    public static void clientTick(Minecraft mc) {
        OptimizationModule m = INSTANCE;

        if (m != null) m.spawned = 0;
        if (m == null || recovered || mc.options == null) {
            return;
        }

        recovered = true;

        // Игра закрылась при включённой оптимизации, а теперь функция выключена - вернуть настройки
        if (!m.isEnabled()) {
            m.restore(mc.options);
        }
    }

    @Override
    public void onTick() {
        Minecraft mc = Minecraft.getInstance();

        if (mc.options == null) {
            return;
        }

        int current = this.mode.index();
        this.ticks++;
        if (!this.applied || this.appliedMode != current || this.appliedSodium != this.sodium.get()
                || (this.ticks % 10 == 0 && !protectedKeys().equals(this.appliedProtected))) {
            this.apply(mc.options, current);
        }

        if (applied && isEnabled()) this.samplePerformance(mc, System.nanoTime());
    }

    private void samplePerformance(Minecraft mc, long now) {
        int fps = mc.getFps();
        int target = PerformanceProfile.effectiveTarget(profile() == ADAPTIVE ? Math.round(targetFps.get()) : 28,
                mc.options.framerateLimit().get(), ModConfig.battery);
        // A background/paused/menu or intentionally AFK-limited frame rate
        // must not drive quality down as if the computer were overloaded.
        boolean eligible = mc.player != null && mc.level != null && mc.isWindowActive()
                && mc.screen == null && !mc.isPaused() && fps > 0
                && QolPackModules.AfkFpsModule.limit() <= 0;
        if (!eligible) {
            if (sampling) {
                pressure.interrupt();
                controller.interrupt();
            }
            sampling = false;
            if (mc.level == null) sampleWorld = null;
            return;
        }

        if (!sampling || sampleWorld != mc.level || sampledTarget != target) {
            sampling = true;
            sampleWorld = mc.level;
            sampledTarget = target;
            pressure.interrupt();
            controller.interrupt();
            // The reported FPS still contains frames from the previous context.
            // Give the current scene/cap time to settle before collecting evidence.
            sampleAt = now + 2_000_000_000L;
            return;
        }
        if (now < sampleAt) return;
        sampleAt = now + 1_000_000_000L;

        var runtime = Runtime.getRuntime();
        pressure.sample(fps, runtime.totalMemory() - runtime.freeMemory(), runtime.maxMemory(), target);
        if (profile() == ADAPTIVE) this.adapt(mc, fps, target);
    }

    private void adapt(Minecraft mc, int fps, int target) {
        var option = mc.options.renderDistance();
        Object original = original("renderDistance", option);
        int cap = Math.min(ADAPTIVE.chunks, original instanceof Integer i ? i : option.get());
        int distance = controller.sample(fps, target, option.get(), Math.round(minRender.get()), cap);
        if (distance != option.get()) option.set(distance);
        adaptiveDistance = option.get();
    }
}
