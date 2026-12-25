package net.developer.chromavisuals.module.pvp;

public final class PvpQaChecks {
    public static void main(String[] args) {
        assert DummyName.normalized("").equals("Dummy");
        assert DummyName.normalized("   ").equals("Dummy");
        assert DummyName.normalized("  Dummy  ").equals("Dummy");
        assert DummyName.normalized("MyDummy").equals("MyDummy");

        CombatContext c = new CombatContext();
        Object server1 = new Object(), server2 = new Object();
        Object world1 = new Object(), world2 = new Object();
        Object player1 = new Object(), player2 = new Object();
        assert c.update(server1, world1, player1) == CombatContext.Change.SESSION;
        assert c.update(server1, world1, player1) == CombatContext.Change.NONE;
        assert c.update(server1, world2, player1) == CombatContext.Change.WORLD;
        assert c.update(server1, world2, player2) == CombatContext.Change.WORLD;
        assert c.update(server2, world2, player2) == CombatContext.Change.SESSION;
        c.clear();
        assert c.update(null, null, null) == CombatContext.Change.NONE;
        assert c.update(server2, world2, player2) == CombatContext.Change.SESSION;
    }
}
