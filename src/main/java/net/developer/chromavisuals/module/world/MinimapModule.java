package net.developer.chromavisuals.module.world;

import com.mojang.blaze3d.platform.NativeImage;
import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.HudDraggable;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.client.HudStyle;
import net.developer.chromavisuals.client.ModFont;
import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.developer.chromavisuals.waypoint.Waypoint;
import net.developer.chromavisuals.waypoint.WaypointManager;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;

/**
 * Миникарта в стиле карты из игры: цвета блоков сверху, тени по рельефу, точки маршрута.
 * Других игроков и мобов не показывает (это был бы радар, запрещённый на многих серверах).
 */
public class MinimapModule extends Module implements HudDraggable {

    private static final int RES = MinimapViewport.RES;
    /** Запас по краям текстуры: карту можно сдвигать на столько пикселей без перерисовки. */
    private static final int CROP = MinimapViewport.CROP;
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath("chromavisuals", "minimap");

    private final NumberSetting x = register(new NumberSetting("X", "Horizontal position (-1 = right edge)", -1, 4000, 1, -1, " px"));
    private final NumberSetting y = register(new NumberSetting("Y", "Vertical position", 0, 4000, 1, 140, " px"));
    private final NumberSetting size = register(new NumberSetting("Size", "Size on screen", 48, 160, 4, 84, " px"));
    private final NumberSetting zoom = register(new NumberSetting("Zoom", "Blocks per map pixel: smaller shows more detail", 0.5f, 4f, 0.25f, 1f, "x"));
    private final BooleanSetting coords = register(new BooleanSetting("Coordinates", "Show your coordinates under the map", true));
    private final BooleanSetting waypoints = register(new BooleanSetting("Waypoints", "Show your waypoints on the map", true));
    private final BooleanSetting north = register(new BooleanSetting("North Marker", "Letter N at the top edge", true));

    private DynamicTexture texture;
    private ClientLevel world;
    private final MinimapPixels pixels = new MinimapPixels(RES, RES);
    private NativeImage uploadedImage;
    private int row;
    private int centerX = Integer.MIN_VALUE;
    private int centerZ;
    private float shownZoom;

    public MinimapModule() {
        super("Minimap", "Map of the area around you", Category.WORLD, false);
        this.x.setVisible(false);
        this.y.setVisible(false);
        net.fabricmc.fabric.api.resource.v1.ResourceLoader.get(net.minecraft.server.packs.PackType.CLIENT_RESOURCES)
                .registerReloadListener(Identifier.fromNamespaceAndPath("chromavisuals", "minimap_pixels"),
                        (net.minecraft.server.packs.resources.ResourceManagerReloadListener) manager -> {
                            // Resource reloads can replace a dynamic texture or its backing image.
                            uploadedImage = null;
                            pixels.invalidate();
                        });
        // ModuleManager.tickAll is skipped on the title screen. Retire this
        // map's old ClientLevel and native texture there as well, on the client thread.
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(this::cleanupTick);
    }

    private void cleanupTick(Minecraft mc) {
        if (MinimapLifetime.detached(mc.player, mc.level, world != null || texture != null || uploadedImage != null)) {
            reset(true);
        }
    }

    @Override
    protected void onDisable() { reset(true); }

    @Override public void onClientStopping() { reset(true); }

    private void reset(boolean releaseTexture) {
        this.centerX = Integer.MIN_VALUE;
        this.row = 0;
        this.world = null;
        if (releaseTexture) {
            DynamicTexture retired = this.texture;
            this.texture = null;
            this.uploadedImage = null;
            this.pixels.invalidate();
            if (retired != null) {
                try {
                    var manager = Minecraft.getInstance().getTextureManager();
                    // A changed/reloaded registry entry belongs to the new owner.
                    if (manager.getTexture(TEXTURE) == retired) manager.release(TEXTURE);
                } catch (RuntimeException failure) {
                    // Teardown must not crash the title-screen lifecycle callback.
                    System.err.println("[ChromaVisuals] Could not release retired minimap texture: " + failure);
                }
            }
        }
    }

    @Override
    public void onTick() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        ClientLevel level = mc.level;
        if (p == null || level == null) {
            cleanupTick(mc);
            return;
        }
        // A hidden map has no consumer (including the HUD editor). Drop the sampled
        // world/center once, but keep the owned texture for reuse and normal cleanup.
        // The first visible tick takes a full fresh sample; renderHud cannot show the
        // old map in between. Do not force GPU uploads if the pixels did not change.
        if (MinimapLifetime.hudHidden(mc.options.hideGui, ModConfig.hudEnabled)) {
            if (world != null) reset(false);
            return;
        }
        if (world != level) {
            reset(false);
            world = level;
        }
        int px = p.getBlockX();
        int pz = p.getBlockZ();
        float z = this.zoom.get();
        // Сильно отошли или сменили масштаб - перерисовываем целиком, иначе обновляем по полосам
        boolean full = this.centerX == Integer.MIN_VALUE || z != this.shownZoom
                || Math.abs(px - this.centerX) > CROP * z - 1 || Math.abs(pz - this.centerZ) > CROP * z - 1;
        if (full) {
            this.centerX = px;
            this.centerZ = pz;
            this.shownZoom = z;
            for (int r = 0; r < RES; r++) {
                this.scanRow(level, p, r);
            }
            this.row = 0;
        } else {
            // Центр тот же: просто освежаем полосы (растущие посевы, новые постройки)
            for (int i = 0; i < 16; i++) {
                this.scanRow(level, p, this.row);
                this.row = (this.row + 1) % RES;
            }
        }
        this.upload(mc);
    }

    private void scanRow(ClientLevel level, LocalPlayer p, int r) {
        float z = this.shownZoom;
        boolean ceiling = level.dimensionType().hasCeiling();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int wz = this.centerZ + Math.round((r - RES / 2f) * z);
        int prevHeight = Integer.MIN_VALUE;
        for (int c = 0; c < RES; c++) {
            int wx = this.centerX + Math.round((c - RES / 2f) * z);
            if (!level.hasChunk(wx >> 4, wz >> 4)) {
                this.pixels.set(c, r, 0xFF1A1B22);
                prevHeight = Integer.MIN_VALUE;
                continue;
            }
            int top;
            if (ceiling) {
                top = Math.min(p.getBlockY() + 2, level.getMaxY());
                pos.set(wx, top, wz);
                while (top > level.getMinY() && !level.getBlockState(pos).isAir()) {
                    pos.setY(--top);
                }
            } else {
                top = level.getHeight(Heightmap.Types.WORLD_SURFACE, wx, wz);
            }
            int yy = top - 1;
            BlockState state = null;
            MapColor color = MapColor.NONE;
            while (yy > level.getMinY()) {
                pos.set(wx, yy, wz);
                state = level.getBlockState(pos);
                color = state.getMapColor(level, pos);
                if (color != MapColor.NONE) {
                    break;
                }
                yy--;
            }
            int rgb = color == MapColor.NONE ? 0x101014 : color.col;
            // Вода темнее на глубине
            if (state != null && !state.getFluidState().isEmpty()) {
                int depth = 0;
                pos.set(wx, yy - 1, wz);
                while (depth < 10 && !level.getBlockState(pos).getFluidState().isEmpty()) {
                    depth++;
                    pos.setY(yy - 1 - depth);
                }
                rgb = shade(rgb, 1.05f - depth * 0.05f);
            } else if (prevHeight != Integer.MIN_VALUE) {
                // Тень по склону, как на картах: выше соседа - светлее
                int d = yy - prevHeight;
                rgb = shade(rgb, d > 0 ? 1.12f : d < 0 ? 0.82f : 1f);
            }
            prevHeight = yy;
            this.pixels.set(c, r, 0xFF000000 | rgb);
        }
    }

    private static int shade(int rgb, float k) {
        int r = Math.min(255, Math.round(((rgb >> 16) & 0xFF) * k));
        int g = Math.min(255, Math.round(((rgb >> 8) & 0xFF) * k));
        int b = Math.min(255, Math.round((rgb & 0xFF) * k));
        return (r << 16) | (g << 8) | b;
    }

    private void upload(Minecraft mc) {
        var manager = mc.getTextureManager();
        if (this.texture != null && manager.getTexture(TEXTURE) != this.texture) {
            this.texture = null; // manager no longer owns this image
            this.uploadedImage = null;
        }
        if (this.texture == null) {
            this.pixels.invalidate();
            DynamicTexture created = new DynamicTexture(() -> "chromavisuals minimap", RES, RES, false);
            manager.register(TEXTURE, created);
            this.texture = created;
        }
        NativeImage img = this.texture.getPixels();
        if (img == null) {
            // A closed/replaced backing image must not leave the dirty state satisfied.
            if (manager.getTexture(TEXTURE) == this.texture) manager.release(TEXTURE);
            this.texture = null;
            this.uploadedImage = null;
            this.pixels.invalidate();
            return;
        }
        if (img != this.uploadedImage) {
            this.pixels.invalidate();
            this.uploadedImage = img;
        }
        // Exactly the same scan results as before. Unchanged pixels no longer cross
        // the NativeImage boundary, and no GPU upload is submitted on a clean tick.
        if (this.pixels.pending()) this.pixels.flush(img::setPixel, this.texture::upload);
    }

    @Override
    public void renderHud(GuiGraphicsExtractor g, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null || this.world != mc.level || this.centerX == Integer.MIN_VALUE
                || MinimapLifetime.hudHidden(mc.options.hideGui, ModConfig.hudEnabled) || this.texture == null) {
            return;
        }
        int s = Math.round(this.size.get());
        int px = this.left();
        int py = Math.round(this.y.get());
        HudStyle.panel(g, px - 3, py - 3, s + 6, s + 6 + (this.coords.get() ? 12 : 0), 1f);

        // Keep the on-screen square fixed. Move the source window across the already
        // scanned guard pixels instead of sliding a cropped quad out of its scissor.
        float z = this.shownZoom;
        float u = MinimapViewport.sourceStart(p.getX(), this.centerX, z);
        float v = MinimapViewport.sourceStart(p.getZ(), this.centerZ, z);
        g.enableScissor(px, py, px + s, py + s);
        g.blit(RenderPipelines.GUI_TEXTURED, TEXTURE, px, py, u, v, s, s,
                MinimapViewport.SPAN, MinimapViewport.SPAN, RES, RES, 0xFFFFFFFF);
        g.disableScissor();
        UiTheme.rrectBorder(g, px, py, s, s, 3, 0x40FFFFFF);

        float cx = px + s / 2f;
        float cy = py + s / 2f;
        float scale = (float) s / (MinimapViewport.SPAN * z); // пикселей экрана на блок

        if (this.waypoints.get()) {
            String dim = mc.level.dimension().identifier().toString();
            for (Waypoint w : WaypointManager.all()) {
                if (!w.enabled || !dim.equals(w.dimension)) {
                    continue;
                }
                float wx = (float) (cx + (w.x - p.getX()) * scale);
                float wy = (float) (cy + (w.z - p.getZ()) * scale);
                wx = Math.max(px + 2, Math.min(px + s - 2, wx));
                wy = Math.max(py + 2, Math.min(py + s - 2, wy));
                int col = 0xFF000000 | (w.colorR << 16) | (w.colorG << 8) | w.colorB;
                UiTheme.rrect(g, Math.round(wx) - 2, Math.round(wy) - 2, 5, 5, 2, 0xFF000000);
                UiTheme.rrect(g, Math.round(wx) - 1, Math.round(wy) - 1, 3, 3, 1, col);
            }
        }

        // Стрелка игрока
        double yaw = Math.toRadians(p.getYRot());
        float fx = (float) -Math.sin(yaw);
        float fz = (float) Math.cos(yaw);
        float rx = -fz;
        float rz = fx;
        float tipX = cx + fx * 5;
        float tipY = cy + fz * 5;
        float lx = cx - fx * 3 + rx * 3.5f;
        float ly = cy - fz * 3 + rz * 3.5f;
        float rX = cx - fx * 3 - rx * 3.5f;
        float rY = cy - fz * 3 - rz * 3.5f;
        int accent = UiTheme.hudAccent();
        UiTheme.line(g, tipX, tipY, lx, ly, 2f, accent);
        UiTheme.line(g, tipX, tipY, rX, rY, 2f, accent);
        UiTheme.line(g, lx, ly, cx - fx * 1.5f, cy - fz * 1.5f, 2f, accent);
        UiTheme.line(g, rX, rY, cx - fx * 1.5f, cy - fz * 1.5f, 2f, accent);

        if (this.north.get()) {
            ModFont.drawBold(g, mc.font, "N", Math.round(cx) - 2, py + 1, 0xFFF4F5FA, true);
        }
        if (this.coords.get()) {
            String c = net.developer.chromavisuals.module.overview.StreamerModeModule.hideCoords() ? "***, ***, ***" : p.getBlockX() + ", " + p.getBlockY() + ", " + p.getBlockZ();
            int w = ModFont.width(mc.font, c);
            ModFont.draw(g, mc.font, c, px + (s - w) / 2, py + s + 3, 0xFFF4F5FA, false);
        }
    }

    @Override
    public String hudLabel() {
        return "Minimap";
    }

    /** Левый край карты; X = -1 - прижата к правому краю экрана. */
    private int left() {
        int px = Math.round(this.x.get());
        if (px < 0) {
            return Minecraft.getInstance().getWindow().getGuiScaledWidth() - Math.round(this.size.get()) - 9;
        }
        return px;
    }

    @Override
    public int hudX() {
        return this.left() - 3;
    }

    @Override
    public int hudY() {
        return Math.round(this.y.get()) - 3;
    }

    @Override
    public int hudWidth() {
        return Math.round(this.size.get()) + 6;
    }

    @Override
    public int hudHeight() {
        return Math.round(this.size.get()) + 6 + (this.coords.get() ? 12 : 0);
    }

    @Override
    public void setHudPosition(int hx, int hy) {
        this.x.set(hx + 3);
        this.y.set(hy + 3);
    }
}
