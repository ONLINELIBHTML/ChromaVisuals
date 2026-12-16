package net.developer.chromavisuals.module.overview;

import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.config.SafeJsonFile;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;

import java.nio.file.Path;

/** Кнопка «Последний сервер» в главном меню: заходит туда, где вы играли в прошлый раз. */
public class LastServerModule extends Module {

    private String name;
    private String ip;
    private boolean loaded;

    public LastServerModule() {
        super("Last Server Button", "A button in the main menu that joins the server you played on last time", Category.OVERVIEW, false);
        ClientPlayConnectionEvents.JOIN.register((handler, sender, mc) -> {
            ServerData server = mc.getCurrentServer();
            if (server != null && !server.isLan() && !server.isRealm()) {
                this.name = server.name;
                this.ip = server.ip;
                SafeJsonFile.write(file(), this.name + "\n" + this.ip);
            }
        });
        ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
            if (!this.isEnabled() || !(screen instanceof TitleScreen)) {
                return;
            }
            this.load();
            if (this.ip == null) {
                return;
            }
            String label = "▶ " + (this.name == null || this.name.isBlank() ? this.ip : this.name);
            if (label.length() > 26) {
                label = label.substring(0, 25) + "…";
            }
            Button button = Button.builder(Component.literal(label), b -> {
                ServerData data = new ServerData(this.name == null ? this.ip : this.name, this.ip, ServerData.Type.OTHER);
                ConnectScreen.startConnecting(screen, mc, ServerAddress.parseString(this.ip), data, false, null);
            }).bounds(4, 4, 150, 20).build();
            Screens.getWidgets(screen).add(button);
        });
    }

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("chromavisuals").resolve("lastserver.txt");
    }

    private void load() {
        if (this.loaded) {
            return;
        }
        this.loaded = true;
        String text = SafeJsonFile.load(file(), s -> s);
        if (text == null) {
            return;
        }
        String[] parts = text.split("\n");
        if (parts.length >= 2 && !parts[1].isBlank()) {
            this.name = parts[0].trim();
            this.ip = parts[1].trim();
        }
    }
}
