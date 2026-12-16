package net.developer.chromavisuals.module.world;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ColorSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.client.render.WorldDraw;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

/** Границы чанков вокруг игрока, удобно для ферм и стройки. */
public class ChunkBordersModule extends Module {

    private final ColorSetting color = register(new ColorSetting("Color", "Color of the current chunk", 255, 211, 74, 255));
    private final BooleanSetting neighbours = register(new BooleanSetting("Neighbours", "Also show the corners of nearby chunks", true));
    private final BooleanSetting grid = register(new BooleanSetting("Grid", "Grid on the walls of the current chunk", true));

    public ChunkBordersModule() {
        super("Chunk Borders", "Shows chunk borders around you, like F3+G but nicer", Category.WORLD, false);
        WorldDraw.add(this::render);
    }

    private void render(WorldDraw.Frame f) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (!this.isEnabled() || p == null || mc.level == null) {
            return;
        }
        VertexConsumer lines = f.lines();
        int cx = p.getBlockX() >> 4 << 4;
        int cz = p.getBlockZ() >> 4 << 4;
        float yMin = (float) (Math.max(mc.level.getMinY(), p.getY() - 48) - f.cam.y);
        float yMax = (float) (Math.min(mc.level.getMaxY() + 1, p.getY() + 48) - f.cam.y);
        int main = this.color.argb();

        if (this.neighbours.get()) {
            int side = 0x90FF5A5A;
            for (int dx = -16; dx <= 32; dx += 16) {
                for (int dz = -16; dz <= 32; dz += 16) {
                    boolean own = (dx == 0 || dx == 16) && (dz == 0 || dz == 16);
                    if (!own) {
                        this.vertical(f, lines, cx + dx, cz + dz, yMin, yMax, side, 1.5f);
                    }
                }
            }
        }
        for (int dx = 0; dx <= 16; dx += 16) {
            for (int dz = 0; dz <= 16; dz += 16) {
                this.vertical(f, lines, cx + dx, cz + dz, yMin, yMax, main, 3f);
            }
        }
        if (!this.grid.get()) {
            return;
        }
        int faint = WorldDraw.withAlpha(main, 90);
        // вертикальные линии на стенах через каждые 4 блока
        for (int i = 4; i < 16; i += 4) {
            this.vertical(f, lines, cx + i, cz, yMin, yMax, faint, 1f);
            this.vertical(f, lines, cx + i, cz + 16, yMin, yMax, faint, 1f);
            this.vertical(f, lines, cx, cz + i, yMin, yMax, faint, 1f);
            this.vertical(f, lines, cx + 16, cz + i, yMin, yMax, faint, 1f);
        }
        // горизонтальные кольца через каждые 4 блока по высоте
        int y0 = ((int) Math.floor(f.cam.y + yMin) + 3) & ~3;
        for (int y = y0; y <= f.cam.y + yMax; y += 4) {
            float ry = (float) (y - f.cam.y);
            float x1 = (float) (cx - f.cam.x);
            float x2 = (float) (cx + 16 - f.cam.x);
            float z1 = (float) (cz - f.cam.z);
            float z2 = (float) (cz + 16 - f.cam.z);
            int col = y % 16 == 0 ? WorldDraw.withAlpha(main, 170) : faint;
            WorldDraw.line(lines, f.pose, x1, ry, z1, x2, ry, z1, col, 1f);
            WorldDraw.line(lines, f.pose, x2, ry, z1, x2, ry, z2, col, 1f);
            WorldDraw.line(lines, f.pose, x2, ry, z2, x1, ry, z2, col, 1f);
            WorldDraw.line(lines, f.pose, x1, ry, z2, x1, ry, z1, col, 1f);
        }
    }

    private void vertical(WorldDraw.Frame f, VertexConsumer lines, int x, int z, float y1, float y2, int argb, float width) {
        float rx = (float) (x - f.cam.x);
        float rz = (float) (z - f.cam.z);
        WorldDraw.line(lines, f.pose, rx, y1, rz, rx, y2, rz, argb, width);
    }
}
