package net.developer.chromavisuals.friends;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import java.util.ArrayList;
import java.util.List;

/** The visible tab roster is authoritative for this connection only. No requests are sent. */
public final class Friends {
    private Friends() {}
    private static class Local {
        static final FriendBook BOOK = new FriendBook(FabricLoader.getInstance().getConfigDir()
                .resolve("chromavisuals").resolve("friends.json"));
    }
    private static ClientPacketListener previous;
    private static long nextCheck;
    public static FriendBook book() { return Local.BOOK; }
    public static void resetConnection() { previous = null; nextCheck = 0; book().refresh(List.of()); }
    /** Clears observations immediately after a server switch, without scanning TAB or using the network. */
    public static void invalidateChangedConnection() { checkedConnection(); }
    private static ClientPacketListener checkedConnection() {
        var mc = Minecraft.getInstance();
        var connection = mc.level == null || mc.player == null ? null : mc.getConnection();
        if (connection != previous) {
            book().refresh(List.of());
            previous = connection;
            nextCheck = 0;
        }
        return connection;
    }
    public static void sync(boolean immediately) {
        var connection = checkedConnection();
        long now = System.nanoTime();
        if (connection == null || (!immediately && nextCheck != 0 && now - nextCheck < 0)) return;
        nextCheck = now + 500_000_000L;
        var players = new ArrayList<FriendBook.Player>();
        for (var entry : connection.getListedOnlinePlayers()) {
            var profile = entry.getProfile();
            players.add(new FriendBook.Player(profile.id(), profile.name()));
        }
        book().refresh(players);
    }
}
