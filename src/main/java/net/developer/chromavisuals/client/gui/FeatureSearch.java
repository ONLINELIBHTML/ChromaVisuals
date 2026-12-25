package net.developer.chromavisuals.client.gui;

import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.Translations;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.ModuleManager;
import net.developer.chromavisuals.api.module.Setting;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Tokenized, localized GUI search. Recomputed on query/scope changes, never while painting. */
final class FeatureSearch {
    private FeatureSearch() {}
    enum Scope { ALL, ENABLED, PINNED, SETTINGS }
    record Results(List<Module> modules, List<ModuleManager.SettingMatch> settings) {}
    private record RankedSetting(ModuleManager.SettingMatch match, int rank) {}

    static String normalize(String value) {
        return value == null ? "" : value.toLowerCase(Locale.ROOT).replace('ё', 'е').trim();
    }

    private static String words(String... parts) {
        StringBuilder out = new StringBuilder();
        for (String part : parts) if (part != null) out.append(normalize(part)).append(' ');
        return out.toString();
    }

    private static boolean matches(String text, String[] tokens) {
        for (String token : tokens) if (!text.contains(token)) return false;
        return true;
    }

    private static boolean inScope(Module module, Module shown, Scope scope) {
        return switch (scope) {
            case ENABLED -> shown.isEnabled() || module.isEnabled();
            case PINNED -> ModConfig.favorites.contains(shown.name()) || ModConfig.favorites.contains(module.name());
            default -> true;
        };
    }

    static Results find(String query, Scope scope) {
        String q = normalize(query);
        if (q.isEmpty()) return new Results(List.of(), List.of());
        String[] tokens = q.split("\\s+");
        Map<Module, Integer> matchedModules = new LinkedHashMap<>();
        List<RankedSetting> matchedSettings = new ArrayList<>();

        for (Module module : ModuleManager.all()) {
            if (module.isHidden()) continue;
            Module shown = module.menuGroup() == null ? module : module.menuGroup();
            if (shown.isHidden() || !inScope(module, shown, scope)) continue;
            String name = words(module.name(), Translations.legacyName(module.name()), shown.name());
            String context = name + words(module.description(), module.category().displayName(),
                    Translations.ui(module.category().displayName()), module.category().tab().displayName());

            if (scope != Scope.SETTINGS && matches(context, tokens)) {
                int rank = normalize(module.name()).equals(q) ? 0 : matches(name, tokens) ? 1 : 2;
                matchedModules.merge(shown, rank, Math::min);
            }

            if (q.length() < 2) continue;
            for (Setting setting : module.settings()) {
                if (!setting.isVisible()) continue;
                String title = words(setting.name(), Translations.ui(setting.name()), Translations.legacyName(setting.name()));
                String settingText = title + words(setting.description());
                // Combined terms such as "Aura radius" can match the feature and its setting together.
                // Require at least one word from the setting, not just from the feature's description.
                boolean precise = false;
                for (String token : tokens) if (settingText.contains(token)) precise = true;
                if (!precise || !matches(name + settingText, tokens)) continue;
                int rank = normalize(setting.name()).equals(q) || normalize(Translations.ui(setting.name())).equals(q)
                        ? 0 : matches(title, tokens) ? 1 : 2;
                matchedSettings.add(new RankedSetting(new ModuleManager.SettingMatch(module, setting), rank));
            }
        }
        List<Module> modules = matchedModules.entrySet().stream()
                .sorted(Map.Entry.<Module, Integer>comparingByValue().thenComparing(e -> e.getKey().name(), String.CASE_INSENSITIVE_ORDER))
                .map(Map.Entry::getKey).toList();
        matchedSettings.sort(Comparator.comparingInt(RankedSetting::rank)
                .thenComparing(a -> a.match().module().name(), String.CASE_INSENSITIVE_ORDER)
                .thenComparing(a -> a.match().setting().name(), String.CASE_INSENSITIVE_ORDER));
        return new Results(modules, matchedSettings.stream().map(RankedSetting::match).toList());
    }
}
