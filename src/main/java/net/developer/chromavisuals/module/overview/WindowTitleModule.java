package net.developer.chromavisuals.module.overview;

import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.TextSetting;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;

/** Свой заголовок окна игры: название мира или сервера, ник. */
public class WindowTitleModule extends Module {

    public static WindowTitleModule INSTANCE;

    private final TextSetting format = register(new TextSetting("Format", "Use {version}, {place} and {player}",
            "Minecraft {version} - {place}", "Minecraft {version} - {place}", 120));

    public WindowTitleModule() {
        super("Window Title", "Custom game window title", Category.OVERVIEW, false);
        INSTANCE = this;
    }

    @Override
    protected void onEnable() {
        Minecraft.getInstance().updateTitle();
    }

    @Override
    protected void onDisable() {
        Minecraft.getInstance().updateTitle();
    }

    public static String title() {
        WindowTitleModule m = INSTANCE;
        if (m == null || !m.isEnabled()) {
            return null;
        }
        Minecraft mc = Minecraft.getInstance();
        String place = "Menu";
        ServerData server = mc.getCurrentServer();
        if (mc.getSingleplayerServer() != null) {
            place = mc.getSingleplayerServer().getWorldData().getLevelName();
        } else if (server != null) {
            place = StreamerModeModule.hideServer() ? "Multiplayer" : server.name;
        }
        String player = StreamerModeModule.hideName() ? StreamerModeModule.fakeName() : mc.getUser().getName();
        return m.format.get()
                .replace("{version}", SharedConstants.getCurrentVersion().name())
                .replace("{place}", place)
                .replace("{player}", player);
    }
}
