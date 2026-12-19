package net.developer.chromavisuals.module.qol;

import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.KeybindSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.client.ActionKey;
import net.developer.chromavisuals.client.gui.ModBrowserScreen;
import net.minecraft.client.Minecraft;

/** Загрузка модов с Modrinth прямо в игре (кнопка на странице функции или своя клавиша). */
public class ModBrowserModule extends Module {

    private final KeybindSetting openKey = register(new KeybindSetting("Open Key", KeybindSetting.NONE));

    public ModBrowserModule() {
        super("Mod Browser", "Download mods from Modrinth in game (at your own risk)", Category.OVERVIEW, false);
    }

    @Override
    public void onTick() {
        Minecraft mc = Minecraft.getInstance();
        if (ActionKey.pressed(this.openKey) && mc.screen == null) {
            mc.setScreen(new ModBrowserScreen(null));
        }
    }
}
