package net.developer.chromavisuals.compat;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.*;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import net.fabricmc.loader.api.FabricLoader;

/**
 * Own only the Sodium preferences actually changed by Optimization. A normal Sodium
 * Apply saves the whole live options object, so a temporary cap can reach disk.
 * Schema verified against Sodium 0.9.2 and 0.9.4 for Minecraft 26.1.2.
 * Never call its whole-object save from here: that would save unrelated overrides.
 */
public final class SodiumOptionLease {
    private static final int MAX_BYTES = 1024 * 1024;
    private static final Pattern JSON_NUMBER = Pattern.compile("-?(0|[1-9][0-9]*)(\\.[0-9]+)?([eE][+-]?[0-9]+)?");
    private static final String PREFIX = "sodium:performance.";
    private static final String OWNED = "sodium-owned:";
    private static final Map<String, String> DISK = Map.of(
            PREFIX + "useEntityCulling", "use_entity_culling",
            PREFIX + "useFogOcclusion", "use_fog_occlusion",
            PREFIX + "useBlockFaceCulling", "use_block_face_culling",
            PREFIX + "animateOnlyVisibleTextures", "animate_only_visible_textures",
            PREFIX + "chunkBuildDeferMode", "chunk_build_defer_mode");
    private SodiumOptionLease() {}

    public static boolean isOptionalKey(String key) {
        return key.startsWith("sodium:") || key.startsWith("extra:") || key.startsWith(OWNED);
    }

    private static String marker(String key) { return OWNED + key; }

    private static String imposed(String key) {
        return key.equals(PREFIX + "chunkBuildDeferMode") ? "ALWAYS" : "true";
    }

    private static boolean valid(String key, String value) {
        if (value == null || !DISK.containsKey(key)) return false;
        return key.equals(PREFIX + "chunkBuildDeferMode")
                ? Set.of("ALWAYS", "ONE_FRAME", "ZERO_FRAMES").contains(value)
                : value.equals("true") || value.equals("false");
    }

    private static String encode(String key, String value) {
        return key.equals(PREFIX + "chunkBuildDeferMode") ? "\"" + value + "\"" : value;
    }

    /** No lease acquisition for unreviewed versions or an unavailable/read-only singleton. */
    public static boolean supported() {
        return SodiumCompat.reviewedWritableOptions();
    }

    /**
     * End leases no longer wanted (or all at startup/disable). Restore only the
     * imposed value, not a distinct value the user has since selected. Original
     * and imposed values were written to a backup before any change.
     * Legacy backups captured every setting even with integration OFF; those
     * cannot prove ownership. Resolve only already-safe entries, retain ambiguity.
     */
    public static void release(Map<String, String> backup, Set<String> keep) {
        if (backup.keySet().stream().noneMatch(k -> DISK.containsKey(k)
                && (!keep.contains(k) || !backup.containsKey(marker(k))))) return;
        if (!supported()) return;
        // Recover the in-memory preference even when disk is obstructed. A
        // failed durable repair retains its marker for the next activation.
        Set<String> liveRestored = new LinkedHashSet<>();
        for (String key : DISK.keySet()) {
            String original = backup.get(key);
            String current = SodiumCompat.get(key);
            String cap = imposed(key);
            if (keep.contains(key) || !cap.equals(backup.get(marker(key))) || cap.equals(original)
                    || !valid(key, original) || !valid(key, current)) continue;
            if (current.equals(cap)
                    && (!SodiumCompat.set(key, original) || !original.equals(SodiumCompat.get(key)))) continue;
            liveRestored.add(key);
        }
        try {
            Snapshot snapshot = Snapshot.read();
            Map<String, String> edits = new LinkedHashMap<>();
            Set<String> completed = new LinkedHashSet<>();
            for (String key : DISK.keySet()) {
                if (!backup.containsKey(key)) continue;
                String original = backup.get(key);
                String current = SodiumCompat.get(key);
                String disk = snapshot.value(key);
                String cap = imposed(key);
                if (!valid(key, original) || !valid(key, current)) continue;
                if (!backup.containsKey(marker(key))) {
                    // Former releases captured settings even while disabled.
                    // No proof that a cap-like value is ours; preserve ambiguity.
                    if (original.equals(cap) || (!current.equals(cap) && !disk.equals(cap)))
                        completed.add(key);
                } else if (liveRestored.contains(key)) {
                    if (disk.equals(cap)) edits.put(key, original);
                    completed.add(key);
                }
            }
            if (completed.isEmpty() || !snapshot.replace(edits)) return;
            for (String key : completed) {
                backup.remove(key);
                backup.remove(marker(key));
            }
        } catch (IOException | RuntimeException e) {
            // Leave the original-values backup available; never print raw config data.
        }
    }

    /**
     * A release can be confirmed in memory and on disk but its journal removal can
     * fail. Never replay that exact old pair against a later same-session user edit.
     * The durable old pair is retained if storage still fails; a process restart
     * cannot know that it was already retired.
     */
    public static final class Retired {
        private final Map<String, String> pairs = new LinkedHashMap<>();
        public void remember(Map<String, String> before, Map<String, String> after) {
            for (String key : DISK.keySet()) {
                String original = before.get(key), cap = before.get(marker(key));
                if (valid(key, original) && imposed(key).equals(cap) && !cap.equals(original)
                        && !after.containsKey(key) && !after.containsKey(marker(key))) {
                    pairs.put(key, original);
                    pairs.put(marker(key), cap);
                }
            }
        }
        public boolean discard(Map<String, String> backup) {
            boolean changed = false;
            for (String key : DISK.keySet()) {
                if (pairs.containsKey(key) && Objects.equals(pairs.get(key), backup.get(key))
                        && Objects.equals(pairs.get(marker(key)), backup.get(marker(key)))) {
                    backup.remove(key); backup.remove(marker(key)); changed = true;
                }
            }
            return changed;
        }
        public boolean pending() { return !pairs.isEmpty(); }
        public void saved() { pairs.clear(); }
    }

    public static boolean pendingRelease(Map<String, String> backup, Set<String> keep) {
        return backup.keySet().stream().anyMatch(key -> isOptionalKey(key)
                && (!key.startsWith(OWNED) || !keep.contains(key.substring(OWNED.length())))
                && (!DISK.containsKey(key) || !keep.contains(key) || !backup.containsKey(marker(key))));
    }

    /**
     * End unneeded leases, persist their removal, then acquire only previously
     * unowned settings whose live value equals their verified persisted value.
     * A failed journal write must not lead to applying a new cap.
     */
    public static boolean apply(Map<String, String> backup, Map<String, String> wanted,
                                Predicate<Map<String, String>> save) {
        Map<String, String> before = new LinkedHashMap<>(backup);
        release(backup, wanted.keySet());
        if (!before.equals(backup) && !save.test(backup)) {
            // The removed lease really was restored. Do not make it active again
            // merely because durable removal failed.
            return false;
        }
        before = new LinkedHashMap<>(backup);
        // An owned lease that should have been released is unresolved. Don't add
        // more leases until its memory/disk restoration can be verified.
        if (backup.keySet().stream().anyMatch(key -> key.startsWith(OWNED)
                && !wanted.containsKey(key.substring(OWNED.length())))) return false;
        if (wanted.isEmpty() || !supported()) return !pendingRelease(backup, wanted.keySet());
        Set<String> acquired = new LinkedHashSet<>();
        try {
            Snapshot snapshot = Snapshot.read();
            for (String key : DISK.keySet()) {
                String cap = imposed(key);
                if (!cap.equals(wanted.get(key)) || backup.containsKey(key)
                        || backup.containsKey(marker(key))) continue;
                String current = SodiumCompat.get(key);
                if (!valid(key, current) || cap.equals(current) || !current.equals(snapshot.value(key))) continue;
                backup.put(key, current);
                backup.put(marker(key), cap);
                acquired.add(key);
            }
            if (acquired.isEmpty()) return !pendingRelease(backup, wanted.keySet());
            if (!snapshot.replace(Map.of()) || !save.test(backup)) {
                backup.clear(); backup.putAll(before);
                return false;
            }
            boolean stillCurrent;
            try { stillCurrent = snapshot.replace(Map.of()); }
            catch (IOException | RuntimeException e) { stillCurrent = false; }
            if (!stillCurrent) {
                // An external edit during the journal write means no cap is applied.
                // Try to remove the unused leases; retain them if that write fails.
                try { save.test(before); } catch (RuntimeException ignored) {}
                // No cap was applied, so unused leases must not act again in this
                // process even if cleanup of the durable journal failed.
                backup.clear(); backup.putAll(before);
                return false;
            }
        } catch (IOException | RuntimeException e) {
            // No setting has been changed yet.
            backup.clear(); backup.putAll(before);
            return false;
        }
        // Journal is durable. Only change values that are still the ones observed
        // before the write, and retain their saved originals if reflection fails.
        for (String key : acquired) {
            if (Objects.equals(backup.get(key), SodiumCompat.get(key))) SodiumCompat.set(key, imposed(key));
        }
        return !pendingRelease(backup, wanted.keySet());
    }

    private record Scalar(int start, int end, String value, boolean string) {}

    /**
     * Bounded strict JSON scanner that locates only the five reviewed scalar
     * spans. No reserialization of other fields (including unknown properties).
     */
    private static final class Scan {
        final String text;
        final Map<String, Scalar> found = new HashMap<>();
        int p;
        Scan(String text) { this.text = text; }
        void ws() { while (p < text.length() && " \r\n\t".indexOf(text.charAt(p)) >= 0) ++p; }
        boolean take(char c) { ws(); if (p < text.length() && text.charAt(p) == c) { ++p; return true; } return false; }
        void need(char c) throws IOException { if (!take(c)) throw new IOException("Bad JSON structure"); }
        String string() throws IOException {
            ws();
            int begin = p;
            need('"');
            while (p < text.length()) {
                char c = text.charAt(p++);
                if (c == '"') return JsonParser.parseString(text.substring(begin, p)).getAsString();
                if (c < 0x20) throw new IOException("Control in JSON string");
                if (c == '\\') {
                    if (p >= text.length()) throw new IOException("Bad escape");
                    char esc = text.charAt(p++);
                    if (esc == 'u') {
                        for (int i = 0; i < 4; i++) {
                            if (p >= text.length() || "0123456789abcdefABCDEF".indexOf(text.charAt(p++)) < 0)
                                throw new IOException("Bad Unicode escape");
                        }
                    } else if ("\"\\/bfnrt".indexOf(esc) < 0) throw new IOException("Bad escape");
                }
            }
            throw new IOException("Unterminated string");
        }
        void object(int depth, boolean performance) throws IOException {
            if (depth > 32) throw new IOException("Deep JSON");
            need('{');
            Set<String> names = new HashSet<>();
            if (take('}')) return;
            do {
                String name = string();
                if (!names.add(name)) throw new IOException("Duplicate JSON key");
                need(':');
                if (depth == 0 && name.equals("performance")) object(1, true);
                else {
                    Scalar scalar = value(depth + 1);
                    if (performance && DISK.containsValue(name)) {
                        if (scalar == null) throw new IOException("Expected scalar");
                        found.put(name, scalar);
                    }
                }
            } while (take(','));
            need('}');
        }
        Scalar value(int depth) throws IOException {
            if (depth > 32) throw new IOException("Deep JSON");
            ws(); int start = p;
            if (p >= text.length()) throw new IOException("Missing JSON value");
            char c = text.charAt(p);
            if (c == '{') { object(depth, false); return null; }
            if (take('[')) {
                if (!take(']')) {
                    do { value(depth + 1); } while (take(','));
                    need(']');
                }
                return null;
            }
            if (c == '"') { String s = string(); return new Scalar(start, p, s, true); }
            while (p < text.length() && " ,]}\r\n\t".indexOf(text.charAt(p)) < 0) ++p;
            String raw = text.substring(start, p);
            if (!(raw.equals("true") || raw.equals("false") || raw.equals("null")
                    || JSON_NUMBER.matcher(raw).matches()))
                throw new IOException("Bad JSON primitive");
            return new Scalar(start, p, raw, false);
        }
        Map<String, Scalar> parse() throws IOException {
            object(0, false);
            ws();
            if (p != text.length() || found.size() != DISK.size()) throw new IOException("Sodium schema mismatch");
            for (var entry : DISK.entrySet()) {
                Scalar scalar = found.get(entry.getValue());
                if (scalar == null || !valid(entry.getKey(), scalar.value())
                        || scalar.string() != entry.getKey().endsWith("chunkBuildDeferMode"))
                    throw new IOException("Unexpected Sodium option type");
            }
            return found;
        }
    }

    private static byte[] readBytes(Path path) throws IOException {
        if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) throw new IOException("Not a regular config");
        try (var in = Files.newInputStream(path, StandardOpenOption.READ, LinkOption.NOFOLLOW_LINKS)) {
            byte[] data = in.readNBytes(MAX_BYTES + 1);
            if (data.length > MAX_BYTES) throw new IOException("Configuration too large");
            return data;
        }
    }

    private record Snapshot(Path path, byte[] bytes, String text, Map<String, Scalar> scalars) {
        static Snapshot read() throws IOException {
            Path path = FabricLoader.getInstance().getConfigDir().resolve("sodium-options.json");
            byte[] bytes = readBytes(path);
            String text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
            return new Snapshot(path, bytes, text, new Scan(text).parse());
        }
        String value(String key) { return scalars.get(DISK.get(key)).value(); }
        boolean replace(Map<String, String> edits) throws IOException {
            if (!Arrays.equals(bytes, readBytes(path))) return false;
            if (edits.isEmpty()) return true;
            StringBuilder after = new StringBuilder(text);
            List<Map.Entry<String, String>> order = new ArrayList<>(edits.entrySet());
            order.sort(Comparator.comparingInt(e -> -scalars.get(DISK.get(e.getKey())).start()));
            for (var edit : order) {
                Scalar span = scalars.get(DISK.get(edit.getKey()));
                after.replace(span.start(), span.end(), encode(edit.getKey(), edit.getValue()));
            }
            byte[] patched = after.toString().getBytes(StandardCharsets.UTF_8);
            Map<String, Scalar> validated = new Scan(after.toString()).parse();
            for (var edit : edits.entrySet())
                if (!edit.getValue().equals(validated.get(DISK.get(edit.getKey())).value())) return false;
            if (patched.length > MAX_BYTES || !Files.isWritable(path)) return false;
            Path tmp = Files.createTempFile(path.toAbsolutePath().getParent(), ".chromavisuals-sodium-", ".tmp");
            try {
                try (FileChannel out = FileChannel.open(tmp, StandardOpenOption.WRITE)) {
                    ByteBuffer buffer = ByteBuffer.wrap(patched);
                    while (buffer.hasRemaining()) if (out.write(buffer) <= 0) throw new IOException("Short write");
                    out.force(true);
                }
                try {
                    Files.setPosixFilePermissions(tmp, Files.getPosixFilePermissions(path, LinkOption.NOFOLLOW_LINKS));
                } catch (UnsupportedOperationException ignored) {}
                if (!Arrays.equals(bytes, readBytes(path))) return false;
                Files.move(tmp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                return Arrays.equals(patched, readBytes(path));
            } finally { Files.deleteIfExists(tmp); }
        }
    }
}
