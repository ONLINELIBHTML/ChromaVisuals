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

    public MusicPlayerModule() {
        super("Music Player", "Built-in music player with a library, search, favorites and internet radio. Press M to open",
                Category.MEDIA, true);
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
