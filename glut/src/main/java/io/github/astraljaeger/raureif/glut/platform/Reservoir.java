package io.github.astraljaeger.raureif.glut.platform;

import io.github.astraljaeger.raureif.glut.domain.Joining;
import io.github.astraljaeger.raureif.glut.domain.Joining.Cell;
import io.github.astraljaeger.raureif.glut.domain.Joining.Place;
import io.github.astraljaeger.raureif.glut.domain.Water;
import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * All blocks that belong together and are loaded. It is only kept in memory, until one of them changes. The water is in the blocks, and
 * every change goes through {@link #add}, so the sum is always right.
 */
final class Reservoir {
    /** Degrees by day at which it freezes in spite of its straw. In plains, no blizzard is that cold. Snowy plains need a fire. */
    private static final float ICE_IN_STRAW = -12.5f;

    private final List<ReservoirBlockEntity> blocks = new ArrayList<>();
    private int[] layers;
    private int size;
    private boolean isOver;

    private Reservoir() {}

    /** Around a place that a block has or had. Empty if nothing is left there. */
    static Reservoir around(Level level, BlockPos pos, Place place) {
        Reservoir reservoir = new Reservoir();
        reservoir.size = place.size();
        List<Integer> layers = new ArrayList<>();
        Cell cell = ReservoirBlock.cell(pos.below(place.layer()));
        for (int layer = 0; layer < Joining.HIGHEST; layer++) {
            for (Cell each : Joining.square(cell, place)) {
                BlockPos next = ReservoirBlock.pos(each).above(layer);
                LevelChunk chunk = level.getChunkSource().getChunkNow(next.getX() >> 4, next.getZ() >> 4);
                if (chunk == null) {
                    continue;
                }
                BlockState state = chunk.getBlockState(next);
                Place expected = new Place(
                        place.size(), place.x() + each.x() - cell.x(), place.z() + each.z() - cell.z(), layer);
                if (state.getBlock() instanceof ReservoirBlock
                        && ReservoirBlock.place(state).equals(expected)
                        && chunk.getBlockEntity(next) instanceof ReservoirBlockEntity block) {
                    reservoir.blocks.add(block);
                    layers.add(layer);
                }
            }
        }
        reservoir.layers = layers.stream().mapToInt(Integer::intValue).toArray();
        reservoir.blocks.forEach(block -> block.belongTo(reservoir));
        return reservoir;
    }

    void end() {
        isOver = true;
    }

    boolean isOver() {
        return isOver;
    }

    int water() {
        int sum = 0;
        for (ReservoirBlockEntity block : blocks) {
            sum += block.water();
        }
        return sum;
    }

    int capacity() {
        return blocks.size() * Water.MOST;
    }

    /** From 0 to 1. */
    float fullness() {
        return (float) water() / capacity();
    }

    /** For comparators, as for a chest. */
    int signal() {
        int water = water();
        return water == 0 ? 0 : 1 + (int) (14L * water / capacity());
    }

    /** What can flow. The ice on top cannot. */
    int liquid() {
        return sum(false);
    }

    /** For more that flows. */
    int room() {
        return places(false).length * Water.MOST - liquid();
    }

    private int sum(boolean frozen) {
        return IntStream.of(places(frozen)).map(i -> blocks.get(i).water()).sum();
    }

    private int[] places(boolean frozen) {
        return IntStream.range(0, blocks.size())
                .filter(i -> blocks.get(i).isFrozen() == frozen)
                .toArray();
    }

    /**
     * Also spreads the water again if there is nothing to add. What has no room below the ice gets on it, as snow does, and the rest is
     * lost.
     *
     * @param amount at least {@code -liquid()}
     */
    void add(int amount) {
        if (blocks.isEmpty()) {
            return;
        }
        int before = signal();
        int below = Math.min(amount, room());
        int ice = sum(true);
        spread(places(false), liquid() + below);
        int[] top = places(true);
        spread(top, Math.min(ice + amount - below, top.length * Water.MOST));
        if (signal() != before) {
            tellComparators();
        }
    }

    private void spread(int[] places, int total) {
        int[] shares = Water.share(total, IntStream.of(places).map(i -> layers[i]).toArray());
        for (int i = 0; i < shares.length; i++) {
            blocks.get(places[i]).setWater(shares[i]);
        }
    }

    void tellComparators() {
        for (ReservoirBlockEntity block : blocks) {
            block.getLevel().updateNeighbourForOutputSignal(block.getBlockPos(), block.getBlockState().getBlock());
        }
    }

    /** Ice only grows on top, so a single layer freezes wholly. A roof only helps if it covers everything. */
    void updateFrost(ClimateApi climate, ServerLevel level) {
        ReservoirBlockEntity first = blocks.getFirst();
        BlockPos middle = first.getBlockPos().offset(size / 2, 0, size / 2);
        float ice = first.getBlockState().getValue(ReservoirBlock.STRAW) ? ICE_IN_STRAW : 0;
        boolean isOpen = blocks.stream().anyMatch(block -> !climate.isSheltered(level, block.getBlockPos()));
        boolean isFrosty = isOpen && Outdoors.isFrosty(climate, level, middle, ice);
        int top = IntStream.of(layers).max().orElseThrow();
        for (int i = 0; i < layers.length; i++) {
            blocks.get(i).setFrozen(isFrosty && layers[i] == top);
        }
        add(0); // what has thawed sinks down
    }

    void setStraw(boolean straw) {
        blocks.forEach(block -> block.setStraw(straw));
    }
}
