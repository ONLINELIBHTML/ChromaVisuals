package net.developer.chromavisuals.module.world;

import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ModeSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.module.hud.NotificationsModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Действие по клавише: копирует ваши координаты в буфер обмена, чтобы вставить другу. */
public class CopyCoordinatesModule extends Module {

    private final ModeSetting format = register(new ModeSetting("Format", "How the copied text looks",
            new String[]{"X Y Z", "X, Y, Z", "X: Y: Z: (with dimension)"}, 0));

    public CopyCoordinatesModule() {
        super("Copy Coordinates", "Bind a key: it copies your coordinates to the clipboard", Category.WORLD, false);
    }

    @Override
    protected void onEnable() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p != null && mc.level != null) {
            int x = p.getBlockX();
            int y = p.getBlockY();
            int z = p.getBlockZ();
            String text = switch (this.format.index()) {
                case 1 -> x + ", " + y + ", " + z;
                case 2 -> "X: " + x + " Y: " + y + " Z: " + z + " (" + mc.level.dimension().identifier().getPath() + ")";
                default -> x + " " + y + " " + z;
            };
            mc.keyboardHandler.setClipboard(text);
            NotificationsModule.push("Coordinates copied", text, 0xFF5BDA6A, new ItemStack(Items.COMPASS));
        }
        // Это действие, а не переключатель: сразу выключаемся
        this.setEnabled(false);
    }
}
