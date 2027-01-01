package net.developer.chromavisuals.client.gui;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

/** Gameplay shortcut; the vanilla Controls screen owns rebinding and persistence. */
public final class FriendsShortcut {
    private static KeyMapping openFriends;

    private FriendsShortcut() {}

    public static void register(KeyMapping.Category category) {
        openFriends = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.chromavisuals.open_friends", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, category));
    }

    public static void tick(Minecraft client) {
        if (openFriends == null || !openFriends.consumeClick()) return;
        // Never replay text-entry, loading or unfocused clicks after returning to the world.
        while (openFriends.consumeClick()) { /* coalesce clicks from this tick */ }
        if (client.player == null || client.level == null || client.screen != null
                || client.getOverlay() != null || !client.isWindowActive()) return;
        // Same routing, consent and back behaviour as the menu button; no menu behind this shortcut.
        client.setScreen(FriendsWindowScreen.defaultView(null));
    }
}
