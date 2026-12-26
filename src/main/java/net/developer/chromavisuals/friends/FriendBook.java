package net.developer.chromavisuals.friends;

import com.google.gson.*;
import net.developer.chromavisuals.config.SafeJsonFile;

import java.nio.file.Path;
import java.util.*;
import java.util.regex.Pattern;

/** Local-only address book. Presence is a disposable snapshot, never a disk field. Client-thread only. */
public final class FriendBook {
    public static final int LIMIT = 512;
    private static final Pattern NICK = Pattern.compile("[A-Za-z0-9_]{1,16}");
    public record Player(UUID id, String name) {}
    public record Row(UUID id, String name, boolean online) {}
    public enum Result { ADDED, REMOVED, DUPLICATE, INVALID, FULL, NOT_FOUND, SAVE_FAILED }

    private final Path file;
    private List<Player> saved;
    private Map<UUID,Player> listed = Map.of();
    private Map<String,Player> byName = Map.of();
    private List<Row> all = List.of(), present = List.of();

    public FriendBook(Path file) {
        this.file = Objects.requireNonNull(file);
        List<Player> loaded = SafeJsonFile.load(file, FriendBook::decode);
        saved = loaded == null ? List.of() : loaded;
        rebuild();
    }

    private static String key(String name) { return name.toLowerCase(Locale.ROOT); }
    private static boolean valid(String name) { return name != null && NICK.matcher(name).matches(); }
    private static List<Player> decode(String text) {
        JsonObject root = JsonParser.parseString(text).getAsJsonObject();
        if (root.get("version").getAsInt() != 1) throw new IllegalArgumentException("unsupported address book");
        List<Player> result = new ArrayList<>();
        Set<UUID> ids = new HashSet<>();
        Set<String> unbound = new HashSet<>();
        for (JsonElement el : root.getAsJsonArray("friends")) {
            if (result.size() == LIMIT) break;
            if (!el.isJsonObject()) continue;
            JsonObject e = el.getAsJsonObject();
            if (!e.has("name") || !e.get("name").isJsonPrimitive() || !e.get("name").getAsJsonPrimitive().isString()) continue;
            String name = e.get("name").getAsString();
            if (!valid(name)) continue;
            UUID id = null;
            if (e.has("uuid") && !e.get("uuid").isJsonNull()) {
                try {
                    String raw = e.get("uuid").getAsString();
                    id = UUID.fromString(raw);
                    if (!id.toString().equalsIgnoreCase(raw) || !ids.add(id)) continue;
                } catch (RuntimeException bad) { continue; }
            } else if (!unbound.add(key(name))) continue;
            result.add(new Player(id, name));
        }
        return List.copyOf(result);
    }
    private boolean commit(List<Player> next) {
        JsonObject root = new JsonObject();
        root.addProperty("version", 1);
        JsonArray entries = new JsonArray();
        for (Player p : next) {
            JsonObject e = new JsonObject();
            e.addProperty("name", p.name);
            if (p.id != null) e.addProperty("uuid", p.id.toString());
            entries.add(e);
        }
        root.add("friends", entries);
        if (!SafeJsonFile.write(file, root.toString())) return false;
        saved = List.copyOf(next);
        return true;
    }

    public int size() { return saved.size(); }
    public int onlineCount() { return present.size(); }
    public List<Row> rows(boolean showOffline) { return showOffline ? all : present; }

    public Result add(String input) {
        String name = input == null ? "" : input.strip();
        if (!valid(name)) return Result.INVALID;
        Player live = byName.get(key(name));
        for (Player p : saved) {
            if (p.name.equalsIgnoreCase(name) || (live != null && live.id.equals(p.id))) return Result.DUPLICATE;
        }
        if (saved.size() >= LIMIT) return Result.FULL;
        var next = new ArrayList<>(saved);
        next.add(live != null ? live : new Player(null, name));
        if (!commit(next)) return Result.SAVE_FAILED;
        rebuild();
        return Result.ADDED;
    }

    public Result remove(Row row) {
        if (row == null) return Result.NOT_FOUND;
        var next = new ArrayList<>(saved);
        boolean removed = next.removeIf(p -> row.id != null ? row.id.equals(p.id) : p.id == null && p.name.equalsIgnoreCase(row.name));
        if (!removed) return Result.NOT_FOUND;
        if (!commit(next)) return Result.SAVE_FAILED;
        rebuild();
        return Result.REMOVED;
    }

    public void refresh(Collection<Player> players) {
        Map<UUID,Player> ids = new HashMap<>();
        if (players != null) for (Player p : players) {
            if (p != null && p.id != null && valid(p.name)) ids.put(p.id, p);
        }
        if (ids.equals(listed)) return;
        listed = Map.copyOf(ids);
        Map<String,Player> names = new HashMap<>();
        Set<String> ambiguous = new HashSet<>();
        for (Player p : ids.values()) if (names.put(key(p.name), p) != null) ambiguous.add(key(p.name));
        ambiguous.forEach(names::remove);
        byName = Map.copyOf(names);
        List<Player> next = new ArrayList<>();
        Set<UUID> claimed = new HashSet<>();
        for (Player p : saved) if (p.id != null) claimed.add(p.id);
        for (Player p : saved) {
            Player live = p.id != null ? listed.get(p.id) : byName.get(key(p.name));
            // If an unresolved alias converges on an already saved UUID, retain the identity once.
            if (p.id == null && live != null && !claimed.add(live.id)) continue;
            next.add(live != null ? live : p);
        }
        if (!next.equals(saved)) commit(next);
        rebuild();
    }

    private void rebuild() {
        var next = new ArrayList<Row>();
        for (Player p : saved) {
            Player live = p.id == null ? byName.get(key(p.name)) : listed.get(p.id);
            next.add(new Row(p.id, live == null ? p.name : live.name, live != null));
        }
        next.sort(Comparator.comparing(Row::online).reversed()
                .thenComparing(Row::name, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(Row::name));
        all = List.copyOf(next);
        present = all.stream().filter(Row::online).toList();
    }
}
