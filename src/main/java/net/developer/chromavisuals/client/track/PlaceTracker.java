package net.developer.chromavisuals.client.track;

import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

import java.util.ArrayList;
import java.util.List;

/**
 * Замечает, что вы поставили блок: после правого клика с блоком в руке смотрит,
 * появился ли этот блок в нужном месте в течение нескольких тиков.
 */
public final class PlaceTracker {

    public interface Listener {
        void onPlace(BlockPos pos, Block block);
    }

    private static final List<Listener> LISTENERS = new ArrayList<>();
    private static boolean registered;
    private static BlockPos[] candidates;
    private static Block expected;
    private static int ticksLeft;

    private PlaceTracker() {
    }

    public static void listen(Listener l) {
        LISTENERS.add(l);
        if (registered) {
            return;
        }
        registered = true;
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (level.isClientSide()) {
                ItemStack stack = player.getItemInHand(hand);
                if (stack.getItem() instanceof BlockItem item) {
                    BlockPos clicked = hit.getBlockPos();
                    BlockPos side = clicked.relative(hit.getDirection());
                    // блок мог встать и вместо травы, на которую кликнули
                    boolean replaceClicked = level.getBlockState(clicked).canBeReplaced();
                    candidates = replaceClicked ? new BlockPos[]{clicked, side} : new BlockPos[]{side};
                    expected = item.getBlock();
                    ticksLeft = 4;
                }
            }
            return InteractionResult.PASS;
        });
    }

    /** Вызывается каждый тик клиента. */
    public static void tick(Minecraft mc) {
        if (ticksLeft <= 0 || mc.level == null || candidates == null) {
            return;
        }
        ticksLeft--;
        for (BlockPos pos : candidates) {
            if (mc.level.getBlockState(pos).is(expected)) {
                ticksLeft = 0;
                for (Listener l : LISTENERS) {
                    l.onPlace(pos, expected);
                }
                return;
            }
        }
    }
}
