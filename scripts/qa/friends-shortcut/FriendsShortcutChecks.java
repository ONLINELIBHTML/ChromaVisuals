package net.developer.chromavisuals.client.gui;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import org.lwjgl.glfw.GLFW;

/** Source-driven contract for the gameplay shortcut, with explicit API-boundary spies. */
public final class FriendsShortcutChecks {
    private static int assertions;

    private static void check(boolean passed, String message) {
        assertions++;
        if (!passed) throw new AssertionError(message);
    }

    private static void gameplay(Minecraft client) {
        client.player = new Object();
        client.level = new Object();
        client.screen = null;
        client.overlay = null;
        client.active = true;
    }

    public static void main(String[] args) {
        Minecraft client = new Minecraft();
        gameplay(client);
        FriendsShortcut.tick(client);
        check(client.screenChanges == 0, "before registration");

        KeyMapping.Category category = new KeyMapping.Category();
        FriendsShortcut.register(category);
        KeyMapping key = KeyMappingHelper.registered;
        check(KeyMappingHelper.registrations == 1 && key != null, "Fabric key registered");
        check("key.chromavisuals.open_friends".equals(key.name)
                && key.type == InputConstants.Type.KEYSYM
                && key.defaultCode == GLFW.GLFW_KEY_G && key.defaultCode == 71
                && key.category == category, "binding identity, default key and category");

        FriendsShortcut.tick(client);
        check(client.screenChanges == 0 && FriendsWindowScreen.choices == 0, "idle tick");

        // Exhaustively exercise player/world/screen/overlay/focus. The all-good
        // state is the only one allowed, even with several queued presses.
        for (int mask = 0; mask < 32; mask++) {
            gameplay(client);
            if ((mask & 1) != 0) client.player = null;
            if ((mask & 2) != 0) client.level = null;
            if ((mask & 4) != 0) client.screen = new Screen("text entry or menu");
            if ((mask & 8) != 0) client.overlay = new Object();
            if ((mask & 16) != 0) client.active = false;
            Screen original = client.screen;
            Screen expected = FriendsWindowScreen.result = new Screen("unique choice " + mask);
            FriendsWindowScreen.suppliedParent = new Screen("original non-null sentinel");
            int changes = client.screenChanges, choices = FriendsWindowScreen.choices;
            key.queued = 3;
            FriendsShortcut.tick(client);
            check(key.queued == 0, "clicks drained for mask " + mask);
            if (mask == 0) {
                check(client.screenChanges == changes + 1 && FriendsWindowScreen.choices == choices + 1,
                        "coalesced action from a burst");
                check(client.screen == expected && FriendsWindowScreen.suppliedParent == null,
                        "use actual chooser result with no intermediate parent");
            } else {
                check(client.screenChanges == changes && FriendsWindowScreen.choices == choices
                        && client.screen == original, "blocked mask " + mask);
            }
            // Once focus/world/menu state is restored, nothing must replay.
            int after = client.screenChanges;
            gameplay(client);
            FriendsShortcut.tick(client);
            check(client.screenChanges == after, "no stale reopen for mask " + mask);
        }

        // Dedicated chat/menu cases make the intended non-interference explicit.
        for (String label : new String[]{"chat", "controls", "Friends text field", "main Chroma menu"}) {
            gameplay(client);
            Screen current = new Screen(label);
            client.screen = current;
            key.queued = 5;
            int changes = client.screenChanges, choices = FriendsWindowScreen.choices;
            FriendsShortcut.tick(client);
            check(key.queued == 0 && client.screen == current && client.screenChanges == changes
                    && FriendsWindowScreen.choices == choices, "leave " + label + " alone");
        }

        gameplay(client);
        key.queued = 1;
        int changes = client.screenChanges;
        FriendsShortcut.tick(client);
        check(client.screenChanges == changes + 1 && key.queued == 0, "fresh press after GUI closes");
        System.out.println("PASS: " + assertions + " FriendsShortcut API-fixture assertions");
    }
}
