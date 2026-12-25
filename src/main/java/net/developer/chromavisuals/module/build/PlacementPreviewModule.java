package net.developer.chromavisuals.module.build;

import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ColorSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.client.render.WorldDraw;
import net.developer.chromavisuals.client.render.WorldDraw.Frame;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult.Type;
import net.minecraft.world.phys.shapes.VoxelShape;

public class PlacementPreviewModule extends Module {
    private final ColorSetting color = register(new ColorSetting("Color", "Color of the ghost block", 120, 255, 170, 255));

    public PlacementPreviewModule() {
        super("Placement Preview", "Ghost of where your block goes", Category.BUILD, false);
        WorldDraw.add(this::render);
    }

    private void render(Frame f) {
        if (this.isEnabled()) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.hitResult instanceof BlockHitResult hit && hit.getType() == Type.BLOCK) {
                ItemStack stack = mc.player.getItemInHand(InteractionHand.MAIN_HAND);
                if (!(stack.getItem() instanceof BlockItem)) {
                    stack = mc.player.getItemInHand(InteractionHand.OFF_HAND);
                }

                if (stack.getItem() instanceof BlockItem item) {
                    BlockPos targetPos = hit.getBlockPos();
                    BlockState there = mc.level.getBlockState(targetPos);
                    if (!there.canBeReplaced()) {
                        targetPos = targetPos.relative(hit.getDirection());
                        if (!mc.level.getBlockState(targetPos).canBeReplaced()) {
                            return;
                        }
                    }

                    BlockState state = item.getBlock().defaultBlockState();
                    VoxelShape shape = state.getShape(mc.level, targetPos);
                    AABB bounds = shape.isEmpty() ? new AABB(0.0, 0.0, 0.0, 1.0, 1.0, 1.0) : shape.bounds();
                    AABB box = WorldDraw.rel(bounds.move(targetPos), f.cam);
                    float pulse = 0.75F + 0.25F * (float)Math.sin(System.currentTimeMillis() / 220.0);
                    int col = this.color.argb();
                    WorldDraw.boxFaces(f.quads(), f.pose, box.inflate(0.003), WorldDraw.withAlpha(col, Math.round(55.0F * pulse)));
                    WorldDraw.boxEdges(f.lines(), f.pose, box.inflate(0.003), WorldDraw.withAlpha(col, Math.round(220.0F * pulse)), 2.0F);
                }
            }
        }
    }
}
