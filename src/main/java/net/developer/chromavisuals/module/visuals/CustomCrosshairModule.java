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

    public final NumberSetting size = register(new NumberSetting("Size", "Scales arm lengths, thickness and gap (6 = original pixel size)", 2, 20, 1, 6, " px"));
    public final NumberSetting offsetX = register(new NumberSetting("Offset X", "Horizontal crosshair center offset", -300, 300, 1, 0, " px"));
    public final NumberSetting offsetY = register(new NumberSetting("Offset Y", "Vertical crosshair center offset", -300, 300, 1, 0, " px"));
    public final NumberSetting lenLeft = register(new NumberSetting("Left Length", "Left arm length", 0, 40, 1, 8, " px"));
    public final NumberSetting lenRight = register(new NumberSetting("Right Length", "Right arm length", 0, 40, 1, 6, " px"));
    public final NumberSetting lenUp = register(new NumberSetting("Top Length", "Top arm length", 0, 40, 1, 8, " px"));
    public final NumberSetting lenDown = register(new NumberSetting("Bottom Length", "Bottom arm length", 0, 40, 1, 6, " px"));
    public final NumberSetting thickness = register(new NumberSetting("Thickness", "Line thickness", 1, 6, 1, 2, " px"));
    public final NumberSetting gap = register(new NumberSetting("Gap", "Gap from the center", 0, 20, 1, 3, " px"));
    public final ColorSetting color = register(new ColorSetting("Color", "Crosshair color", 255, 255, 255, 255).hud());
    public final BooleanSetting outline = register(new BooleanSetting("Outline", "Contrasting dark or light outline based on your crosshair color", true));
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

        int cx = client.getWindow().getGuiScaledWidth()/2;
        int cy = client.getWindow().getGuiScaledHeight()/2;
        float charge = this.dynamic.get() ? normalized(client.player.getAttackStrengthScale(
                deltaTracker.getGameTimeDeltaPartialTick(false))) : 1f;
        drawAtOrigin(graphics,cx,cy,charge);
    }

    private static float normalized(float v) {
        return Float.isFinite(v)?Math.max(0f,Math.min(1f,v)):1f;
    }

    /** Preserve every previous default at Size 6; a zero-length arm stays zero. */
    private int scaled(float pixels) {
        return pixels<=0?0:Math.max(1,Math.round(pixels*this.size.get()/6f));
    }

    public int gapFor(float charge) {
        float pixels=gap.get();
        if(dynamic.get()) pixels+=(1f-normalized(charge))*spread.get();
        return scaled(pixels);
    }

    /** Bounding radius of the actual scaled geometry relative to the screen origin; includes the configured offsets. */
    public int reachX() {
        int gp=gapFor(0), r=Math.max(scaled(thickness.get()),gp+Math.max(scaled(lenLeft.get()),scaled(lenRight.get())));
        return Math.abs(Math.round(offsetX.get()))+r+(outline.get()?1:0);
    }
    public int reachY() {
        int gp=gapFor(0), r=Math.max(scaled(thickness.get()),gp+Math.max(scaled(lenUp.get()),scaled(lenDown.get())));
        return Math.abs(Math.round(offsetY.get()))+r+(outline.get()?1:0);
    }

    /** Render and preview both enter here with the unshifted screen center. */
    public void drawAtOrigin(GuiGraphicsExtractor g,int cx,int cy,float charge) {
        draw(g,cx+Math.round(offsetX.get()),cy+Math.round(offsetY.get()),gapFor(charge),charge);
    }

    public void draw(GuiGraphicsExtractor graphics, int ccx, int ccy, int gp) {
        draw(graphics,ccx,ccy,gp,1f);
    }

    /** Draw at an explicit crosshair center, with a previously computed scaled gap. */
    public void draw(GuiGraphicsExtractor g,int cx,int cy,int gp,float rawCharge) {
        int th=scaled(thickness.get());
        int left=scaled(lenLeft.get()),right=scaled(lenRight.get());
        int up=scaled(lenUp.get()),down=scaled(lenDown.get());
        int c=color.argb();
        int alpha=c>>>24;
        if(alpha==0 || left+right+up+down==0)return;
        float charge=dynamic.get()?normalized(rawCharge):1f;
        float opacity=dimCharging.get()?0.35f+0.65f*charge:1f;
        int a=Math.round(alpha*opacity);
        if(a<=0)return;
        if(outline.get()) {
            int brightness=(54*((c>>16)&255)+183*((c>>8)&255)+19*(c&255))>>8;
            int contrastRgb=brightness>=128?0x10141A:0xF5F8FF;
            int edge=(Math.round(a*0.84f)<<24)|contrastRgb;
            drawCross(g,cx,cy,th,gp,left,right,up,down,edge,1);
        }
        drawCross(g,cx,cy,th,gp,left,right,up,down,(a<<24)|(c&0xFFFFFF),0);
    }

    // The outline is an expansion of each actual arm, not four additional arms.
    private static void drawCross(GuiGraphicsExtractor g,int cx,int cy,int th,int gap,int left,int right,int up,int down,int color,int pad) {
        int a=th/2,b=th-a;
        if(up>0) rect(g,cx-a,cy-gap-up,cx+b,cy-gap,color,pad);
        if(down>0) rect(g,cx-a,cy+gap,cx+b,cy+gap+down,color,pad);
        if(left>0) rect(g,cx-gap-left,cy-a,cx-gap,cy+b,color,pad);
        if(right>0) rect(g,cx+gap,cy-a,cx+gap+right,cy+b,color,pad);
    }
    private static void rect(GuiGraphicsExtractor g,int x1,int y1,int x2,int y2,int color,int pad) {
        g.fill(x1-pad,y1-pad,x2+pad,y2+pad,color);
    }
}
