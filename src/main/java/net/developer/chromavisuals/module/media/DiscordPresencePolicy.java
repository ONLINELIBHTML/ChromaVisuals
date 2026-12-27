package net.developer.chromavisuals.module.media;

import com.google.gson.JsonObject;
import java.util.function.Supplier;

/** Pure payload policy. No server-derived party identifier, even with player count enabled. */
final class DiscordPresencePolicy {
    private DiscordPresencePolicy() {}

    static String singleplayer(String label, boolean allowed, boolean streaming, Supplier<String> world) {
        return allowed && !streaming ? label + " · " + world.get() : label;
    }

    static String multiplayer(String label, String onServer, boolean serverAllowed, boolean hideServer,
                              boolean countAllowed, Supplier<String> address, int online, int max) {
        String text = serverAllowed && !hideServer ? onServer + address.get() : label;
        // A count is useful even with no address; no hash/party identifier can fingerprint the relay.
        if (countAllowed && !hideServer && max > 0 && online >= 0) text += " · " + online + "/" + Math.max(online, max);
        return text;
    }

    private static boolean validHttps(String text) {
        try {
            var uri = java.net.URI.create(text);
            return "https".equalsIgnoreCase(uri.getScheme()) && uri.getHost()!=null && uri.getUserInfo()==null;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    static JsonObject assets(String configured, boolean builtIn, boolean allowHead, boolean allowUrl,
                             boolean streaming, boolean hideName, String version,
                             Supplier<String> headUrl, Supplier<String> nickname) {
        JsonObject assets = new JsonObject();
        String large = configured == null ? "" : configured.trim();
        if (large.regionMatches(true, 0, "https://", 0, 8)) {
            if (!allowUrl || streaming || !validHttps(large)) large = "";
        } else if (!large.matches("[a-zA-Z0-9_-]{1,200}")) {
            large = "";
        }
        boolean head = allowHead && !hideName && !streaming;
        if (large.isEmpty() && builtIn) large = "logo";
        if (large.isEmpty() && head) {
            assets.addProperty("large_image", headUrl.get());
            assets.addProperty("large_text", nickname.get());
        } else {
            if (!large.isEmpty()) {
                assets.addProperty("large_image", large);
                assets.addProperty("large_text", version);
            }
            if (head) {
                assets.addProperty("small_image", headUrl.get());
                assets.addProperty("small_text", nickname.get());
            }
        }
        return assets;
    }
}
