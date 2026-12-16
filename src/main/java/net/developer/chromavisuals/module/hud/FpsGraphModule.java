package net.developer.chromavisuals.module.hud;

import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.HudDraggable;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.client.HudStyle;
import net.developer.chromavisuals.client.ModFont;
import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.developer.chromavisuals.api.module.NumberSetting;

/** График FPS за последние секунды: видно фризы и просадки. */
public class FpsGraphModule extends Module implements HudDraggable {

    private static final int W = 90;
    private static final int H = 30;

    private final NumberSetting x = register(new NumberSetting("X", "Horizontal position (-1 = right edge)", -1, 4000, 1, -1, " px"));
    private final NumberSetting y = register(new NumberSetting("Y", "Vertical position", 0, 4000, 1, 250, " px"));

    private final int[] samples = new int[W];
    private int head;
    private long lastSample;

    public FpsGraphModule() {
        super("FPS Graph", "A small graph of your FPS to spot stutters and drops", Category.PERFORMANCE, false);
        this.x.setVisible(false);
        this.y.setVisible(false);
    }

    @Override
    public void renderHud(GuiGraphicsExtractor g, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || !ModConfig.hudEnabled) {
            return;
        }
        long now = System.currentTimeMillis();
        if (now - this.lastSample >= 100) {
            this.lastSample = now;
            this.samples[this.head] = mc.getFps();
            this.head = (this.head + 1) % W;
        }
        int max = 30;
        int min = Integer.MAX_VALUE;
        long sum = 0;
        int count = 0;
        for (int s : this.samples) {
            if (s > 0) {
                max = Math.max(max, s);
                min = Math.min(min, s);
                sum += s;
                count++;
            }
        }
        int px = this.left();
        int py = Math.round(this.y.get());
        HudStyle.panel(g, px, py, W + 6, H + 16, 1f);
        for (int i = 0; i < W; i++) {
            int s = this.samples[(this.head + i) % W];
            if (s <= 0) {
                continue;
            }
            int bh = Math.max(1, Math.round((float) s / max * H));
            int color = s >= 60 ? 0xFF5BDA6A : s >= 30 ? 0xFFF2D14A : 0xFFE5484D;
            UiTheme.fill(g, px + 3 + i, py + 3 + H - bh, px + 4 + i, py + 3 + H, UiTheme.withAlpha(color, 0.85f));
        }
        String t = "FPS " + mc.getFps() + "  avg " + (count == 0 ? 0 : sum / count) + "  min " + (count == 0 ? 0 : min);
        ModFont.draw(g, mc.font, ModFont.head(mc.font, t, W), px + 3, py + H + 5, 0xFFF4F5FA, false);
    }

    @Override
    public String hudLabel() {
        return "FPS Graph";
    }

    private int left() {
        int px = Math.round(this.x.get());
        return px < 0 ? Minecraft.getInstance().getWindow().getGuiScaledWidth() - W - 12 : px;
    }

    @Override
    public int hudX() {
        return this.left();
    }

    @Override
    public int hudY() {
        return Math.round(this.y.get());
    }

    @Override
    public int hudWidth() {
        return W + 6;
    }

    @Override
    public int hudHeight() {
        return H + 16;
    }

    @Override
    public void setHudPosition(int hx, int hy) {
        this.x.set(hx);
        this.y.set(hy);
    }
}
