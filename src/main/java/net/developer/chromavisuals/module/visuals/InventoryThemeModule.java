package net.developer.chromavisuals.module.visuals;

import com.mojang.blaze3d.platform.NativeImage;
import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ColorSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.api.module.TextSetting;
import net.developer.chromavisuals.client.mixin.ContainerScreenAccessor;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Вид инвентаря и сундуков: цвет текстуры и своя картинка на фоне.
 * Картинку кладут в папку config/chromavisuals/backgrounds (png или jpg),
 * а Focus X / Focus Y / Image Zoom выбирают, какая часть фото видна.
 * Картинка уменьшается до 512 пикселей, чтобы не занимать много памяти.
 */
public class InventoryThemeModule extends Module {

    public static InventoryThemeModule INSTANCE;
    private static final Identifier TEXTURE_ID = Identifier.fromNamespaceAndPath("chromavisuals", "dynamic/inventory_background");

    private final ColorSetting tint = register(new ColorSetting("Color", "Color of the inventory and chest windows", 120, 130, 255, 255));
    private final NumberSetting tintStrength = register(new NumberSetting("Color Strength", "How strongly the color is applied", 0, 100, 5, 60, "%"));
    private final BooleanSetting useImage = register(new BooleanSetting("Background Image",
            "Show your own picture behind the inventory. Put the file into config/chromavisuals/backgrounds", false));
    private final TextSetting file = register(new TextSetting("Image File",
            "Name of the picture in the config/chromavisuals/backgrounds folder (png or jpg)", "background.png", "my_photo.jpg", 120));
    private final NumberSetting focusX = register(new NumberSetting("Focus X",
            "Which part of the photo to show: 0 = left side, 50 = middle, 100 = right side", 0, 100, 1, 50, "%"));
    private final NumberSetting focusY = register(new NumberSetting("Focus Y",
            "Which part of the photo to show: 0 = top, 50 = middle, 100 = bottom", 0, 100, 1, 50, "%"));
    private final NumberSetting zoom = register(new NumberSetting("Image Zoom",
            "Zoom into the photo to cut off the rest (use with Focus to pick the part you want)", 1, 5, 0.05f, 1, "x"));
    private final NumberSetting windowOpacity = register(new NumberSetting("Window Opacity",
            "How much of the normal window stays on top of the picture (slots stay visible)", 0, 100, 5, 45, "%"));

    private DynamicTexture texture;
    private String loadedKey = "";
    private int imgW;
    private int imgH;
    private String error;
    private long lastCheck;

    public InventoryThemeModule() {
        super("Inventory Theme", "Inventory color and your own picture as background", Category.VISUALS, false);
        INSTANCE = this;
    }

    public static Path folder() {
        Path dir = FabricLoader.getInstance().getConfigDir().resolve("chromavisuals").resolve("backgrounds");
        try {
            Files.createDirectories(dir);
        } catch (Exception ignored) {
            // нет прав - просто не будет картинки
        }
        return dir;
    }

    @Override
    protected void onEnable() {
        folder();
    }

    @Override
    protected void onDisable() {
        this.release();
    }

    private void release() {
        if (this.texture != null) {
            Minecraft.getInstance().getTextureManager().release(TEXTURE_ID);
            this.texture = null;
        }
        this.loadedKey = "";
    }

    /** Загружает картинку при смене файла (проверка не чаще раза в секунду). */
    private boolean ensureImage() {
        String name = this.file.get().trim();
        if (name.isEmpty()) {
            return false;
        }
        Path path = folder().resolve(name).normalize();
        if (!path.startsWith(folder())) {
            return false;
        }
        long now = System.currentTimeMillis();
        if (this.texture != null && now - this.lastCheck < 1000) {
            return true;
        }
        if (this.texture == null && now - this.lastCheck < 1000) {
            return false;
        }
        this.lastCheck = now;
        String key;
        try {
            key = name + ":" + Files.getLastModifiedTime(path).toMillis();
        } catch (Exception e) {
            this.error = "File not found: " + name;
            this.release();
            return false;
        }
        if (key.equals(this.loadedKey) && this.texture != null) {
            return true;
        }
        try {
            BufferedImage src = net.developer.chromavisuals.util.SafeImage.ok(path)
                    ? javax.imageio.ImageIO.read(path.toFile()) : null;
            if (src == null) {
                this.error = "Not a picture: " + name;
                return false;
            }
            float k = Math.min(1f, 512f / Math.max(src.getWidth(), src.getHeight()));
            int w = Math.max(1, Math.round(src.getWidth() * k));
            int h = Math.max(1, Math.round(src.getHeight() * k));
            NativeImage img = new NativeImage(w, h, false);
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    int argb = src.getRGB(Math.min(src.getWidth() - 1, (int) (x / k)), Math.min(src.getHeight() - 1, (int) (y / k)));
                    img.setPixel(x, y, argb | 0xFF000000);
                }
            }
            this.release();
            this.texture = new DynamicTexture(() -> "chromavisuals inventory background", img);
            Minecraft.getInstance().getTextureManager().register(TEXTURE_ID, this.texture);
            this.imgW = w;
            this.imgH = h;
            this.loadedKey = key;
            this.error = null;
            return true;
        } catch (Exception e) {
            this.error = "Could not read: " + name;
            return false;
        }
    }

    /** Последняя ошибка загрузки (для подсказки) или null. */
    public String error() {
        return this.error;
    }

    /**
     * Рисует фон окна контейнера вместо обычной текстуры. true, если нарисовали.
     * Вызывается из миксина на blit текстур из textures/gui/container/.
     */
    public static boolean drawContainer(GuiGraphicsExtractor g, net.minecraft.client.gui.GuiGraphicsExtractor self,
                                        com.mojang.blaze3d.pipeline.RenderPipeline pipeline, Identifier id,
                                        int x, int y, float u, float v, int w, int h, int texW, int texH) {
        InventoryThemeModule m = INSTANCE;
        if (m == null || !m.isEnabled() || !id.getPath().startsWith("textures/gui/container/")) {
            return false;
        }
        Minecraft mc = Minecraft.getInstance();
        boolean image = m.useImage.get() && m.ensureImage();
        if (image && mc.screen instanceof ContainerScreenAccessor acc) {
            int px = acc.chromavisuals$leftPos();
            int py = acc.chromavisuals$topPos();
            int pw = Math.max(1, acc.chromavisuals$imageWidth());
            int ph = Math.max(1, acc.chromavisuals$imageHeight());
            // часть фото под всё окно (по пропорциям окна), сдвинутая по Focus и приближённая Zoom
            float aspect = pw / (float) ph;
            float cw = Math.min(m.imgW, m.imgH * aspect);
            float ch = cw / aspect;
            float z = Math.max(1f, m.zoom.get());
            cw /= z;
            ch /= z;
            float cu = (m.imgW - cw) * m.focusX.get() / 100f;
            float cv = (m.imgH - ch) * m.focusY.get() / 100f;
            // кусок фото ровно под этот blit (сундук рисуется двумя частями)
            float sx = cw / pw;
            float sy = ch / ph;
            float bu = cu + (x - px) * sx;
            float bv = cv + (y - py) * sy;
            g.blit(RenderPipelines.GUI_TEXTURED, TEXTURE_ID, x, y, bu, bv, w, h, Math.round(w * sx), Math.round(h * sy),
                    m.imgW, m.imgH, 0xFFFFFFFF);
        }
        int color = m.windowColor(image);
        g.blit(pipeline, id, x, y, u, v, w, h, w, h, texW, texH, color);
        return true;
    }

    private int windowColor(boolean image) {
        float s = this.tintStrength.get() / 100f;
        int tc = this.tint.argb();
        int r = Math.round(255 + (((tc >> 16) & 0xFF) - 255) * s);
        int gg = Math.round(255 + (((tc >> 8) & 0xFF) - 255) * s);
        int b = Math.round(255 + ((tc & 0xFF) - 255) * s);
        int a = image ? Math.round(255 * this.windowOpacity.get() / 100f) : 255;
        return (a << 24) | (r << 16) | (gg << 8) | b;
    }
}
