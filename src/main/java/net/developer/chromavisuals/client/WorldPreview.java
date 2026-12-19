package net.developer.chromavisuals.client;

import net.developer.chromavisuals.Translations;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.ModuleManager;
import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.PauseScreen;

import java.util.ArrayList;
import java.util.List;

/**
 * Просмотр визуала в мире: меню закрывается, камера переходит к виду от третьего лица,
 * функции временно включаются. Esc возвращает всё как было и открывает меню на той же странице.
 */
public final class WorldPreview {

    private static boolean active;
    private static final List<Module> TURNED_ON = new ArrayList<>();
    private static CameraType camera;
    private static Runnable reopen;

    private WorldPreview() {
    }

    public static boolean active() {
        return active;
    }

    public static void start(List<Module> modules, Runnable back) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || active) {
            return;
        }
        active = true;
        reopen = back;
        TURNED_ON.clear();
        for (Module m : modules) {
            if (!m.isEnabled()) {
                m.setEnabled(true);
                TURNED_ON.add(m);
            }
        }
        ModuleManager.syncGroups();
        camera = mc.options.getCameraType();
        // плащ видно со спины, остальное - спереди
        boolean cape = modules.stream().anyMatch(m -> m.name().equals("Chroma Cape"));
        mc.options.setCameraType(cape ? CameraType.THIRD_PERSON_BACK : CameraType.THIRD_PERSON_FRONT);
        mc.setScreen(null);
    }

    /** Каждый тик: Esc открывает меню паузы, вместо него возвращаемся в меню мода. */
    public static void tick(Minecraft mc) {
        if (!active) {
            return;
        }
        if (mc.player == null) {
            finish(mc, false);
            return;
        }
        if (mc.screen instanceof PauseScreen) {
            finish(mc, true);
        }
    }

    private static void finish(Minecraft mc, boolean back) {
        active = false;
        for (Module m : TURNED_ON) {
            m.setEnabled(false);
        }
        TURNED_ON.clear();
        ModuleManager.syncGroups();
        if (camera != null) {
            mc.options.setCameraType(camera);
        }
        if (back && reopen != null) {
            reopen.run();
        }
        reopen = null;
    }

    public static void render(GuiGraphicsExtractor g, Minecraft mc) {
        if (!active) {
            return;
        }
        String text = Translations.ui("Preview: F5 changes the view, Esc goes back to the menu");
        int w = ModFont.width(mc.font, text) + 16;
        int x = mc.getWindow().getGuiScaledWidth() / 2 - w / 2;
        int y = mc.getWindow().getGuiScaledHeight() - 74;
        UiTheme.rrect(g, x, y, w, 16, 6, 0xB0101018);
        ModFont.draw(g, mc.font, text, x + 8, y + 4, 0xFFFFFFFF, false);
    }
}
