package net.developer.chromavisuals.module.media;

import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.KeybindSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.TextSetting;
import net.developer.chromavisuals.client.ActionKey;
import net.developer.chromavisuals.client.gui.MusicPlayerScreen;
import net.developer.chromavisuals.media.player.MusicPlayer;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

/** Встроенный музыкальный плеер: клавиша открывает его окно, ещё три клавиши управляют музыкой в игре. */
public class MusicPlayerModule extends Module {

    private final KeybindSetting openKey = register(new KeybindSetting("Open Key", GLFW.GLFW_KEY_M));
    private final KeybindSetting pauseKey = register(new KeybindSetting("Play/Pause Key", KeybindSetting.NONE));
    private final KeybindSetting nextKey = register(new KeybindSetting("Next Key", KeybindSetting.NONE));
    private final KeybindSetting prevKey = register(new KeybindSetting("Previous Key", KeybindSetting.NONE));
    private final TextSetting folder = register(new TextSetting("Music Folder",
            "Your own folder with music, for example C:\\Users\\Name\\Music\\Playlist", "", "Path to a folder", 260));
    private final BooleanSetting systemFolder = register(new BooleanSetting("System Music Folder",
            "Also read the Music folder of your user account", true));
    private final BooleanSetting stopOnDisable = register(new BooleanSetting("Stop When Off",
            "Stop the music when this function is turned off", true));

    private final net.developer.chromavisuals.api.module.ModeSetting theme = register(new net.developer.chromavisuals.api.module.ModeSetting(
            "Player Theme", "Look of the player window: Same as menu, or its own theme",
            new String[]{"Same As Menu", "Default", "Pure Black", "Pure White", "Midnight", "Rainbow"}, 0));
    private final BooleanSetting ownColor = register(new BooleanSetting("Own Player Color",
            "Use the color below for buttons, progress bar and highlights instead of the menu color", false));
    private final net.developer.chromavisuals.api.module.ColorSetting color = register(new net.developer.chromavisuals.api.module.ColorSetting(
            "Player Color", "Color of the player buttons, progress bar and highlights", 30, 215, 96, 255));

    public static MusicPlayerModule INSTANCE;

    /** Тема окна плеера (-1: как у меню). */
    public static int playerTheme() {
        MusicPlayerModule m = INSTANCE;
        return m == null || m.theme.index() == 0 ? -1 : m.theme.index() - 1;
    }

    /** Свой цвет плеера или 0. */
    public static int playerColor() {
        MusicPlayerModule m = INSTANCE;
        return m != null && m.ownColor.get() ? m.color.argb() : 0;
    }

    public MusicPlayerModule() {
        super("Music Player", "Music player with online search (M), beta",
                Category.MEDIA, false);
        INSTANCE = this;
    }

    @Override
    public void onTick() {
        Minecraft mc = Minecraft.getInstance();
        MusicPlayer.configure(this.folder.get(), this.systemFolder.get());
        if (ActionKey.pressed(this.openKey) && mc.screen == null) {
            mc.setScreen(new MusicPlayerScreen(null));
        }
        if (ActionKey.pressed(this.pauseKey)) {
            MusicPlayer.ensureLoaded();
            MusicPlayer.togglePause();
        }
        if (ActionKey.pressed(this.nextKey)) {
            MusicPlayer.next();
        }
        if (ActionKey.pressed(this.prevKey)) {
            MusicPlayer.previous();
        }
    }

    @Override
    protected void onDisable() {
        if (this.stopOnDisable.get()) {
            MusicPlayer.stop();
        }
    }
}
