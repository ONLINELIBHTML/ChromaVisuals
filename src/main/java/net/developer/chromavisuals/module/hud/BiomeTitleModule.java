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
import net.minecraft.locale.Language;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;

import java.util.Locale;

/** Красивое название биома в центре экрана, когда вы в него входите - как в приключенческих играх. */
public class BiomeTitleModule extends Module {

    private final NumberSetting duration = register(new NumberSetting("Duration", "How long the title stays", 1, 6, 0.5f, 3, " s"));
    private final NumberSetting size = register(new NumberSetting("Size", "Title size", 1, 3, 0.1f, 1.8f, "x"));

    private Identifier current;
    private Identifier shown;
    private Language shownLanguage;
    private String shownText;
    private long shownAt;
    private int stableTicks;
    private Identifier candidate;
    private Object world, owner;

    public BiomeTitleModule() {
        super("Biome Title", "Biome name when you enter it", Category.HUD, false);
    }

    @Override
    protected void onEnable() {
        clear();
    }

    @Override
    protected void onDisable(){clear();}
    private void clear(){current=shown=candidate=null;stableTicks=0;world=owner=null;shownAt=0;shownLanguage=null;shownText=null;}

    @Override
    public void onTick() {
        Minecraft mc = Minecraft.getInstance();
        if(mc.level==null||mc.player==null){clear();return;}
        if(world!=mc.level||owner!=mc.player){clear();world=mc.level;owner=mc.player;}
        ResourceKey<Biome> key = mc.level.getBiome(mc.player.blockPosition()).unwrapKey().orElse(null);
        Identifier id = key == null ? null : key.identifier();
        if(id==null){candidate=null;stableTicks=0;return;}
        if (this.current == null) {
            this.current = id; // при входе в мир не показываем
            return;
        }
        // Биом должен продержаться секунду, иначе на границе название будет мигать
        if (!id.equals(this.current)) {
            if (id.equals(this.candidate)) {
                if (++this.stableTicks >= 20) {
                    this.current = id;
                    this.shown = id;
                    this.shownLanguage = null;
                    this.shownText = null;
                    this.shownAt = System.nanoTime();
                    candidate=null;stableTicks=0;
                }
            } else {
                this.candidate = id;
                this.stableTicks = 1;
            }
        } else {candidate=null;stableTicks=0;}
    }

    private static String pretty(String path) {
        StringBuilder b = new StringBuilder();
        for (String part : path.split("[/_]+")) {
            if (!part.isEmpty()) {
                b.append(part.substring(0, 1).toUpperCase(Locale.ROOT)).append(part.substring(1)).append(' ');
            }
        }
        return b.toString().trim();
    }

    /** Resolve once per shown ID / active language resource set, never on idle ticks. */
    private String displayName() {
        Language lang = Language.getInstance();
        if (lang != this.shownLanguage || this.shownText == null) {
            String path = this.shown.getPath();
            String translationKey = "biome." + this.shown.getNamespace() + "." + path.replace('/', '.');
            this.shownText = lang.getOrDefault(translationKey, pretty(path));
            this.shownLanguage = lang;
        }
        return this.shownText;
    }

    @Override
    public void renderHud(GuiGraphicsExtractor g, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        if (this.shown == null || world!=mc.level || owner!=mc.player || mc.options.hideGui || !ModConfig.hudEnabled) {
            return;
        }
        float t = (System.nanoTime() - this.shownAt) / (this.duration.get() * 1e9f);
        if (t >= 1f) {
            this.shown = null;
            this.shownLanguage = null;
            this.shownText = null;
            return;
        }
        float alpha = t < 0.15f ? t / 0.15f : t > 0.7f ? (1f - t) / 0.3f : 1f;
        int cx = mc.getWindow().getGuiScaledWidth() / 2;
        int cy = mc.getWindow().getGuiScaledHeight() / 4;
        String label = displayName();
        int w = ModFont.widthBold(mc.font, label);
        float s=Math.min(this.size.get(),Math.max(1,g.guiWidth()-12)/(float)Math.max(1,w));
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate(cx, cy);
        pose.scale(s, s);
        ModFont.drawBoldLiteral(g, mc.font, label, -w / 2 + 1, 1, UiTheme.withAlpha(0xFF000000, alpha * 0.6f), false);
        ModFont.drawBoldLiteral(g, mc.font, label, -w / 2, 0, UiTheme.withAlpha(0xFFF4F5FA, alpha), false);
        int lw = Math.round(w * 0.6f * Math.min(1f, t / 0.2f));
        UiTheme.fill(g, -lw / 2, 11, lw / 2, 12, UiTheme.withAlpha(UiTheme.hudAccent(), alpha));
        pose.popMatrix();
    }
}
