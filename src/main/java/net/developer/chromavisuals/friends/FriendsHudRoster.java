package net.developer.chromavisuals.friends;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

/** A read-only projection of ONE source. No Minecraft, HTTP, settings writes or presence discovery here. */
public final class FriendsHudRoster {
    public static final int AUTO = 0, LOCAL = 1, SOCIAL = 2;
    public enum Source { TAB, SOCIAL_OFF, SOCIAL_STALE, SOCIAL_READY }
    public record Row(String name, boolean online, String server) {}
    public record View(Source source, long scope, List<Row> rows, int total, int online) {
        public boolean cloud() { return source != Source.TAB; }
        public boolean available() { return source == Source.TAB || source == Source.SOCIAL_READY; }
        public String emptyLabel() {
            return switch (source) {
                case TAB -> total == 0 ? "No tracked nicknames" : "No matches in TAB";
                case SOCIAL_OFF -> "Chat not connected";
                case SOCIAL_STALE -> "Service unavailable";
                case SOCIAL_READY -> total == 0 ? "No friends added" : "No friends online";
            };
        }
    }

    // The legacy default follows consent only. Service failures must never masquerade as TAB results.
    public static boolean usesTab(int setting, boolean enabled) {
        return setting == LOCAL || (setting != SOCIAL && !enabled);
    }

    private List<?> lastInput;
    private String lastOwner;
    private boolean lastOffline;
    private View lastView;
    private long scope;

    public void clear() {
        lastInput = null; lastOwner = null; lastView = null;
    }

    public <T> View tab(List<T> immutableRows, boolean includeAbsent, Function<T,Row> read) {
        return project(Source.TAB, null, immutableRows, includeAbsent, read);
    }

    public <T> View social(boolean enabled, String owner, boolean fresh, List<T> immutableMutualFriends,
                           boolean includeOffline, Function<T,Row> read) {
        if (!enabled || !fresh || owner == null || owner.isEmpty()) {
            // Never retain even the old list, account ID, address, or count on a revoked / stale snapshot.
            return project(enabled ? Source.SOCIAL_STALE : Source.SOCIAL_OFF, null, List.of(), false, read);
        }
        return project(Source.SOCIAL_READY, owner, immutableMutualFriends, includeOffline, read);
    }

    private <T> View project(Source source, String owner, List<T> input, boolean offline, Function<T,Row> read) {
        boolean sameScope = lastView != null && lastView.source() == source && Objects.equals(lastOwner, owner);
        if (sameScope && lastInput == input && lastOffline == offline) return lastView;
        if (!sameScope) scope++;
        var output = new ArrayList<Row>(input.size());
        int on = 0;
        for (T item : input) {
            Row row = read.apply(item);
            if (row.online()) on++;
            if (row.online() || offline) {
                // TAB is strictly local; absent peers do not reveal even a stale server address.
                output.add(row.server() != null && (source != Source.SOCIAL_READY || !row.online())
                        ? new Row(row.name(), row.online(), null) : row);
            }
        }
        lastInput = input; lastOffline = offline; lastOwner = owner;
        return lastView = new View(source, scope, List.copyOf(output), input.size(), on);
    }
}
