package net.developer.chromavisuals.client.gui.changelog;

import com.google.gson.Gson;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

/** Bundled, read-once notes. No network, user identity or world required. */
public final class ReleaseJournal {
    public record Entry(String ru, String en) { String text(boolean russian) { return russian ? ru : en; } }
    public record Release(String version, String label, List<Entry> entries) {
        public Release { entries = List.copyOf(entries); }
    }
    private ReleaseJournal() {}
    private static final class Holder {
        static final List<Release> ALL = load();
        static List<Release> load() {
            var stream = ReleaseJournal.class.getResourceAsStream("/assets/chromavisuals/releases.json");
            if (stream == null) return List.of();
            try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                return List.of(new Gson().fromJson(reader, Release[].class));
            } catch (RuntimeException | java.io.IOException invalid) {
                org.slf4j.LoggerFactory.getLogger("ChromaVisuals").warn("Cannot read bundled release notes", invalid);
                return List.of();
            }
        }
    }
    public static List<Release> all() { return Holder.ALL; }
}
