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

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Вид инвентаря и сундуков: цвет текстуры и своя картинка на фоне.
 * Картинку кладут в папку config/chromavisuals/backgrounds (png или jpg),
 * а Focus X / Focus Y / Image Zoom выбирают, какая часть фото видна.
 * PNG/JPEG читаются в фоне с субсэмплингом; в GPU попадает не более 512px.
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

    private final InventoryPhotoLoader loader = new InventoryPhotoLoader();
    private final Path imageFolder = folderPath();
    private DynamicTexture texture;
    private long textureGeneration = -1;
    private int imgW;
    private int imgH;
    private String error;

    public InventoryThemeModule() {
        super("Inventory Theme", "Inventory color and your own picture as background", Category.VISUALS, false);
        INSTANCE = this;
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register(
                (handler, mc) -> clearSelection());
    }

    private static Path folderPath() {
        return FabricLoader.getInstance().getConfigDir().resolve("chromavisuals").resolve("backgrounds");
    }

    public static Path folder() {
        Path dir = folderPath();
        try {
            Files.createDirectories(dir);
        } catch (Exception ignored) {
            // Explicit folder access; the render path never calls this method.
        }
        return dir;
    }

    @Override
    protected void onEnable() {
        this.loader.prepare(this.imageFolder);
        this.syncSelection();
    }

    @Override
    protected void onDisable() {
        this.clearSelection();
    }

    @Override
    public void onTick() {
        if (this.syncSelection()) Minecraft.getInstance().execute(this::releaseStaleTexture);
    }

    @Override
    public void onClientStopping() {
        this.loader.close();
        // CLIENT_STOPPING is fired on the client thread before texture-manager teardown.
        this.releaseStaleTexture();
    }

    private void clearSelection() {
        this.loader.select("");
        this.error = null;
        Minecraft.getInstance().execute(this::releaseStaleTexture);
    }

    /** Selecting by name is cheap; every filesystem operation belongs to the worker. */
    private boolean syncSelection() {
        boolean changed = this.loader.select(this.isEnabled() && this.useImage.get() ? this.file.get().trim() : "");
        if (changed) this.error = null;
        return changed;
    }

    private void releaseStaleTexture() {
        if (this.texture != null && this.textureGeneration != this.loader.generation()) this.releaseTexture();
    }

    /** Texture-manager operations only on the Minecraft render/client thread. */
    private void releaseTexture() {
        DynamicTexture old = this.texture;
        this.texture = null;
        this.textureGeneration = -1;
        this.imgW = 0;
        this.imgH = 0;
        if (old != null) {
            try {
                Minecraft.getInstance().getTextureManager().release(TEXTURE_ID);
            } catch (RuntimeException e) {
                try { old.close(); } catch (RuntimeException ignored) {}
            }
        }
    }

    /**
     * Called from the container render hook. Consumes a small heap-only result,
     * creates the native/GPU texture here and never waits for the image worker.
     */
    private boolean ensureImage() {
        this.syncSelection();
        this.releaseStaleTexture();
        if (!this.useImage.get() || !this.isEnabled() || this.file.get().trim().isEmpty()) return false;
        InventoryPhotoLoader.Result result = this.loader.take();
        if (result != null && result.generation() == this.loader.generation()) {
            if (result.state() == InventoryPhotoLoader.State.READY) {
                this.install(result);
            } else if (result.state() == InventoryPhotoLoader.State.ERROR) {
                this.releaseTexture();
                this.error = result.error();
            }
            // UNCHANGED also preserves a previous error; the same bad file is not decoded again.
        }
        this.loader.request(this.imageFolder);
        return this.texture != null && this.textureGeneration == this.loader.generation();
    }

    private void install(InventoryPhotoLoader.Result result) {
        this.releaseTexture();
        NativeImage nativeImage = null;
        DynamicTexture candidate = null;
        try {
            nativeImage = new NativeImage(result.width(), result.height(), false);
            int[] pixels = result.pixels();
            for (int y = 0; y < result.height(); y++) {
                for (int x = 0; x < result.width(); x++) {
                    nativeImage.setPixel(x, y, pixels[y * result.width() + x] | 0xFF000000);
                }
            }
            candidate = new DynamicTexture(() -> "chromavisuals inventory background", nativeImage);
            nativeImage = null; // DynamicTexture owns it now.
            Minecraft.getInstance().getTextureManager().register(TEXTURE_ID, candidate);
            this.texture = candidate;
            candidate = null;
            this.textureGeneration = result.generation();
            this.imgW = result.width();
            this.imgH = result.height();
            this.error = null;
        } catch (RuntimeException | OutOfMemoryError e) {
            this.error = "Could not upload inventory image";
        } finally {
            if (candidate != null) {
                try { candidate.close(); } catch (RuntimeException ignored) {}
            }
            if (nativeImage != null) {
                try { nativeImage.close(); } catch (RuntimeException ignored) {}
            }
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
        if (!(mc.screen instanceof ContainerScreenAccessor acc)) return false;
        int px = acc.chromavisuals$leftPos();
        int py = acc.chromavisuals$topPos();
        int pw = Math.max(1, acc.chromavisuals$imageWidth());
        int ph = Math.max(1, acc.chromavisuals$imageHeight());
        // The main window (including split chest halves) is wide. Small progress arrows,
        // slot widgets and tabs use the same texture id but must not repaint the photograph.
        boolean background = w >= Math.max(1, pw * 3 / 4) && h >= 20 && x >= px && y >= py
                && (long)x + w <= (long)px + pw && (long)y + h <= (long)py + ph;
        if (!background) return false;
        boolean image = m.useImage.get() && m.ensureImage();
        if (image) {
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
                bu = Math.clamp(bu, 0f, m.imgW - 1f);
                bv = Math.clamp(bv, 0f, m.imgH - 1f);
                int bw = Math.max(1, Math.min(Math.round(m.imgW - bu), Math.round(w * sx)));
                int bh = Math.max(1, Math.min(Math.round(m.imgH - bv), Math.round(h * sy)));
                g.blit(RenderPipelines.GUI_TEXTURED, TEXTURE_ID, x, y, bu, bv, w, h, bw, bh, m.imgW, m.imgH, 0xFFFFFFFF);
        } else if (m.syncSelection()) {
            m.releaseStaleTexture();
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
