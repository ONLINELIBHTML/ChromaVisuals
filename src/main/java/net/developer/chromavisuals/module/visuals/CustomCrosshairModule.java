package net.developer.chromavisuals.module.visuals;

import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ColorSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Свой прицел. Ванильный прицел скрывается через замену HUD-элемента
 * CROSSHAIR в ChromaVisualsClient (миксин не нужен).
 */
public class CustomCrosshairModule extends Module {

    public static CustomCrosshairModule INSTANCE;

    public final NumberSetting size = register(new NumberSetting("Size", "Base crosshair size", 2, 20, 1, 6, " px"));
    public final NumberSetting offsetX = register(new NumberSetting("Offset X", "Horizontal crosshair center offset", -300, 300, 1, 0, " px"));
    public final NumberSetting offsetY = register(new NumberSetting("Offset Y", "Vertical crosshair center offset", -300, 300, 1, 0, " px"));
    public final NumberSetting lenLeft = register(new NumberSetting("Left Length", "Left arm length", 0, 40, 1, 8, " px"));
    public final NumberSetting lenRight = register(new NumberSetting("Right Length", "Right arm length", 0, 40, 1, 6, " px"));
    public final NumberSetting lenUp = register(new NumberSetting("Top Length", "Top arm length", 0, 40, 1, 8, " px"));
    public final NumberSetting lenDown = register(new NumberSetting("Bottom Length", "Bottom arm length", 0, 40, 1, 6, " px"));
    public final NumberSetting thickness = register(new NumberSetting("Thickness", "Line thickness", 1, 6, 1, 2, " px"));
    public final NumberSetting gap = register(new NumberSetting("Gap", "Gap from the center", 0, 20, 1, 3, " px"));
    public final ColorSetting color = register(new ColorSetting("Color", "Crosshair color", 255, 255, 255, 255).hud());
    public final BooleanSetting outline = register(new BooleanSetting("Outline", "Black outline for contrast", true));
    public final BooleanSetting dynamic = register(new BooleanSetting("Dynamic Mode",
            "Opens up after a hit and closes when the attack is recharged", true));
    public final NumberSetting spread = register(new NumberSetting("Max Spread", "How far the arms open right after a hit", 1, 12, 1, 6, " px"));
    public final BooleanSetting dimCharging = register(new BooleanSetting("Dim While Charging",
            "Crosshair is see-through until the hit is ready", true));

    public CustomCrosshairModule() {
        super("Custom Crosshair", "Your own crosshair", Category.VISUALS, false);
        INSTANCE = this;
    }

    @Override
    public void renderHud(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
        Minecraft client = Minecraft.getInstance();

        if (client.player == null || client.options.hideGui || net.developer.chromavisuals.client.ChromaVisualsClient.screenHidesHud(client)) {
            return;
        }

        int cx = client.getWindow().getGuiScaledWidth() / 2;
        int cy = client.getWindow().getGuiScaledHeight() / 2;

        float charge = this.dynamic.get() ? Math.max(0f, Math.min(1f, client.player.getAttackStrengthScale(0.0f))) : 1f;
        this.draw(graphics, cx + Math.round(this.offsetX.get()), cy + Math.round(this.offsetY.get()), this.gapFor(charge), charge);
    }

    /** Зазор при заряде удара charge (0 - только ударил, 1 - готов). */
    public int gapFor(float charge) {
        int gp = Math.round(this.gap.get());
        if (this.dynamic.get()) {
            gp += Math.round((1f - charge) * this.spread.get());
        }
        return gp;
    }

    public void draw(GuiGraphicsExtractor graphics, int ccx, int ccy, int gp) {
        this.draw(graphics, ccx, ccy, gp, 1f);
    }

    /** Draws the crosshair with the current settings, used by the menu preview too. */
    public void draw(GuiGraphicsExtractor graphics, int ccx, int ccy, int gp, float charge) {
        int th = Math.round(this.thickness.get());
        int left = Math.round(this.lenLeft.get());
        int right = Math.round(this.lenRight.get());
        int up = Math.round(this.lenUp.get());
        int down = Math.round(this.lenDown.get());

        if (this.outline.get()) {
            this.drawCross(graphics, ccx, ccy, th + 2, Math.max(0, gp - 1),
                    left + 1, right + 1, up + 1, down + 1, charge < 1f && this.dimCharging.get() ? 0x60000000 : 0xC0000000);
        }

        int c = this.color.argb();
        if (charge < 1f && this.dimCharging.get()) {
            int a = Math.round(((c >>> 24) & 0xFF) * (0.35f + 0.4f * charge));
            c = (a << 24) | (c & 0xFFFFFF);
        }
        this.drawCross(graphics, ccx, ccy, th, gp, left, right, up, down, c);
    }

    private void drawCross(GuiGraphicsExtractor g, int cx, int cy, int th, int gap, int left, int right, int up, int down, int color) {
        int a = th / 2;
        int b = th - a;

        g.fill(cx - a, cy - gap - up, cx + b, cy - gap, color);
        g.fill(cx - a, cy + gap, cx + b, cy + gap + down, color);
        g.fill(cx - gap - left, cy - a, cx - gap, cy + b, color);
        g.fill(cx + gap, cy - a, cx + gap + right, cy + b, color);
    }
}