package net.developer.chromavisuals.compat;

import net.fabricmc.loader.api.FabricLoader;

import java.lang.reflect.Field;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Optional reflective settings access. No hard mod dependency or broad config save.
 * Optimization leases only the reviewed Sodium fields via SodiumOptionLease;
 * unreviewed Sodium versions and Sodium Extra are not automatically tuned.
 */
public final class SodiumCompat {

    public static final boolean SODIUM = FabricLoader.getInstance().isModLoaded("sodium");
    public static final boolean SODIUM_EXTRA = FabricLoader.getInstance().isModLoaded("sodium-extra");

    private static final String SODIUM_MOD = "net.caffeinemc.mods.sodium.client.SodiumClientMod";
    private static final String EXTRA_MOD = "me.flashyreese.mods.sodiumextra.client.SodiumExtraClientMod";

    private SodiumCompat() {
    }

    public static String version(String modId) {
        return FabricLoader.getInstance().getModContainer(modId)
                .map(c -> c.getMetadata().getVersion().getFriendlyString())
                .orElse("");
    }

    private static Object root(String key) {
        try {
            if (key.startsWith("sodium:") && SODIUM) {
                return Class.forName(SODIUM_MOD).getMethod("options").invoke(null);
            }
            if (key.startsWith("extra:") && SODIUM_EXTRA) {
                return Class.forName(EXTRA_MOD).getMethod("options").invoke(null);
            }
        } catch (ReflectiveOperationException | LinkageError | RuntimeException ignored) {
            // мод не загружен или изменился API
        }
        return null;
    }

    // Only schemas reviewed for the current Minecraft version may be leased.
    public static boolean reviewedVersion() {
        return SODIUM && version("sodium").matches("0\\.9\\.[24](\\+mc26\\.1\\.2(?:-fabric)?)?");
    }

    static boolean reviewedWritableOptions() {
        if (!reviewedVersion()) return false;
        Object live = root("sodium:performance");
        try {
            return live != null && Boolean.FALSE.equals(live.getClass().getMethod("isReadOnly").invoke(live));
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            return false;
        }
    }

    private record Target(Object owner, Field field) {
    }

    private static Target resolve(String key) {
        Object obj = root(key);

        if (obj == null) {
            return null;
        }

        String[] path = key.substring(key.indexOf(':') + 1).split("\\.");

        try {
            for (int i = 0; i < path.length - 1; i++) {
                Field f = obj.getClass().getField(path[i]);
                obj = f.get(obj);
                if (obj == null) {
                    return null;
                }
            }

            Field field = obj.getClass().getField(path[path.length - 1]);
            return new Target(obj, field);
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            return null;
        }
    }

    /** Текущее значение как строка (для резервной копии); null - настройки нет. */
    public static String get(String key) {
        Target t = resolve(key);

        if (t == null) {
            return null;
        }

        try {
            Object v = t.field().get(t.owner());
            return v instanceof Enum<?> e ? e.name() : String.valueOf(v);
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            return null;
        }
    }

    /** Устанавливает значение из строки (boolean, int, enum по имени). */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static boolean set(String key, String value) {
        Target t = resolve(key);

        if (t == null || value == null) {
            return false;
        }

        try {
            Class<?> type = t.field().getType();
            Object parsed;

            if (type == boolean.class) {
                if (!"true".equalsIgnoreCase(value) && !"false".equalsIgnoreCase(value)) return false;
                parsed = Boolean.parseBoolean(value);
            } else if (type == int.class) {
                parsed = Integer.parseInt(value);
            } else if (type.isEnum()) {
                parsed = Enum.valueOf((Class) type, value);
            } else {
                return false;
            }

            t.field().set(t.owner(), parsed);
            return true;
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            return false;
        }
    }

    /**
     * Значения для режима оптимизации. level: 0 - Balanced, 1 - Performance, 2 - Maximum FPS, 3 - Potato.
     * Candidate values only: SodiumOptionLease authorizes actual changes to reviewed
     * persisted fields. No automatic Extra lease is taken.
     */
    public static Map<String, String> targets(int level) {
        Map<String, String> m = new LinkedHashMap<>();

        if (SODIUM) {
            // Отсечение невидимого: сущности за стенами, чанки в тумане, грани блоков, анимации вне экрана
            m.put("sodium:performance.useEntityCulling", "true");
            m.put("sodium:performance.useFogOcclusion", "true");
            m.put("sodium:performance.useBlockFaceCulling", "true");
            m.put("sodium:performance.animateOnlyVisibleTextures", "true");

            if (level >= 2) {
                // Обновления чанков откладываются: меньше просадок кадра ценой "подгрузки" блоков
                m.put("sodium:performance.chunkBuildDeferMode", "ALWAYS");
            }
        }

        if (SODIUM_EXTRA) {
            if (level >= 1) {
                m.put("extra:particleSettings.rainSplash", "false");
                m.put("extra:particleSettings.blockBreak", "false");
                m.put("extra:renderSettings.limitBeaconBeamHeight", "true");
            }

            if (level >= 2) {
                m.put("extra:detailSettings.stars", "false");
                m.put("extra:renderSettings.enchantingTableBook", "false");
                m.put("extra:animationSettings.portal", "false");
                m.put("extra:animationSettings.sculkSensor", "false");
                m.put("extra:extraSettings.toasts", "false");
            }

            if (level >= 3) {
                m.put("extra:animationSettings.water", "false");
                m.put("extra:animationSettings.lava", "false");
                m.put("extra:animationSettings.fire", "false");
                m.put("extra:animationSettings.blockAnimations", "false");
                m.put("extra:detailSettings.skyColors", "false");
                m.put("extra:detailSettings.biomeColors", "false");
                m.put("extra:renderSettings.itemFrameNameTag", "false");
            }
        }

        return m;
    }
}
