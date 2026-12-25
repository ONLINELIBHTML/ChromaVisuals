package net.developer.chromavisuals.module.qol;

/** Only playback controls are routed to the embedded music player. PC volume keys remain OS keys. */
final class MediaKeyRouting {
    private MediaKeyRouting() {}
    static boolean localPlayback(int vk) {
        return vk == 0xB0 || vk == 0xB1 || vk == 0xB3;
    }
}
