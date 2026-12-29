package net.developer.chromavisuals.module.world;

/** Visibility and disposal predicates shared by the minimap tick and HUD paths. */
final class MinimapLifetime {
    private MinimapLifetime() {}
    static boolean hudHidden(boolean vanillaHideGui, boolean chromaHudEnabled) {
        return vanillaHideGui || !chromaHudEnabled;
    }
    static boolean detached(Object player, Object level, boolean ownsState) {
        return ownsState && (player == null || level == null);
    }
}
