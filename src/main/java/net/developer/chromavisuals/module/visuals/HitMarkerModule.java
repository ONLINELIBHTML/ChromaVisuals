package net.developer.chromavisuals.module.visuals;

import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ColorSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.developer.chromavisuals.module.pvp.CombatTracker;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;

/** Крестик у прицела при попадании, как в шутерах. Крит - другим цветом. */
public class HitMarkerModule extends Module {

    private final ColorSetting color = register(new ColorSetting("Color", "Color of a normal hit", 255, 255, 255, 255));
    private final ColorSetting critColor = register(new ColorSetting("Crit Color", "Color of a critical hit", 255, 90, 90, 255));
    private final NumberSetting size = register(new NumberSetting("Size", "How big the marker is", 2, 12, 1, 5, " px"));
    private final NumberSetting duration = register(new NumberSetting("Duration", "How long the marker stays", 0.1f, 1f, 0.05f, 0.3f, " s"));
    private final BooleanSetting sound = register(new BooleanSetting("Hit Sound", "Short click sound on every hit", false));

    private final BooleanSetting studio = register(new BooleanSetting("Studio Colors", "Use the Studio gradient", false));
    private long shownAt;
    private Object owner, world;
    private boolean showing;
    private boolean crit;

    public HitMarkerModule() {
        super("Hit Marker", "Cross near the crosshair on hit", Category.VISUALS, false);
        CombatTracker.onHit((target, isCrit) -> {
            if (!this.isEnabled()) {
                return;
            }
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || mc.level == null || target.level() != mc.level) return;
            owner = mc.player; world = mc.level;
            this.shownAt = System.nanoTime();
            showing = true;
            this.crit = isCrit;
            if (this.sound.get()) {
                Minecraft.getInstance().getSoundManager().play(
                        SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_HAT.value(), isCrit ? 1.6f : 1.9f, 0.5f));
            }
        });
    }

    @Override
    public void renderHud(GuiGraphicsExtractor g, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        if (!showing || owner != mc.player || world != mc.level || mc.options.hideGui || !ModConfig.hudEnabled || !mc.options.getCameraType().isFirstPerson()) {
            return;
        }
        float t = (System.nanoTime() - this.shownAt) / (this.duration.get() * 1e9f);
        if (t < 0 || t >= 1f) {
            showing = false;
            return;
        }
        float alpha = t < 0.6f ? 1f : 1f - (t - 0.6f) / 0.4f;
        int c = UiTheme.withAlpha(this.crit ? this.critColor.argb() : this.color.argb(), alpha);
        float cx = mc.getWindow().getGuiScaledWidth() / 2f;
        float cy = mc.getWindow().getGuiScaledHeight() / 2f;
        float gap = 2.5f + 4f * (1-t)*(1-t);
        float len = this.size.get() * (1f - 0.35f*t*t);
        for (int i = 0; i < 4; i++) {
            float dx = (i & 1) == 0 ? 1 : -1;
            float dy = (i & 2) == 0 ? 1 : -1;
            if (studio.get()) {
                c = UiTheme.withAlpha(NeonStudioModule.spectrum((i & 1) == 0 ? 0 : 1), alpha);
                if (crit) c = UiTheme.lerpColor(c, UiTheme.withAlpha(0xFFFFFFFF,alpha),0.45f);
                UiTheme.line(g,cx+dx*gap,cy+dy*gap,cx+dx*(gap+len),cy+dy*(gap+len),3.5f,UiTheme.withAlpha(c,0.2f));
            }
            UiTheme.line(g, cx + dx * gap, cy + dy * gap, cx + dx * (gap + len), cy + dy * (gap + len), 1.5f, c);
        }
    }

    @Override
    protected void onDisable() { showing = false; owner = world = null; }
}
