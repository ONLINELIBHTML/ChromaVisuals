package net.developer.chromavisuals.module.world;

/** True when the module still owns state, but the client no longer has a playable world. */
final class MinimapLifetime {
    private MinimapLifetime() {}
    static boolean detached(Object player, Object level, boolean ownsState) {
        return ownsState && (player == null || level == null);
    }
}
