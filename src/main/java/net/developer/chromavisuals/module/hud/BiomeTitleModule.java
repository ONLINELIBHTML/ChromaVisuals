package net.developer.chromavisuals.module.hud;

import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.client.ModFont;
import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;

import java.util.Locale;

/** Красивое название биома в центре экрана, когда вы в него входите - как в приключенческих играх. */
public class BiomeTitleModule extends Module {

    private final NumberSetting duration = register(new NumberSetting("Duration", "How long the title stays", 1, 6, 0.5f, 3, " s"));
    private final NumberSetting size = register(new NumberSetting("Size", "Title size", 1, 3, 0.1f, 1.8f, "x"));

    private String current;
    private String shown;
    private long shownAt;
    private int stableTicks;
    private String candidate;

    public BiomeTitleModule() {
        super("Biome Title", "Shows the biome name on screen when you enter a new biome", Category.HUD, false);
    }

    @Override
    protected void onEnable() {
        this.current = null;
    }

    @Override
    public void onTick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return;
        }
        ResourceKey<Biome> key = mc.level.getBiome(mc.player.blockPosition()).unwrapKey().orElse(null);
        String name = key == null ? null : pretty(key.identifier().getPath());
        if (name == null) {
            return;
        }
        if (this.current == null) {
            this.current = name; // при входе в мир не показываем
            return;
        }
        // Биом должен продержаться секунду, иначе на границе название будет мигать
        if (!name.equals(this.current)) {
            if (name.equals(this.candidate)) {
                if (++this.stableTicks >= 20) {
                    this.current = name;
                    this.shown = name;
                    this.shownAt = System.currentTimeMillis();
                }
            } else {
                this.candidate = name;
                this.stableTicks = 0;
            }
        }
    }

    private static String pretty(String path) {
        StringBuilder b = new StringBuilder();
        for (String part : path.split("_")) {
            if (!part.isEmpty()) {
                b.append(part.substring(0, 1).toUpperCase(Locale.ROOT)).append(part.substring(1)).append(' ');
            }
        }
        return b.toString().trim();
    }

    @Override
    public void renderHud(GuiGraphicsExtractor g, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        if (this.shown == null || mc.options.hideGui || !ModConfig.hudEnabled) {
            return;
        }
        float t = (System.currentTimeMillis() - this.shownAt) / (this.duration.get() * 1000f);
        if (t >= 1f) {
            this.shown = null;
            return;
        }
        float alpha = t < 0.15f ? t / 0.15f : t > 0.7f ? (1f - t) / 0.3f : 1f;
        int cx = mc.getWindow().getGuiScaledWidth() / 2;
        int cy = mc.getWindow().getGuiScaledHeight() / 4;
        float s = this.size.get();
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate(cx, cy);
        pose.scale(s, s);
        int w = ModFont.widthBold(mc.font, this.shown);
        ModFont.drawBold(g, mc.font, this.shown, -w / 2 + 1, 1, UiTheme.withAlpha(0xFF000000, alpha * 0.6f), false);
        ModFont.drawBold(g, mc.font, this.shown, -w / 2, 0, UiTheme.withAlpha(0xFFF4F5FA, alpha), false);
        int lw = Math.round(w * 0.6f * Math.min(1f, t / 0.2f));
        UiTheme.fill(g, -lw / 2, 11, lw / 2, 12, UiTheme.withAlpha(UiTheme.hudAccent(), alpha));
        pose.popMatrix();
    }
}
