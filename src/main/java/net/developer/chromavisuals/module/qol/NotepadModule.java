package net.developer.chromavisuals.module.qol;

import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.KeybindSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.client.ActionKey;
import net.developer.chromavisuals.client.gui.NotepadScreen;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

/** Блокнот в игре: заметки, список дел, места и история смертей. Открывается своей клавишей. */
public class NotepadModule extends Module {

    private static NotepadModule INSTANCE;

    private final KeybindSetting openKey = register(new KeybindSetting("Open Key", GLFW.GLFW_KEY_N));
    private final BooleanSetting logDeaths = register(new BooleanSetting("Death History",
            "Write every death into the notepad: time, coordinates, dimension and what killed you", true));

    public NotepadModule() {
        super("Notepad", "In-game notepad (N): notes, to-do, places, deaths", Category.UTILITY, false);
        INSTANCE = this;
    }

    public static boolean logsDeaths() {
        return INSTANCE != null && INSTANCE.isEnabled() && INSTANCE.logDeaths.get();
    }

    @Override
    public void onTick() {
        Minecraft mc = Minecraft.getInstance();
        if (ActionKey.pressed(this.openKey) && mc.screen == null) {
            mc.setScreen(new NotepadScreen(null));
        }
    }
}
