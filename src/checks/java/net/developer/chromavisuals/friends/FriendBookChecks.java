package net.developer.chromavisuals.friends;

import java.nio.file.*;
import java.util.*;
import net.developer.chromavisuals.friends.FriendBook.Player;
import net.developer.chromavisuals.friends.FriendBook.Row;
import static net.developer.chromavisuals.friends.FriendBook.Result.*;

/** Offline fixture using production persistence, not mock storage or Mojang lookups. */
public final class FriendBookChecks {
    private static final UUID A=UUID.fromString("82bb64bf-bc26-4da7-9016-73d7da2dd36a");
    private static final UUID B=UUID.fromString("eadcd086-8a72-4a19-8b52-9e5f93a601f7");
    private static void check(boolean pass,String message) { if (!pass) throw new AssertionError(message); }
    private static void status(String msg) { System.out.println("FRIEND_BOOK_PASS "+msg); }
    public static void main(String[] args) throws Exception {
        FriendsHudRosterChecks.main(args);
        Path root=Files.createTempDirectory("cv-friend-book-");
        try {
            Path file=root.resolve("friends.json");
            FriendBook b=new FriendBook(file);
            check(b.size()==0 && b.rows(false).isEmpty() && b.onlineCount()==0,"first start");
            check(b.add("  Alex  ")==ADDED, "trim");
            check(b.add("aLeX")==DUPLICATE, "case duplicate");
            check(b.add("A B")==INVALID && b.add("../N")==INVALID && b.add("")==INVALID,"invalid input");
            check(b.add("Zed_17")==ADDED && b.size()==2 && b.rows(false).isEmpty(),"offline added");
            check(b.rows(true).size()==2 && b.rows(true).stream().noneMatch(Row::online),"offline opt-in");
            status("add/validation/duplicate/default filter");

            b.refresh(List.of(new Player(A,"aLEX"),new Player(B,"Other")));
            List<Row> online=b.rows(false);check(online.size()==1 && A.equals(online.get(0).id()) && online.get(0).online(), "bind listed-only");
            check(b.onlineCount()==1 && b.rows(true).get(0).online() && !b.rows(true).get(1).online(),"ordering");
            // Identity is persistent; ephemeral online state must not survive a new game process.
            FriendBook restart=new FriendBook(file);check(restart.size()==2 && restart.onlineCount()==0 && restart.rows(false).isEmpty(),"restart state");
            check(restart.rows(true).stream().anyMatch(r->A.equals(r.id())),"UUID not persisted");
            restart.refresh(List.of(new Player(A,"RenamedAlex")));
            check(restart.rows(false).size()==1 && "RenamedAlex".equals(restart.rows(false).get(0).name()), "UUID follows rename");
            restart.refresh(List.of(new Player(B,"RenamedAlex")));
            check(restart.rows(false).isEmpty(), "impersonation by different UUID");
            restart.refresh(List.of(new Player(A,"RenamedAlex")));restart.refresh(List.of());
            check(restart.onlineCount()==0 && restart.rows(true).size()==2,"disconnect removes presence, not friends");
            status("tab join/leave/restart/name-change/name-recycling");

            Row absent=restart.rows(true).stream().filter(r->"Zed_17".equals(r.name())).findFirst().orElseThrow();
            check(restart.remove(absent)==REMOVED && restart.remove(absent)==NOT_FOUND,"remove only requested friend");
            FriendBook reloaded=new FriendBook(file);check(reloaded.size()==1 && A.equals(reloaded.rows(true).get(0).id()),"remove persistence");
            status("remove and restart");

            Path blocker=root.resolve("not-a-directory");Files.writeString(blocker,"do not overwrite");
            FriendBook broken=new FriendBook(blocker.resolve("friends.json"));
            check(broken.add("StorageError")==SAVE_FAILED,"storage failure not exposed");
            check(broken.size()==0 && "do not overwrite".equals(Files.readString(blocker)),"failed add is not silently committed");
            status("failure rollback");
        } finally {
            try(var walk=Files.walk(root)){for(Path p:walk.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(p);}
        }
    }
}
