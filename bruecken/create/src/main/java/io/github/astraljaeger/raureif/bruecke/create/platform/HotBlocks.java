package io.github.astraljaeger.raureif.bruecke.create.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Where a structure has blocks that can be hot, such as a burner, whether it burns or not. A structure can have thousands of
 * blocks, so all of them are only looked at once a minute, and only while somebody is on it. Whether one is hot right now is
 * looked up each time.
 */
final class HotBlocks {
    /** Ticks. Changed blocks are rare, and so are new datapacks and settings. */
    static final int KEEP = 1_200;

    private List<BlockPos> found = List.of();
    private int size = -1;
    private long since;

    /** @param radius in a straight line between the middles of the blocks, as Kern counts it */
    boolean isNear(MovingBlocks blocks, BlockPos pos, int radius, long now) {
        if (size != blocks.positions().size() || now - since >= KEEP || now < since) {
            found = search(blocks);
            size = blocks.positions().size();
            since = now;
        }
        for (BlockPos each : found) {
            if (each.distSqr(pos) <= radius * radius) {
                BlockState state = blocks.at(each);
                if (state != null && ClimateApi.get().isHeatSource(state) && !blocks.isHidden(each)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static List<BlockPos> search(MovingBlocks blocks) {
        List<BlockPos> found = new ArrayList<>();
        Map<Block, Boolean> known = new IdentityHashMap<>();
        for (BlockPos pos : blocks.positions()) {
            BlockState state = blocks.at(pos);
            if (state != null && known.computeIfAbsent(state.getBlock(), HotBlocks::canBeHot)) {
                found.add(pos.immutable());
            }
        }
        return found;
    }

    private static boolean canBeHot(Block block) {
        return block.getStateDefinition().getPossibleStates().stream().anyMatch(ClimateApi.get()::isHeatSource);
    }
}
