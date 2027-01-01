package net.developer.chromavisuals.friends;

import java.util.List;
import java.util.function.Function;
import static net.developer.chromavisuals.friends.FriendsHudRoster.*;
import static net.developer.chromavisuals.friends.FriendsHudRoster.Source.*;

/** Exercises the exact read-only projection used by FriendsHudModule, without contacting a relay. */
public final class FriendsHudRosterChecks {
    private static int n;
    private static void check(boolean ok, String what) { if (!ok) throw new AssertionError(what); n++; }
    private static final Function<Row,Row> read = Function.identity();
    private static final Function<Row,Row> forbidden = x -> { throw new AssertionError("read redacted row"); };

    public static void main(String[] args) {
        check(usesTab(AUTO,false) && !usesTab(AUTO,true), "Auto follows consent, not freshness");
        check(usesTab(LOCAL,false) && usesTab(LOCAL,true), "Local independent of chat");
        check(!usesTab(SOCIAL,false) && !usesTab(SOCIAL,true), "explicit cloud never falls back to TAB");
        var roster = new FriendsHudRoster();
        var local = List.of(new Row("Both",true,"never-display"), new Row("OnlyTAB",false,null));
        var cloud = List.of(new Row("OnlyCloud",true,"server.example"), new Row("Both",false,"retired.example"));
        var v = roster.tab(local,false,read);
        check(v.source()==TAB && !v.cloud() && v.available() && v.total()==2 && v.online()==1, "TAB counts");
        check(v.rows().equals(List.of(new Row("Both",true,null))), "TAB has no server or cloud matches");
        check(v == roster.tab(local,false,forbidden), "stable view reused");
        var absent = roster.tab(local,true,read);
        check(absent.scope()==v.scope() && absent.rows().size()==2, "include absent without scope switch");
        check(absent.rows().get(1).equals(new Row("OnlyTAB",false,null)), "absent in current TAB, not global");
        var unrelated = roster.social(true,"ownerA",true,cloud,false,read);
        check(unrelated.source()==SOCIAL_READY && unrelated.available() && unrelated.cloud() && unrelated.online()==1 && unrelated.total()==2, "cloud counts");
        check(unrelated.scope()!=absent.scope() && unrelated.rows().equals(List.of(new Row("OnlyCloud",true,"server.example"))), "no mixing even with matching nicknames");
        var full = roster.social(true,"ownerA",true,cloud,true,read);
        check(full.rows().get(1).equals(new Row("Both",false,null)), "offline address suppressed");
        var other = roster.social(true,"ownerB",true,cloud,true,read);
        check(other.scope()!=full.scope() && other!=full, "owner change invalidates scope even with reused input");
        var stale = roster.social(true,"ownerB",false,cloud,true,forbidden);
        check(stale.source()==SOCIAL_STALE && stale.rows().isEmpty() && stale.total()==0 && stale.online()==0 && !stale.available() && stale.emptyLabel().equals("Service unavailable"), "stale cloud leaks neither names nor counts");
        var rejected = roster.social(true,null,true,cloud,true,forbidden);
        check(rejected.rows().isEmpty() && rejected.source()==SOCIAL_STALE, "unconfirmed identity cannot make freshness valid");
        var off = roster.social(false,"ownerB",true,cloud,true,forbidden);
        check(off.source()==SOCIAL_OFF && !off.available() && off.rows().isEmpty() && off.total()==0 && off.online()==0 && off.emptyLabel().equals("Chat not connected"), "forced cloud while disconnected");
        var reconnect = roster.social(true,"ownerB",true,List.of(new Row("NewFriend",true,null)),true,read);
        check(reconnect.scope()!=other.scope() && reconnect.rows().equals(List.of(new Row("NewFriend",true,null))), "reconnected account clean");
        var emptyTab = roster.tab(List.of(new Row("Both",false,null)),false,read);
        check(emptyTab.rows().isEmpty() && emptyTab.online()==0 && emptyTab.emptyLabel().equals("No matches in TAB"), "TAB disconnect not global offline");
        check(roster.tab(List.<Row>of(),false,read).emptyLabel().equals("No tracked nicknames"), "empty local book");
        check(roster.social(true,"ownerB",true,List.of(new Row("StillFriend",false,null)),false,read).emptyLabel().equals("No friends online"), "hidden offline mutual");
        check(roster.social(true,"ownerB",true,List.<Row>of(),false,read).emptyLabel().equals("No friends added"), "empty authenticated cloud");
        roster.clear();
        var restarted = roster.tab(local,false,read);
        check(restarted.scope()!=v.scope() && restarted.online()==1 && restarted.total()==2, "clearing invalidates cache");
        System.out.println("FRIENDS_HUD_ROSTER_PASS "+n+" assertions");
    }
}
