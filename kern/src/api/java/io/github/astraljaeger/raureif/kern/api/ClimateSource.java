package io.github.astraljaeger.raureif.kern.api;

import net.minecraft.core.Direction;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

/**
 * Something warm or cold that a device gives to its surroundings, see {@link ClimateApi#setSources}. It never changes: if the
 * device does, tell Kern a new one.
 */
@ApiStatus.Experimental
public final class ClimateSource {
    private final boolean warm;
    private final int range;

    @Nullable
    private final Direction side;

    private final int length;
    private final boolean active;
    private final float limit;
    private final int watts;

    private ClimateSource(
            boolean warm, int range, @Nullable Direction side, int length, boolean active, float limit, int watts) {
        if (range < 1 || range > ClimateApi.MAX_HEAT_RADIUS) {
            throw new IllegalArgumentException("range must be 1 to " + ClimateApi.MAX_HEAT_RADIUS + ": " + range);
        }
        if (length < 1 || length > range) {
            throw new IllegalArgumentException("length must be 1 to the range of " + range + ": " + length);
        }
        this.warm = warm;
        this.range = range;
        this.side = side;
        this.length = length;
        this.active = active;
        this.limit = limit;
        this.watts = watts;
    }

    /**
     * Keeps the cold away, like a campfire.
     *
     * @param range 1 to {@value ClimateApi#MAX_HEAT_RADIUS} blocks in all directions, in a straight line between the middles of the
     *     blocks. Walls do not matter.
     */
    public static ClimateSource warm(int range) {
        return new ClimateSource(true, range, null, 1, true, Float.POSITIVE_INFINITY, 0);
    }

    /** Keeps the heat away. The range is measured as for {@link #warm}. */
    public static ClimateSource cold(int range) {
        return new ClimateSource(false, range, null, 1, true, Float.NEGATIVE_INFINITY, 0);
    }

    /**
     * The same, but only for what is in front of this side of the device. Not for what is beside it, so a device in a wall does
     * nothing for the wall itself.
     */
    public ClimateSource toward(Direction side) {
        return new ClimateSource(warm, range, side, length, active, limit, watts);
    }

    /**
     * For a device of several blocks, so that it is not a wall for its own heat.
     *
     * @param blocks how long the device is towards the side, counted from the position that Kern knows, and at most its range.
     *     Upwards if it has no side
     */
    public ClimateSource length(int blocks) {
        return new ClimateSource(warm, range, side, blocks, active, limit, watts);
    }

    /** Nothing comes out now. Kern still looks at the room, so that a device that is off can tell a player about it. */
    public ClimateSource inactive() {
        return new ClimateSource(warm, range, side, length, false, limit, watts);
    }

    /**
     * For a device that may be too weak: how warm, or else how cold, it gets. Without this, it is always as warm or cold as somebody
     * needs, as beside a campfire.
     *
     * @param celsius the temperature that the room reaches
     * @param watts what this device gives to it, see {@link RoomInfo#watts}
     */
    public ClimateSource reaching(float celsius, int watts) {
        return new ClimateSource(warm, range, side, length, active, celsius, watts);
    }

    public boolean isWarm() {
        return warm;
    }

    public int range() {
        return range;
    }

    public int length() {
        return length;
    }

    public boolean isActive() {
        return active;
    }

    /** Degrees Celsius that it reaches. Infinite if it is always enough, below 0 for something cold. */
    public float limit() {
        return limit;
    }

    public int watts() {
        return watts;
    }

    /** Null for all directions. */
    @Nullable
    public Direction side() {
        return side;
    }
}
