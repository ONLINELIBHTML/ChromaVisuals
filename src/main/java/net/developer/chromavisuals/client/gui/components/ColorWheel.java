package net.developer.chromavisuals.client.gui.components;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/** Круг оттенков: угол это оттенок, расстояние от центра это насыщенность. */
public final class ColorWheel {

    private static final int SIZE = 128;
    private static final Identifier ID = Identifier.fromNamespaceAndPath("chromavisuals", "dynamic/color_wheel");
    private static DynamicTexture texture;

    private ColorWheel() {
    }

    private static Identifier texture() {
        if (texture == null) {
            texture = new DynamicTexture(() -> "chromavisuals color wheel", SIZE, SIZE, false);
            Minecraft.getInstance().getTextureManager().register(ID, texture);
            NativeImage img = texture.getPixels();
            float c = (SIZE - 1) / 2f;
            for (int y = 0; y < SIZE; y++) {
                for (int x = 0; x < SIZE; x++) {
                    float dx = x - c;
                    float dy = y - c;
                    float r = (float) Math.sqrt(dx * dx + dy * dy) / c;
                    float edge = Mth.clamp((1f - r) * c + 0.5f, 0f, 1f); // сглаженный край
                    float hue = (float) ((Math.atan2(dy, dx) / (Math.PI * 2) + 1.0) % 1.0);
                    int rgb = Mth.hsvToRgb(hue, Math.min(1f, r), 1f) & 0xFFFFFF;
                    img.setPixel(x, y, (Math.round(edge * 255) << 24) | rgb);
                }
            }
            texture.upload();
        }
        return ID;
    }

    /** Рисует круг; brightness затемняет его так же, как затемнится выбранный цвет. */
    public static void draw(GuiGraphicsExtractor g, int x, int y, int size, float brightness) {
        int v = Math.round(Mth.clamp(brightness, 0f, 1f) * 255);
        int tint = 0xFF000000 | (v << 16) | (v << 8) | v;
        g.blit(RenderPipelines.GUI_TEXTURED, texture(), x, y, 0f, 0f, size, size, SIZE, SIZE, SIZE, SIZE, UiTheme.withAlpha(tint, UiTheme.fade));
    }

    /** {оттенок, насыщенность} точки круга или null, если точка вне круга (с запасом slack). */
    public static float[] pick(double mx, double my, int x, int y, int size, boolean clampInside) {
        double c = size / 2.0;
        double dx = mx - (x + c);
        double dy = my - (y + c);
        double r = Math.sqrt(dx * dx + dy * dy) / c;
        if (r > 1.0 && !clampInside) {
            return null;
        }
        float hue = (float) ((Math.atan2(dy, dx) / (Math.PI * 2) + 1.0) % 1.0);
        return new float[]{hue, (float) Math.min(1.0, r)};
    }

    public static float[] rgbToHsv(int rgb) {
        float r = (rgb >> 16 & 0xFF) / 255f;
        float gr = (rgb >> 8 & 0xFF) / 255f;
        float b = (rgb & 0xFF) / 255f;
        float max = Math.max(r, Math.max(gr, b));
        float min = Math.min(r, Math.min(gr, b));
        float d = max - min;
        float h = 0f;
        if (d > 0f) {
            if (max == r) {
                h = ((gr - b) / d) % 6f;
            } else if (max == gr) {
                h = (b - r) / d + 2f;
            } else {
                h = (r - gr) / d + 4f;
            }
            h /= 6f;
            if (h < 0f) {
                h += 1f;
            }
        }
        return new float[]{h, max == 0f ? 0f : d / max, max};
    }
}
