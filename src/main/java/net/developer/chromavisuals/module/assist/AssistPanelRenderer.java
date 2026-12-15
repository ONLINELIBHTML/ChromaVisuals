package net.developer.chromavisuals.module.assist;

import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.developer.chromavisuals.client.ModFont;
import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.ModuleManager;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.List;

public final class AssistPanelRenderer {

    private AssistPanelRenderer() {
    }

    /** Отрисовка информационного HUD (панели и группы - в HudPanels). */
    public static void render(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
        HudPanels.render(graphics);
    }
}
