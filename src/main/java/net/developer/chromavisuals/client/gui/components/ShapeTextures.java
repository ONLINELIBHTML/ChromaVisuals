package net.developer.chromavisuals.client.gui.components;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import java.util.HashMap;
import java.util.Map;

/**
 * Готовые сглаженные текстуры скруглённых углов. Каждая текстура - белый диск (или кольцо)
 * размером 2R x 2R физических пикселей с мягким краем; при отрисовке берётся четверть диска
 * для нужного угла. Текстура создаётся под текущий масштаб GUI, поэтому один пиксель текстуры
 * приходится ровно на один физический пиксель экрана и край получается гладким без фильтрации.
 *
 * Благодаря этому скруглённая панель - это 4 угла + 3 заливки (около 7 элементов) вместо
 * сотни построчных заливок: меню перестаёт упираться в число элементов GUI.
 */
final class ShapeTextures {

    private static final Map<Long, Identifier> CACHE = new HashMap<>();
    private static boolean failed;
    private static int counter;

    private ShapeTextures() {
    }

    /** Текстура диска/кольца радиуса radius (в GUI-пикселях) для масштаба scale; null - если создать не удалось. */
    static Identifier get(int radius, int scale, boolean ring) {
        if (failed || radius <= 0 || scale <= 0) {
            return null;
        }

        long key = ((long) radius << 32) | ((long) scale << 1) | (ring ? 1L : 0L);
        Identifier cached = CACHE.get(key);

        if (cached != null) {
            return cached;
        }

        try {
            Identifier id = create(radius * scale, scale, ring);
            CACHE.put(key, id);
            return id;
        } catch (RuntimeException | LinkageError e) {
            // Если текстуры по какой-то причине недоступны - UiTheme переключится на запасной способ
            System.err.println("[ChromaVisuals] Shape textures unavailable, using fallback drawing: " + e);
            failed = true;
            return null;
        }
    }

    private static Identifier create(int deviceRadius, int scale, boolean ring) {
        int size = deviceRadius * 2;
        NativeImage image = new NativeImage(size, size, false);
        float radius = deviceRadius;
        float inner = Math.max(0f, radius - scale); // толщина кольца - 1 GUI-пиксель

        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                float dx = x + 0.5f - radius;
                float dy = y + 0.5f - radius;
                float dist = (float) Math.sqrt(dx * dx + dy * dy);

                float coverage = clamp01(radius - dist + 0.5f);

                if (ring) {
                    coverage -= clamp01(inner - dist + 0.5f);
                }

                int alpha = Math.round(clamp01(coverage) * 255f);
                image.setPixel(x, y, (alpha << 24) | 0x00FFFFFF);
            }
        }

        Identifier id = Identifier.fromNamespaceAndPath("chromavisuals", "shape/" + (ring ? "ring" : "disc")
                + "_" + deviceRadius + "_" + scale + "_" + (counter++));
        DynamicTexture texture = new DynamicTexture(() -> "chromavisuals shape", image);
        texture.upload();
        Minecraft.getInstance().getTextureManager().register(id, texture);
        return id;
    }

    private static float clamp01(float v) {
        return v < 0f ? 0f : Math.min(v, 1f);
    }
}
