package net.developer.chromavisuals.module.build;

import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.List;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.client.render.WorldDraw;
import net.developer.chromavisuals.client.render.WorldDraw.Frame;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.block.state.BlockState;

public class SpawnOverlayModule extends Module {
    private final NumberSetting range = register(
        new NumberSetting("Range", "How far around you to check", 4.0F, 32.0F, 1.0F, 16.0F, " bl.")
    );
    private final List<SpawnOverlayModule.Spot> spots = new ArrayList<>();
    private int ticks;
    private Object world;

    public SpawnOverlayModule() {
        super("Spawn Overlay", "Shows where mobs can spawn", Category.BUILD, false);
        WorldDraw.add(this::render);
    }

    @Override
    protected void onDisable() {
        this.spots.clear();
        this.world = null;
        this.ticks = 0;
    }

    @Override
    public void onTick() {
        Minecraft mc = Minecraft.getInstance();
        if (world != mc.level) {
            world = mc.level;
            this.spots.clear();
            this.ticks = 9;
        }
        if (++this.ticks % 10 == 0) {
            if (mc.level != null && mc.player != null) {
                this.spots.clear();
                BlockPos c = mc.player.blockPosition();
                int r = Math.round(this.range.get());
                MutableBlockPos p = new MutableBlockPos();
                MutableBlockPos below = new MutableBlockPos();

                for (int dx = -r; dx <= r; dx++) {
                    for (int dz = -r; dz <= r; dz++) {
                        if (dx * dx + dz * dz <= r * r && mc.level.hasChunk((c.getX() + dx) >> 4, (c.getZ() + dz) >> 4)) {
                            for (int dy = -r / 2 - 2; dy <= r / 2 + 2; dy++) {
                                p.set(c.getX() + dx, c.getY() + dy, c.getZ() + dz);
                                BlockState here = mc.level.getBlockState(p);
                                if (NaturalSpawner.isValidEmptySpawnBlock(mc.level, p, here, here.getFluidState(), EntityType.ZOMBIE)) {
                                    below.set(p.getX(), p.getY() - 1, p.getZ());
                                    BlockState floor = mc.level.getBlockState(below);
                                    if (floor.isValidSpawn(mc.level, below, EntityType.ZOMBIE)) {
                                        BlockPos up = p.above();
                                        BlockState head = mc.level.getBlockState(up);
                                        if (NaturalSpawner.isValidEmptySpawnBlock(mc.level, up, head, head.getFluidState(), EntityType.ZOMBIE)
                                            && mc.level.getBrightness(LightLayer.BLOCK, p) <= 0) {
                                            boolean always = mc.level.getBrightness(LightLayer.SKY, p) <= 7;
                                            this.spots.add(new SpawnOverlayModule.Spot(p.immutable(), always));
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private void render(Frame f) {
        if (this.isEnabled() && !this.spots.isEmpty() && this.world == Minecraft.getInstance().level) {
            VertexConsumer lines = f.lines();

            for (SpawnOverlayModule.Spot s : this.spots) {
                float x0 = (float)(s.pos.getX() - f.cam.x) + 0.2F;
                float x1 = x0 + 0.6F;
                float z0 = (float)(s.pos.getZ() - f.cam.z) + 0.2F;
                float z1 = z0 + 0.6F;
                float y = (float)(s.pos.getY() - f.cam.y) + 0.02F;
                int col = s.always ? -419479488 : -419442116;
                WorldDraw.line(lines, f.pose, x0, y, z0, x1, y, z1, col, 2.5F);
                WorldDraw.line(lines, f.pose, x0, y, z1, x1, y, z0, col, 2.5F);
            }
        }
    }

    private record Spot(BlockPos pos, boolean always) {
    }
}
