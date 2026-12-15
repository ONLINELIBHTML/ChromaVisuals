package net.developer.chromavisuals.module.effects;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ModeSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.compat.SodiumCompat;
import net.developer.chromavisuals.config.SafeJsonFile;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

import java.lang.reflect.Type;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Оптимизация в три слоя:
 * - Настройки игры - по режиму понижаются самые дорогие параметры (дальность, частицы, облака,
 *   сглаживание, мипмапы, анизотропия, проявление чанков...). Качество никогда не поднимается выше ваших
 *   значений, а при выключении всё возвращается (резервная копия переживает вылет игры).
 * - То, чего нет в настройках игры (миксины, только пока функция включена):
 *   дальность отрисовки сущностей и блок-сущностей (сундуки, таблички, баннеры) в блоках,
 *   лимит и дальность частиц, ограничение FPS в свёрнутом/неактивном окне.
 * - Sodium / Sodium Extra, если установлены: включаются их отсечения невидимого и
 *   отключаются дорогие мелочи (анимации, звёзды, брызги дождя...) - см. {@link SodiumCompat}.
 *
 * Режим Adaptive раз в 5 секунд меняет дальность прорисовки, удерживая заданный FPS.
 */
public class OptimizationModule extends Module {

    public static OptimizationModule INSTANCE;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Type MAP_TYPE = new TypeToken<Map<String, String>>() {
    }.getType();

    private static final int BALANCED = 0;
    private static final int PERFORMANCE = 1;
    private static final int MAXIMUM = 2;
    private static final int ADAPTIVE = 3;
    private static final int POTATO = 4;

    public final ModeSetting mode = register(new ModeSetting(
            "Mode", "Balanced: mild savings. Performance: strong savings. Maximum FPS: every costly setting is turned down. "
            + "Adaptive: adjusts render distance automatically to hold the target FPS. "
            + "Potato: the absolute minimum for very weak PCs",
            new String[]{"Balanced", "Performance", "Maximum FPS", "Adaptive", "Potato"}, 1, i -> this.updateVisibility()));
    public final NumberSetting targetFps = register(new NumberSetting(
            "Target FPS", "Adaptive mode tries to keep the frame rate around this value", 30, 240, 5, 60, " fps"));
    public final NumberSetting minRender = register(new NumberSetting(
            "Min Render Distance", "Adaptive mode never goes below this render distance", 2, 16, 1, 6, " chunks"));

    public final NumberSetting entityDistance = register(new NumberSetting(
            "Entity Distance", "Mobs, items and other entities farther than this are not drawn (not available in game settings). "
            + "Maximum = no limit", 16, 160, 8, 96, " blocks"));
    public final BooleanSetting alwaysPlayers = register(new BooleanSetting(
            "Always Show Players", "Players are drawn at any distance, ignoring Entity Distance", true));
    public final NumberSetting blockEntityDistance = register(new NumberSetting(
            "Block Entity Distance", "Chests, signs, banners, heads, beds and similar are not drawn farther than this. "
            + "Maximum = no limit", 16, 160, 8, 64, " blocks"));
    public final NumberSetting particleDensity = register(new NumberSetting(
            "Particle Density", "Share of particles that are created at all (100% = all)", 5, 100, 5, 100, "%"));
    public final NumberSetting particleDistance = register(new NumberSetting(
            "Particle Distance", "Particles farther than this are not created. Maximum = no limit", 8, 64, 4, 64, " blocks"));
    public final NumberSetting unfocusedFps = register(new NumberSetting(
            "Background FPS", "Frame rate limit while the game window is not focused (saves CPU/GPU for other apps). "
            + "Maximum = no limit", 5, 120, 5, 20, " fps"));
    public final BooleanSetting sodium = register(new BooleanSetting(
            "Sodium Integration", sodiumDescription(), true));

    private final Map<String, String> originals = new LinkedHashMap<>();
    private boolean applied;
    private int appliedMode = -1;
    private boolean appliedSodium;
    private Set<String> appliedProtected = Set.of();
    private int ticks;
    private long fpsSum;
    private int fpsCount;
    private int cooldown;
    private int adaptiveDistance = -1;
    private static boolean recovered;

    public OptimizationModule() {
        super("Optimization", "Makes the game playable on weak PCs: lowers costly settings, limits entity, block entity "
                + "and particle rendering beyond what game settings allow, and tunes Sodium / Sodium Extra if installed. "
                + "Your own settings come back when it is switched off", Category.PERFORMANCE, false);
        INSTANCE = this;
        this.updateVisibility();
    }

    private void updateVisibility() {
        if (this.targetFps == null || this.minRender == null || this.sodium == null) {
            return; // вызов из конструктора настройки, поля ещё не созданы
        }
        boolean adaptive = this.mode.index() == ADAPTIVE;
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
        return "Also tune Sodium and Sodium Extra (culling, animations, sky details) - " + state;
    }

    private static OptimizationModule active() {
        OptimizationModule m = INSTANCE;
        return m != null && m.isEnabled() ? m : null;
    }

    /** true - сущность не рисовать (дальше заданной дистанции). */
    public static boolean cullEntity(Entity entity, double camX, double camY, double camZ) {
        OptimizationModule m = active();

        if (m == null || m.entityDistance.get() >= m.entityDistance.max()) {
            return false;
        }

        Minecraft mc = Minecraft.getInstance();

        if (entity == mc.getCameraEntity() || entity == mc.player || entity.hasPassenger(mc.player)) {
            return false;
        }

        if (entity instanceof Player && m.alwaysPlayers.get()) {
            return false;
        }

        double max = m.entityDistance.get();
        return entity.distanceToSqr(camX, camY, camZ) > max * max;
    }

    /** Предел дистанции блок-сущностей в квадрате (Double.MAX_VALUE - без ограничений). */
    public static double blockEntityLimitSqr() {
        OptimizationModule m = active();

        if (m == null || m.blockEntityDistance.get() >= m.blockEntityDistance.max()) {
            return Double.MAX_VALUE;
        }

        double d = m.blockEntityDistance.get();
        return d * d;
    }

    /** true - частицу не создавать. */
    public static boolean cullParticle(double x, double y, double z) {
        OptimizationModule m = active();

        if (m == null) {
            return false;
        }

        float density = m.particleDensity.get() / 100.0f;
        if (density < 1.0f && ThreadLocalRandom.current().nextFloat() > density) {
            return true;
        }

        if (m.particleDistance.get() >= m.particleDistance.max()) {
            return false;
        }

        var camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        if (!camera.isInitialized()) {
            return false;
        }

        double max = m.particleDistance.get();
        return camera.position().distanceToSqr(x, y, z) > max * max;
    }

    /** Ограничение FPS для неактивного окна (0 - нет). */
    public static int backgroundFpsLimit() {
        OptimizationModule m = active();

        if (m == null || m.unfocusedFps.get() >= m.unfocusedFps.max()) {
            return 0;
        }

        return Minecraft.getInstance().isWindowActive() ? 0 : Math.round(m.unfocusedFps.get());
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

    private static Object target(String key, Object original, int mode) {
        boolean potato = mode == POTATO;
        boolean maximum = mode == MAXIMUM || potato;
        boolean strong = mode == PERFORMANCE || maximum;

        return switch (key) {
            case "renderDistance" -> lowerInt(original, potato ? 3 : maximum ? 6 : strong ? 8 : 12);
            case "simulationDistance" -> lowerInt(original, maximum ? 5 : strong ? 6 : 10);
            case "entityDistanceScaling" -> lowerDouble(original, maximum ? 0.5 : strong ? 0.75 : 1.0);
            case "particles" -> enumAtLeast(original, maximum ? "MINIMAL" : "DECREASED", true);
            case "cloudStatus" -> strong ? enumAtLeast(original, "OFF", false) : original;
            case "cloudRange" -> lowerInt(original, strong ? 8 : 16);
            case "weatherRadius" -> strong ? lowerInt(original, maximum ? 3 : 5) : original;
            case "cutoutLeaves", "improvedTransparency", "entityShadows" -> strong ? off(original) : original;
            case "ambientOcclusion" -> maximum ? off(original) : original;
            case "biomeBlendRadius" -> lowerInt(original, maximum ? 0 : strong ? 1 : 3);
            case "mipmapLevels" -> strong ? lowerInt(original, maximum ? 0 : 2) : original;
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
            return Double.valueOf(text);
        }
        if (current instanceof Boolean) {
            return Boolean.valueOf(text);
        }
        if (current instanceof Enum<?> e) {
            return Enum.valueOf((Class) e.getDeclaringClass(), text);
        }
        return current;
    }

    private static boolean isSodiumKey(String key) {
        return key.startsWith("sodium:") || key.startsWith("extra:");
    }

    private static Iterable<String> sodiumKeys() {
        return SodiumCompat.targets(3).keySet();
    }

    private void loadOriginals(Options o) {
        this.originals.clear();
        Map<String, String> backup = SafeJsonFile.load(backupPath(), text -> GSON.fromJson(text, MAP_TYPE));

        if (backup != null) {
            this.originals.putAll(backup);
        }

        // Чего нет в резервной копии - берём из текущих значений и дописываем в копию
        boolean changed = false;
        for (Map.Entry<String, OptionInstance<?>> entry : options(o).entrySet()) {
            if (!this.originals.containsKey(entry.getKey())) {
                this.originals.put(entry.getKey(), serialize(entry.getValue().get()));
                changed = true;
            }
        }

        for (String key : sodiumKeys()) {
            if (!this.originals.containsKey(key)) {
                String current = SodiumCompat.get(key);
                if (current != null) {
                    this.originals.put(key, current);
                    changed = true;
                }
            }
        }

        if (changed || backup == null) {
            SafeJsonFile.write(backupPath(), GSON.toJson(this.originals, MAP_TYPE));
        }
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
        if (!this.applied) {
            this.loadOriginals(o);
        }

        int effective = mode == ADAPTIVE ? BALANCED : mode;
        Set<String> keep = protectedKeys();

        for (Map.Entry<String, OptionInstance<?>> entry : options(o).entrySet()) {
            Object original = this.original(entry.getKey(), entry.getValue());

            if (original != null) {
                boolean adaptiveDistance = mode == ADAPTIVE && entry.getKey().equals("renderDistance") && this.adaptiveDistance > 0;
                if (!adaptiveDistance) {
                    setOption(entry.getValue(), keep.contains(entry.getKey()) ? original : target(entry.getKey(), original, effective));
                }
            }
        }

        this.applySodium(effective, keep);
        this.appliedProtected = keep;

        if (this.appliedMode != mode) {
            this.adaptiveDistance = -1;
            this.cooldown = 0;
        }
        this.applied = true;
        this.appliedMode = mode;
    }

    private void applySodium(int mode, Set<String> keep) {
        int level = switch (mode) {
            case PERFORMANCE -> 1;
            case MAXIMUM -> 2;
            case POTATO -> 3;
            default -> 0;
        };

        Map<String, String> wanted = this.sodium.get() ? SodiumCompat.targets(level) : Map.of();

        for (String key : sodiumKeys()) {
            String value = wanted.containsKey(key) && !keep.contains(key) ? wanted.get(key) : this.originals.get(key);
            if (value != null) {
                SodiumCompat.set(key, value);
            }
        }

        this.appliedSodium = this.sodium.get();
    }

    private void restore(Options o) {
        if (this.originals.isEmpty()) {
            Map<String, String> backup = SafeJsonFile.load(backupPath(), text -> GSON.fromJson(text, MAP_TYPE));
            if (backup != null) {
                this.originals.putAll(backup);
            }
        }

        if (this.originals.isEmpty()) {
            return; // нечего восстанавливать
        }

        for (Map.Entry<String, OptionInstance<?>> entry : options(o).entrySet()) {
            Object original = this.original(entry.getKey(), entry.getValue());

            if (original != null) {
                setOption(entry.getValue(), original);
            }
        }

        for (Map.Entry<String, String> entry : this.originals.entrySet()) {
            if (isSodiumKey(entry.getKey())) {
                SodiumCompat.set(entry.getKey(), entry.getValue());
            }
        }

        this.originals.clear();
        this.applied = false;
        this.appliedMode = -1;
        SafeJsonFile.write(backupPath(), "{}"); // копия больше не нужна
    }

    @Override
    protected void onDisable() {
        Minecraft mc = Minecraft.getInstance();

        if (mc.options != null) {
            this.restore(mc.options);
        }
    }

    /** Вызывается каждый клиентский тик: восстанавливает настройки после аварийного выхода. */
    public static void clientTick(Minecraft mc) {
        OptimizationModule m = INSTANCE;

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

        if (current == ADAPTIVE) {
            this.adapt(mc);
        }
    }

    private void adapt(Minecraft mc) {

        if (this.ticks % 20 == 0) {
            this.fpsSum += mc.getFps();
            this.fpsCount++;
        }

        if (this.ticks % 100 != 0 || this.fpsCount == 0) {
            return;
        }

        double average = (double) this.fpsSum / this.fpsCount;
        this.fpsSum = 0;
        this.fpsCount = 0;

        if (this.cooldown > 0) {
            this.cooldown -= 100;
            return;
        }

        Object original = this.original("renderDistance", mc.options.renderDistance());
        int cap = original instanceof Integer i ? Math.min(i, 12) : 12;
        int floor = Math.max(2, Math.round(this.minRender.get()));
        int distance = this.adaptiveDistance > 0 ? this.adaptiveDistance : mc.options.renderDistance().get();
        double target = this.targetFps.get();

        if (average < target * 0.92 && distance > floor) {
            distance--;
            this.cooldown = 200; // даём чанкам перестроиться, прежде чем менять снова
        } else if (average > target * 1.3 && distance < cap) {
            distance++;
            this.cooldown = 200;
        } else {
            return;
        }

        this.adaptiveDistance = distance;
        mc.options.renderDistance().set(distance);
    }
}
