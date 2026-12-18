package net.developer.chromavisuals;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Map;

/**
 * Язык интерфейса. Переключатель EN / RU в шапке меню переводит описания, все надписи окон,
 * названия настроек и подсказки (ui_ru.json). Названия функций остаются на английском.
 * Русские описания лежат в assets/chromavisuals/lang/descriptions_ru.json
 * (ключ - английский текст), а legacy_names.json хранит прежние русские названия,
 * чтобы старые файлы настроек продолжали читаться.
 */
public final class Translations {

    private static final Type MAP_TYPE = new TypeToken<Map<String, String>>() {
    }.getType();

    private static final Map<String, String> RUSSIAN_DESCRIPTIONS = load("descriptions_ru.json");
    private static final Map<String, String> LEGACY_NAMES = load("legacy_names.json");
    private static final Map<String, String> RUSSIAN_UI = load("ui_ru.json");

    private static final Map<String, Map<String, String>> HELP = loadHelp();

    private Translations() {
    }

    private static Map<String, Map<String, String>> loadHelp() {
        try (InputStream in = Translations.class.getResourceAsStream("/assets/chromavisuals/lang/help.json")) {
            if (in == null) {
                return Collections.emptyMap();
            }
            Map<String, Map<String, String>> map = new Gson().fromJson(new InputStreamReader(in, StandardCharsets.UTF_8),
                    new TypeToken<Map<String, Map<String, String>>>() {
                    }.getType());
            return map == null ? Collections.emptyMap() : map;
        } catch (Exception e) {
            return Collections.emptyMap();
        }
    }

    /** Подробное объяснение функции для новичков (на странице функции) или null. */
    public static String help(String moduleName) {
        Map<String, String> lang = HELP.get(ModConfig.descriptionsRussian ? "ru" : "en");
        return lang == null ? null : lang.get(moduleName);
    }

    private static Map<String, String> load(String file) {
        try (InputStream in = Translations.class.getResourceAsStream("/assets/chromavisuals/lang/" + file)) {
            if (in == null) {
                return Collections.emptyMap();
            }

            Map<String, String> map = new Gson().fromJson(new InputStreamReader(in, StandardCharsets.UTF_8), MAP_TYPE);
            return map == null ? Collections.emptyMap() : map;
        } catch (Exception e) {
            return Collections.emptyMap();
        }
    }

    /** Описание на выбранном языке (английский текст - исходный). */
    public static String description(String english) {
        if (english == null || !ModConfig.descriptionsRussian) {
            return english;
        }

        return RUSSIAN_DESCRIPTIONS.getOrDefault(english, english);
    }

    /** Надпись интерфейса на выбранном языке (кнопки, подсказки, окна). */
    public static String ui(String english) {
        if (english == null || !ModConfig.descriptionsRussian) {
            return english;
        }

        return RUSSIAN_UI.getOrDefault(english, english);
    }

    private static java.util.Set<String> moduleNames;

    /**
     * Перевод надписи меню при отрисовке (все тексты окон проходят через UiTheme).
     * Названия функций не переводятся. Строки вида "Width: 33 px" переводятся по части до двоеточия.
     */
    public static String uiDraw(String s) {
        if (s == null || s.isEmpty() || !ModConfig.descriptionsRussian || RUSSIAN_UI.isEmpty()) {
            return s;
        }
        if (moduleNames == null || moduleNames.isEmpty()) {
            java.util.Set<String> names = new java.util.HashSet<>();
            for (net.developer.chromavisuals.api.module.Module m : net.developer.chromavisuals.api.module.ModuleManager.all()) {
                names.add(m.name());
                names.add(m.name().toUpperCase(java.util.Locale.ROOT));
            }
            moduleNames = names;
        }
        if (moduleNames.contains(s)) {
            return s;
        }
        String direct = RUSSIAN_UI.get(s);
        if (direct != null) {
            return direct;
        }
        String trimmed = s.trim();
        if (trimmed.length() != s.length() && !trimmed.isEmpty()) {
            String t = RUSSIAN_UI.get(trimmed);
            if (t != null && !moduleNames.contains(trimmed)) {
                return s.replace(trimmed, t);
            }
        }
        int colon = s.indexOf(':');
        if (colon > 0 && colon < 40) {
            String head = s.substring(0, colon);
            String t = RUSSIAN_UI.get(head);
            if (t != null && !moduleNames.contains(head)) {
                return t + s.substring(colon);
            }
        }
        return s;
    }

    /** Прежнее русское название (для чтения старых конфигов) или null. */
    public static String legacyName(String englishName) {
        return LEGACY_NAMES.get(englishName);
    }
}
