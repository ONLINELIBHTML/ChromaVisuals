package net.developer.chromavisuals.module.pvp;

/** Make the spawn and replacement paths use exactly the same profile name. */
final class DummyName {
    private DummyName() {}
    static String normalized(String text) {
        return text.isBlank() ? "Dummy" : text.trim();
    }
}
