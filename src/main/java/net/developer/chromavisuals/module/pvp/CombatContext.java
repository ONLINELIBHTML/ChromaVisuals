package net.developer.chromavisuals.module.pvp;

/** Detect a new connection separately from a respawn/dimension switch. */
final class CombatContext {
    enum Change { NONE, WORLD, SESSION }

    private Object connection, world, owner;

    Change update(Object nextConnection, Object nextWorld, Object nextOwner) {
        Change change = connection != nextConnection ? Change.SESSION
                : world != nextWorld || owner != nextOwner ? Change.WORLD : Change.NONE;
        connection = nextConnection;
        world = nextWorld;
        owner = nextOwner;
        return change;
    }

    void clear() {
        connection = world = owner = null;
    }
}
