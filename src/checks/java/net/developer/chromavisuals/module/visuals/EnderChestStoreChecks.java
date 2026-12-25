package net.developer.chromavisuals.module.visuals;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;

public final class EnderChestStoreChecks {
    private static final String PLAYER = "player:00000000-0000-0000-0000-000000000001";

    public static void main(String[] args) throws Exception {
        Path temp = Files.createTempDirectory("chroma-ender-");
        try {
            Path a = Files.createDirectory(temp.resolve("A")), b = Files.createDirectory(temp.resolve("B"));
            Path legacy = temp.resolve("enderchest.json");
            String old = "{\"world:Twin\":{\"minecraft:emerald\":9},\"server:example.invalid\":{\"minecraft:coal\":2}}";
            Files.writeString(legacy, old);
            var diamond = new LinkedHashMap<>(Map.of("minecraft:diamond", 7));
            var apple = new LinkedHashMap<>(Map.of("minecraft:apple", 3));
            var first = EnderChestMemory.Store.atSaveRoot(a);
            check(first.snapshot(PLAYER) == null && !Files.exists(first.file), "reading creates no sidecar");
            first.capture(PLAYER, diamond);
            var second = EnderChestMemory.Store.atSaveRoot(b);
            check(second.snapshot(PLAYER) == null, "another save never inherits first save");
            second.capture(PLAYER, apple);
            check(EnderChestMemory.Store.atSaveRoot(a).snapshot(PLAYER).equals(diamond), "A persists");
            check(EnderChestMemory.Store.atSaveRoot(b).snapshot(PLAYER).equals(apple), "B persists");
            check(first.snapshot("player:other") == null, "different local player is isolated");
            check(Files.readString(legacy).equals(old), "ambiguous legacy history untouched");
            Path renamed = Files.move(a, temp.resolve("Renamed"));
            check(EnderChestMemory.Store.atSaveRoot(renamed).snapshot(PLAYER).equals(diamond), "rename preserves ownership");
            Files.createDirectory(a);
            check(EnderChestMemory.Store.atSaveRoot(a).snapshot(PLAYER) == null, "reused folder starts clean");
            var multiplayer = new EnderChestMemory.Store(legacy, false);
            check(multiplayer.snapshot("server:example.invalid").equals(Map.of("minecraft:coal", 2)), "existing remote key");
            multiplayer.capture("server:example.invalid", apple);
            var reopened = new EnderChestMemory.Store(legacy, false);
            check(reopened.snapshot("world:Twin").equals(Map.of("minecraft:emerald", 9)), "remote update retains legacy row");
            check(reopened.snapshot("server:example.invalid").equals(apple), "remote updates unchanged");
            check(!Files.readString(second.file).contains(temp.toString()), "no absolute paths in sidecar");
        } finally {
            try (var walk = Files.walk(temp)) {
                for (Path p : walk.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(p);
            }
        }
        System.out.println("EnderChestStoreChecks: PASS");
    }

    private static void check(boolean condition, String label) {
        if (!condition) throw new AssertionError(label);
    }
}
