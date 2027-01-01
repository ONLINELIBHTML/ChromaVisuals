package net.developer.chromavisuals.client.gui;

import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.Translations;
import net.developer.chromavisuals.client.gui.components.Widgets;
import net.developer.chromavisuals.friends.SocialClient;
import net.developer.chromavisuals.module.overview.StreamerModeModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.developer.chromavisuals.client.gui.components.UiElement;
import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.developer.chromavisuals.config.HudLayout;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Local and cross-server friends share one movable window position, independent of their HUD. */
abstract class FriendsWindowScreen extends MenuScreenBase {
    private static final String KEY = "window:friends:relative";

    FriendsWindowScreen(String title) { super(title); }

    /** This is a view choice only: no configure/request/disconnect and no shared text fields. */
    static Screen defaultView(Screen parent) {
        return SocialClient.enabled() ? new SocialScreen(parent) : new FriendsScreen(parent);
    }

    /** Both tabs always work, including before consent, during an outage, and inside a DM. */
    protected final int addModeTabs(Screen parent, boolean cloud) {
        int x = winX + 12, y = winY + HEADER_H + 4, width = winW - 24;
        int left = (width - 5) / 2;
        addFixed(new Widgets.Button("Nicknames · TAB", cloud ? Widgets.Button.NEUTRAL : Widgets.Button.PRIMARY,
                () -> { if (cloud) minecraft.setScreen(new FriendsScreen(parent)); })
                .tooltip("Saved on this device. Looks only in the current server's TAB list; no invitations."),
                x, y, left, 20);
        addFixed(new Widgets.Button("Cloud chat", cloud ? Widgets.Button.PRIMARY : Widgets.Button.NEUTRAL,
                () -> { if (!cloud) minecraft.setScreen(new SocialScreen(parent)); })
                .tooltip("Chroma Social: invitations and private messages between accepted friends across servers."),
                x + left + 5, y, width - left - 5, 20);
        return y + 24;
    }

    /** Menus opt out of global text rewriting: mask only display labels, never the stored identity. */
    protected static String rosterLabel(String nickname) {
        if (!StreamerModeModule.hideName()) return nickname;
        var user = Minecraft.getInstance().getUser();
        if (user != null && nickname.equalsIgnoreCase(user.getName())) return Translations.ui("Hidden nickname");
        for (String hidden : StreamerModeModule.otherNames())
            if (nickname.equalsIgnoreCase(hidden)) return Translations.ui("Hidden nickname");
        return nickname;
    }

    protected abstract void buildWindow();

    @Override protected final void build() {
        int[] saved = HudLayout.get(KEY, WindowAnchor.CENTER, WindowAnchor.CENTER);
        winX = WindowAnchor.position(saved[0], width, winW);
        winY = WindowAnchor.position(saved[1], height, winH);
        buildWindow();
        // Existing back/close controls occupy the end caps; the title itself is the handle.
        addFixed(new Grip(), winX + 34, winY + 3, winW - 68, HEADER_H - 5);
    }

    private void moveTo(int nx, int ny) {
        int dx = nx - winX, dy = ny - winY;
        if (dx == 0 && dy == 0) return;
        winX = nx;
        winY = ny;
        for (UiElement e : fixed) {
            e.x += dx; e.y += dy;
            e.relX += dx; e.relY += dy;
        }
        scroll.translate(dx, dy);
    }

    private final class Grip extends UiElement {
        private boolean grabbed;
        private double grabX, grabY;
        Grip() {
            tooltip(ModConfig.descriptionsRussian
                    ? "Перетащи за заголовок. ПКМ: вернуть в центр."
                    : "Drag the title to move. Right-click to center.");
        }
        @Override public void render(GuiGraphicsExtractor g, Font font, float dt) {
            int mid = x + w / 2, gy = y + h - 5;
            int color = grabbed || hovered ? UiTheme.accentLight() : UiTheme.TEXT_DIM;
            for (int i = -1; i <= 1; i++)
                UiTheme.fill(g, mid + i * 5 - 1, gy, mid + i * 5 + 1, gy + 2, color);
        }
        @Override public boolean mouseClicked(double mx, double my, int button) {
            if (button == 1 && !grabbed) {
                HudLayout.set(KEY, WindowAnchor.CENTER, WindowAnchor.CENTER);
                moveTo(WindowAnchor.position(WindowAnchor.CENTER, width, winW),
                       WindowAnchor.position(WindowAnchor.CENTER, height, winH));
                return true;
            }
            if (button != 0) return false;
            grabbed = true;
            grabX = mx - winX; grabY = my - winY;
            return true;
        }
        @Override public boolean mouseDragged(double mx, double my, int button) {
            if (!grabbed || button != 0) return false;
            int nx = WindowAnchor.clamp((int)Math.round(mx - grabX), width, winW);
            int ny = WindowAnchor.clamp((int)Math.round(my - grabY), height, winH);
            if (nx != winX || ny != winY) {
                int[] old = HudLayout.get(KEY, WindowAnchor.CENTER, WindowAnchor.CENTER);
                HudLayout.set(KEY, nx == winX ? old[0] : WindowAnchor.encode(nx, width, winW, old[0]),
                                   ny == winY ? old[1] : WindowAnchor.encode(ny, height, winH, old[1]));
                moveTo(nx, ny);
            }
            return true;
        }
        @Override public boolean mouseReleased(double mx, double my, int button) {
            if (button != 0) return false;
            grabbed = false;
            return true;
        }
    }
}
