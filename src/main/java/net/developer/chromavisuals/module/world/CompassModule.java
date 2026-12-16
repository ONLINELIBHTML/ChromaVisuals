package net.developer.chromavisuals.module.world;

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
import net.minecraft.client.player.LocalPlayer;

/** Горизонтальный компас как в современных играх: стороны света, градусы и ваши точки маршрута. */
public class CompassModule extends Module implements HudDraggable {

    private static final String[] NAMES = {"S", "SW", "W", "NW", "N", "NE", "E", "SE"};

    private final NumberSetting x = register(new NumberSetting("X", "Horizontal position (-1 = centered)", -1, 4000, 1, -1, " px"));
    private final NumberSetting y = register(new NumberSetting("Y", "Vertical position (-1 = above the hotbar)", -1, 4000, 1, -1, " px"));
    private final NumberSetting width = register(new NumberSetting("Width", "Width of the strip", 100, 400, 10, 200, " px"));
    private final NumberSetting fov = register(new NumberSetting("View Angle", "How many degrees the strip shows", 60, 240, 10, 150, "°"));
    private final BooleanSetting degrees = register(new BooleanSetting("Degrees", "Show the exact heading in degrees", true));
    private final BooleanSetting waypoints = register(new BooleanSetting("Waypoints", "Show your waypoints on the strip", true));

    public CompassModule() {
        super("Compass", "A horizontal compass strip with directions and waypoints", Category.WORLD, false);
        this.x.setVisible(false);
        this.y.setVisible(false);
    }

    private int left() {
        int w = Math.round(this.width.get());
        int px = Math.round(this.x.get());
        return px < 0 ? (Minecraft.getInstance().getWindow().getGuiScaledWidth() - w) / 2 : px;
    }

    private int top() {
        int py = Math.round(this.y.get());
        return py < 0 ? Minecraft.getInstance().getWindow().getGuiScaledHeight() - 100 : py;
    }

    @Override
    public void renderHud(GuiGraphicsExtractor g, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || mc.options.hideGui || !ModConfig.hudEnabled) {
            return;
        }
        int w = Math.round(this.width.get());
        int h = 16;
        int px = this.left();
        int py = this.top();
        HudStyle.panel(g, px, py, w, h, 1f);

        // Курс: 0 = юг, как у yaw в игре
        float yaw = net.minecraft.util.Mth.wrapDegrees(p.getViewYRot(deltaTracker.getGameTimeDeltaPartialTick(false)));
        float view = this.fov.get();
        float pxPerDeg = w / view;
        float center = px + w / 2f;

        g.enableScissor(px + 2, py, px + w - 2, py + h);
        int start = (int) Math.floor((yaw - view / 2) / 15f) * 15;
        for (int deg = start; deg <= yaw + view / 2 + 15; deg += 15) {
            float sx = center + (deg - yaw) * pxPerDeg;
            float edge = Math.abs(sx - center) / (w / 2f);
            float alpha = Math.max(0f, 1f - edge * edge);
            int norm = Math.floorMod(deg, 360);
            if (norm % 45 == 0) {
                String name = NAMES[norm / 45];
                boolean main = name.length() == 1;
                int color = name.equals("N") ? 0xFFE5484D : 0xFFF4F5FA;
                int tw = main ? ModFont.widthBold(mc.font, name) : ModFont.width(mc.font, name);
                if (main) {
                    ModFont.drawBold(g, mc.font, name, Math.round(sx - tw / 2f), py + 4, UiTheme.withAlpha(color, alpha), false);
                } else {
                    ModFont.draw(g, mc.font, name, Math.round(sx - tw / 2f), py + 4, UiTheme.withAlpha(0xFFAEB3C7, alpha), false);
                }
            } else {
                UiTheme.fill(g, Math.round(sx), py + 6, Math.round(sx) + 1, py + 10, UiTheme.withAlpha(0xFF8A8FA3, alpha));
            }
        }

        if (this.waypoints.get() && mc.level != null) {
            String dim = mc.level.dimension().identifier().toString();
            for (Waypoint wp : WaypointManager.all()) {
                if (!wp.enabled || !dim.equals(wp.dimension)) {
                    continue;
                }
                double dx = wp.x - p.getX();
                double dz = wp.z - p.getZ();
                float bearing = (float) Math.toDegrees(Math.atan2(-dx, dz));
                float diff = net.minecraft.util.Mth.wrapDegrees(bearing - yaw);
                if (Math.abs(diff) > view / 2) {
                    continue;
                }
                int sx = Math.round(center + diff * pxPerDeg);
                int col = 0xFF000000 | (wp.colorR << 16) | (wp.colorG << 8) | wp.colorB;
                UiTheme.rrect(g, sx - 2, py + h - 5, 5, 4, 1, col);
            }
        }
        g.disableScissor();

        // Отметка курса
        UiTheme.fill(g, Math.round(center), py + 1, Math.round(center) + 1, py + 3, UiTheme.hudAccent());
        if (this.degrees.get()) {
            int heading = Math.floorMod(Math.round(yaw + 180), 360);
            String t = heading + "°";
            int tw = ModFont.width(mc.font, t);
            HudStyle.panel(g, Math.round(center - tw / 2f) - 4, py + h + 2, tw + 8, 11, 1f);
            ModFont.draw(g, mc.font, t, Math.round(center - tw / 2f), py + h + 3, 0xFFF4F5FA, false);
        }
    }

    @Override
    public String hudLabel() {
        return "Compass";
    }

    @Override
    public int hudX() {
        return this.left();
    }

    @Override
    public int hudY() {
        return this.top();
    }

    @Override
    public int hudWidth() {
        return Math.round(this.width.get());
    }

    @Override
    public int hudHeight() {
        return 16 + (this.degrees.get() ? 13 : 0);
    }

    @Override
    public void setHudPosition(int hx, int hy) {
        this.x.set(hx);
        this.y.set(hy);
    }
}
