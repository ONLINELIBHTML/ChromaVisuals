package net.developer.chromavisuals.module.build;

import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.Locale;
import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ColorSetting;
import net.developer.chromavisuals.api.module.KeybindSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.client.ActionKey;
import net.developer.chromavisuals.client.HudStyle;
import net.developer.chromavisuals.client.ModFont;
import net.developer.chromavisuals.client.WorldProjector;
import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.developer.chromavisuals.client.render.WorldDraw;
import net.developer.chromavisuals.client.render.WorldDraw.Frame;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.HitResult.Type;

public class RulerModule extends Module {
    private final KeybindSetting pointKey = register(new KeybindSetting("Point Key", 66));
    private final ColorSetting color = register(new ColorSetting("Color", "Color of the measuring box", 255, 200, 60, 255));
    private BlockPos a;
    private BlockPos b;
    private Object world;
    private final double[] proj = new double[3];

    public RulerModule() {
        super("Ruler", "Measure between two blocks", Category.BUILD, false);
        WorldDraw.add(this::render);
    }

    @Override
    protected void onDisable() {
        this.clearPoints();
        this.world = null;
    }

    private void clearPoints() {
        this.a = null;
        this.b = null;
    }

    private BlockPos looked() {
        HitResult hit = Minecraft.getInstance().hitResult;
        return hit instanceof BlockHitResult bh && hit.getType() == Type.BLOCK ? bh.getBlockPos() : null;
    }

    @Override
    public void onTick() {
        Minecraft mc = Minecraft.getInstance();
        if (this.world != mc.level) {
            this.world = mc.level;
            clearPoints();
        }
        if (mc.level == null || mc.player == null) return;
        if (ActionKey.pressed(this.pointKey)) {
            BlockPos pos = this.looked();
            if (pos != null) {
                if (this.a != null && this.b == null) {
                    this.b = pos;
                } else {
                    this.a = pos;
                    this.b = null;
                }
            }
        }
    }

    private BlockPos end() {
        return this.b != null ? this.b : this.looked();
    }

    private void render(Frame f) {
        if (this.isEnabled() && this.a != null && this.world == Minecraft.getInstance().level) {
            BlockPos e = this.end();
            if (e == null) {
                e = this.a;
            }

            AABB box = new AABB(
                Math.min(this.a.getX(), e.getX()),
                Math.min(this.a.getY(), e.getY()),
                Math.min(this.a.getZ(), e.getZ()),
                Math.max(this.a.getX(), e.getX()) + 1,
                Math.max(this.a.getY(), e.getY()) + 1,
                Math.max(this.a.getZ(), e.getZ()) + 1
            );
            int col = this.color.argb();
            VertexConsumer lines = f.lines();
            WorldDraw.boxEdges(lines, f.pose, WorldDraw.rel(box.inflate(0.003), f.cam), WorldDraw.withAlpha(col, this.b != null ? 255 : 150), 3.0F);
            WorldDraw.boxEdges(lines, f.pose, WorldDraw.rel(new AABB(this.a).inflate(0.01), f.cam), -12724596, 2.5F);
            WorldDraw.boxEdges(lines, f.pose, WorldDraw.rel(new AABB(e).inflate(0.01), f.cam), -1750963, 2.5F);
            WorldDraw.boxFaces(f.quads(), f.pose, WorldDraw.rel(box.inflate(0.002), f.cam), WorldDraw.withAlpha(col, 22));
        }
    }

    @Override
    public void renderHud(GuiGraphicsExtractor g, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        if (this.a != null && this.world == mc.level && !mc.options.hideGui && ModConfig.hudEnabled && WorldProjector.begin(mc)) {
            BlockPos e = this.end();
            if (e == null) {
                e = this.a;
            }

            int dx = Math.abs(e.getX() - this.a.getX()) + 1;
            int dy = Math.abs(e.getY() - this.a.getY()) + 1;
            int dz = Math.abs(e.getZ() - this.a.getZ()) + 1;
            long volume = (long)dx * dy * dz;
            double dist = Math.sqrt(this.a.distSqr(e));
            String line1 = dx + " × " + dy + " × " + dz;
            String line2 = volume + " bl.  ·  " + String.format(Locale.ROOT, "%.1f", dist) + " m";
            double cx = (this.a.getX() + e.getX()) / 2.0 + 0.5;
            double cy = Math.max(this.a.getY(), e.getY()) + 1.4;
            double cz = (this.a.getZ() + e.getZ()) / 2.0 + 0.5;
            if (WorldProjector.project(cx, cy, cz, this.proj)) {
                Font font = mc.font;
                int w = Math.max(ModFont.widthBold(font, line1), ModFont.width(font, line2)) + 14;
                int h = 9 * 2 + 9;
                int x = (int)this.proj[0] - w / 2;
                int y = (int)this.proj[1] - h;
                HudStyle.island(g, x, y, w, h, 1.0F);
                ModFont.drawBold(g, font, line1, x + 7, y + 4, this.color.argb(), false);
                ModFont.draw(g, font, line2, x + 7, y + 5 + 9, UiTheme.TEXT_DIM, false);
            }
        }
    }
}
