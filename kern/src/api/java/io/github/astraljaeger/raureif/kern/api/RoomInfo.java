package io.github.astraljaeger.raureif.kern.api;

import net.minecraft.core.BlockPos;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

/**
 * The room that a device warms or cools: all the air around it, up to the walls. Everything that nobody can walk through is a wall,
 * and doors, trapdoors and gates are one even while they are open.
 */
@ApiStatus.Experimental
public interface RoomInfo {
    /**
     * Whether there are walls and a roof on all sides. If not, or if it has more than 8,192 blocks of air, heat and cold go through
     * walls and reach everything within the range of the device, and the device uses {@value ClimateDevice#UNCOVERED} times as much.
     */
    boolean isCovered();

    /** Blocks of air. Only what the search has seen if it is not covered. */
    int size();

    /** Sides of blocks of air that touch a wall. Glass and other walls that let through much heat count twice. */
    int loss();

    /** The closest place that is open to the sky, or null if it is covered or too large. */
    @Nullable
    BlockPos opening();

    /**
     * What all devices give to this room together, so that several weak ones can warm a large hall. Only those count that say how much
     * it is, see {@link ClimateSource#reaching}.
     *
     * @param warm whether to count those that heat, or else those that cool
     */
    int watts(boolean warm);

    /** Also true for the walls, and for everything that stands in the room. */
    boolean contains(BlockPos pos);
}
