package net.developer.chromavisuals.module.world;

import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.developer.chromavisuals.client.ModFont;
import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ModeSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.waypoint.Waypoint;
import net.developer.chromavisuals.waypoint.WaypointManager;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3fc;

import java.util.List;

/**
 * Отрисовка waypoint'ов. Мировой рендер Minecraft не используется: позиции
 * проецируются на экран вручную по положению/повороту камеры игрока и
 * FOV, а всё рисуется в HUD. Поэтому:
 * - луч - широкая полупрозрачная колонна, ширина которой зависит от дистанции
 *   (а не 1-пиксельная линия);
 * - над точкой подписаны название и дистанция;
 * - точки вне экрана показываются стрелками у края экрана;
 * - верхняя плашка показывает выбранную (или ближайшую) точку.
 */
public class WaypointModule extends Module {

    private static final String[] TOP_MODES = {"Selected", "Nearest", "Off"};
    private static final String[] EDGE_MODES = {"Selected only", "All", "Off"};

    // Стрелка в зависимости от направления относительно взгляда (0 = прямо, по часовой)
    private static final String[] ARROWS_REL = {"\u2191", "\u2197", "\u2192", "\u2198", "\u2193", "\u2199", "\u2190", "\u2196"};
    // Стрелка по направлению на экране (угол 0 = вправо, по часовой, Y вниз)
    private static final String[] ARROWS_SCREEN = {"\u2192", "\u2198", "\u2193", "\u2199", "\u2190", "\u2196", "\u2191", "\u2197"};

    public final BooleanSetting showBeam = register(new BooleanSetting("Beam", "Vertical glowing column above the point", true));
    public final NumberSetting beamWidth = register(new NumberSetting("Beam Width", "Beam width in blocks", 0.1f, 2.0f, 0.05f, 0.5f, " bl."));
    public final BooleanSetting showLabel = register(new BooleanSetting("Name Label", "Name label above the point", true));
    public final BooleanSetting showDistance = register(new BooleanSetting("Distance", "Distance to the point", true));
    public final ModeSetting topBar = register(new ModeSetting("Top Bar", "Which point to show at the top of the screen", TOP_MODES, 0));
    public final ModeSetting edgeArrows = register(new ModeSetting("Edge Arrows", "For which points to draw edge-of-screen arrows", EDGE_MODES, 0));
    public final NumberSetting maxRenderDistance = register(new NumberSetting("Render Distance", "Points farther than this are not drawn (0 means no limit)", 0, 5000, 50, 0, " bl."));

    public WaypointModule() {
        super("Waypoints", "Waypoints with beams", Category.WORLD, false);
    }

    @Override
    public void renderHud(GuiGraphicsExtractor g, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();

        if (mc.player == null || mc.level == null || mc.options.hideGui || !ModConfig.hudEnabled) {
            return;
        }

        List<Waypoint> all = WaypointManager.all();
        if (all.isEmpty()) {
            return;
        }

        Camera camera = mc.gameRenderer.getMainCamera();

        if (!camera.isInitialized()) {
            return;
        }

        String dim = mc.level.dimension().identifier().toString();
        float partial = deltaTracker.getGameTimeDeltaPartialTick(false);

        // Расстояния считаем от глаз игрока, а проекцию - от реальной камеры
        // (третье лицо, Free Look, зум и эффекты FOV учитываются автоматически).
        Vec3 eye = mc.player.getEyePosition(partial);
        Vec3 camPos = camera.position();

        Vector3fc fwd = camera.forwardVector();
        Vector3fc up = camera.upVector();
        Vector3fc left = camera.leftVector();

        double fx = fwd.x();
        double fy = fwd.y();
        double fz = fwd.z();
        double ux = up.x();
        double uy = up.y();
        double uz = up.z();
        double rx = -left.x();
        double ry = -left.y();
        double rz = -left.z();

        int screenW = mc.getWindow().getGuiScaledWidth();
        int screenH = mc.getWindow().getGuiScaledHeight();
        double fov = camera.getFov() > 1.0f ? camera.getFov() : mc.options.fov().get();
        double focal = (screenH / 2.0) / Math.tan(Math.toRadians(fov) / 2.0);

        Waypoint tracked = WaypointManager.tracked();
        float maxDist = this.maxRenderDistance.get();
        Font font = mc.font;

        for (Waypoint wp : all) {
            if (!wp.enabled || !dim.equals(wp.dimension)) {
                continue;
            }

            double dx = wp.x - eye.x;
            double dy = wp.y - eye.y;
            double dz = wp.z - eye.z;
            double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);

            if (maxDist > 0 && dist > maxDist && wp != tracked) {
                continue;
            }

            // Вектор от камеры до точки раскладываем по базису камеры
            double vx = wp.x - camPos.x;
            double vy = wp.y - camPos.y;
            double vz = wp.z - camPos.z;
            double cx = vx * rx + vy * ry + vz * rz;
            double cy = vx * ux + vy * uy + vz * uz;
            double cz = vx * fx + vy * fy + vz * fz;

            boolean inFront = cz > 0.05;
            int sx = 0;
            int sy = 0;
            boolean onScreen = false;

            if (inFront) {
                sx = (int) Math.round(screenW / 2.0 + cx / cz * focal);
                sy = (int) Math.round(screenH / 2.0 - cy / cz * focal);
                onScreen = sx >= 0 && sx <= screenW && sy >= 0 && sy <= screenH;
            }

            if (inFront && this.showBeam.get()) {
                this.drawBeam(g, wp, sx, sy, cz, focal, screenH);
            }

            if (onScreen) {
                this.drawMarker(g, font, wp, sx, sy, dist, wp == tracked);
            } else {
                int mode = this.edgeArrows.index();

                if (mode == 1 || (mode == 0 && wp == tracked)) {
                    this.drawEdgeArrow(g, font, wp, cx, cy, dist, screenW, screenH, wp == tracked);
                }
            }
        }

        this.drawTopBar(g, mc, camera, all, dim, eye, tracked, screenW);
    }

    private void drawBeam(GuiGraphicsExtractor g, Waypoint wp, int sx, int sy, double cz, double focal, int screenH) {
        double scale = focal / Math.max(cz, 1.0);
        int width = Math.max(1, Math.min(8, (int) Math.round(this.beamWidth.get() * scale)));
        int len = Math.max(8, Math.min(64, (int) Math.round(10.0 * scale)));
        int top = sy - len;
        int rgb = wp.argb() & 0x00FFFFFF;
        int glow = Math.max(2, width / 2 + 1);

        // Внешнее свечение
        g.fill(sx - width - glow, top, sx + width + glow, sy, (0x28 << 24) | rgb);
        // Тело луча
        g.fill(sx - width, top, sx + width, sy, (0x70 << 24) | rgb);
        // Ядро
        int core = Math.max(1, width / 2);
        g.fill(sx - core, top, sx + core, sy, (0xC0 << 24) | rgb);

        // Колпачок в точке метки
        g.fill(sx - 2, sy - 2, sx + 3, sy + 3, wp.argb());
    }

    private void drawMarker(GuiGraphicsExtractor g, Font font, Waypoint wp, int sx, int sy, double dist, boolean tracked) {
        int color = wp.argb();

        // Тёмная обводка + цветной ромб
        for (int i = -5; i <= 5; i++) {
            int half = 5 - Math.abs(i);
            g.fill(sx - half, sy + i, sx + half + 1, sy + i + 1, 0xCC000000);
        }
        for (int i = -4; i <= 4; i++) {
            int half = 4 - Math.abs(i);
            g.fill(sx - half, sy + i, sx + half + 1, sy + i + 1, color);
        }

        if (this.showLabel.get()) {
            String name = (tracked ? "\u2605 " : "") + wp.name;
            int w = ModFont.widthLiteral(font, name);
            g.fill(sx - w / 2 - 2, sy - 20, sx + w / 2 + 2, sy - 9, 0x80000000);
            ModFont.drawLiteral(g, font, name, sx - w / 2, sy - 18, color, true);
        }

        if (this.showDistance.get()) {
            String text = Math.round(dist) + " m";
            int w = ModFont.width(font, text);
            ModFont.draw(g, font, text, sx - w / 2, sy + 8, 0xFFE8E8F4, true);
        }
    }

    private void drawEdgeArrow(GuiGraphicsExtractor g, Font font, Waypoint wp, double cx, double cy, double dist,
                               int screenW, int screenH, boolean tracked) {
        double dirX = cx;
        double dirY = -cy;
        double len = Math.hypot(dirX, dirY);

        if (len < 1.0e-4) {
            dirX = 0.0;
            dirY = 1.0;
            len = 1.0;
        }

        dirX /= len;
        dirY /= len;

        int margin = 16;
        double kx = Math.abs(dirX) > 1.0e-4 ? (screenW / 2.0 - margin) / Math.abs(dirX) : Double.MAX_VALUE;
        double ky = Math.abs(dirY) > 1.0e-4 ? (screenH / 2.0 - margin) / Math.abs(dirY) : Double.MAX_VALUE;
        double k = Math.min(kx, ky);

        int px = (int) Math.round(screenW / 2.0 + dirX * k);
        int py = (int) Math.round(screenH / 2.0 + dirY * k);

        double angle = Math.atan2(dirY, dirX);
        int index = ((int) Math.round(angle / (Math.PI / 4.0))) & 7;

        int color = wp.argb();

        g.fill(px - 8, py - 8, px + 8, py + 8, 0xA0101018);
        g.fill(px - 8, py - 8, px + 8, py - 7, color);
        g.fill(px - 8, py + 7, px + 8, py + 8, color);
        g.fill(px - 8, py - 7, px - 7, py + 7, color);
        g.fill(px + 7, py - 7, px + 8, py + 7, color);

        String arrow = ARROWS_SCREEN[index];
        ModFont.draw(g, font, arrow, px - ModFont.width(font, arrow) / 2, py - 4, color, true);

        String label = (tracked ? "\u2605 " : "") + wp.name + " " + Math.round(dist) + " m";
        int w = ModFont.widthLiteral(font, label);
        int lx = Math.max(2, Math.min(screenW - w - 2, px - w / 2));
        int ly = py + (py < screenH / 2 ? 11 : -19);
        ModFont.drawLiteral(g, font, label, lx, ly, 0xFFE8E8F4, true);
    }

    private void drawTopBar(GuiGraphicsExtractor g, Minecraft mc, Camera camera, List<Waypoint> all, String dim, Vec3 eye,
                            Waypoint tracked, int screenW) {
        int mode = this.topBar.index();
        Waypoint target = null;

        if (mode == 0) {
            target = tracked;
        } else if (mode == 1) {
            double best = Double.MAX_VALUE;

            for (Waypoint wp : all) {
                if (!wp.enabled || !dim.equals(wp.dimension)) {
                    continue;
                }

                double dx = wp.x - eye.x;
                double dy = wp.y - eye.y;
                double dz = wp.z - eye.z;
                double d = dx * dx + dy * dy + dz * dz;

                if (d < best) {
                    best = d;
                    target = wp;
                }
            }
        }

        if (target == null) {
            return;
        }

        String text;

        if (!dim.equals(target.dimension)) {
            text = "\u2605 " + target.name + " - other dimension";
        } else {
            double dx = target.x - eye.x;
            double dy = target.y - eye.y;
            double dz = target.z - eye.z;
            double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);

            double needed = Math.toDegrees(Math.atan2(-dx, dz));
            double relative = ((needed - camera.yRot()) % 360.0 + 360.0) % 360.0;
            String arrow = ARROWS_REL[((int) Math.round(relative / 45.0)) & 7];

            text = arrow + " " + target.name;

            if (this.showDistance.get()) {
                text += " - " + Math.round(dist) + " m";
            }
        }

        Font font = mc.font;
        int w = ModFont.width(font, text);
        int x = screenW / 2 - w / 2;

        net.developer.chromavisuals.client.HudStyle.panel(g, x - 14, 5, w + 22, 15, 1f);
        UiTheme.rrect(g, x - 9, 10, 5, 5, 2, target.argb());
        ModFont.draw(g, font, text, x, 9, target.argb(), net.developer.chromavisuals.client.HudStyle.style() != 0);
    }
}
