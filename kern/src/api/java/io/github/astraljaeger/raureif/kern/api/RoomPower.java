package io.github.astraljaeger.raureif.kern.api;

import org.jetbrains.annotations.ApiStatus;

/**
 * For devices that use as much energy as a room really needs: the more, the colder it is outside, the larger the room is, and the more
 * walls and windows it has. Whatever a device gives that is not enough makes it a little warmer, but not as warm as it should be.
 *
 * <p>The numbers are those of a real house with thick walls, in watts.
 */
@ApiStatus.Experimental
public final class RoomPower {
    /** What goes through a square metre of wall, for each degree of difference. */
    private static final double WALL = 1;

    /** What a cubic metre of fresh air needs, for each degree. Half of the air of a room is new every hour. */
    private static final double AIR = 0.17;

    /** Without a room, it is as if this small house had to be warmed, and {@link ClimateDevice#UNCOVERED} times as much. */
    private static final double UNCOVERED = ClimateDevice.UNCOVERED * perDegree(7 * 7 * 4, 2 * (7 * 7 + 7 * 4 + 7 * 4));

    private RoomPower() {}

    private static double perDegree(int size, int loss) {
        return loss * WALL + size * AIR;
    }

    static double perDegree(boolean covered, int size, int loss) {
        return covered ? perDegree(size, loss) : UNCOVERED;
    }

    /** Watts for each degree of difference between the room and the air outside. */
    public static double ofRoom(RoomInfo room) {
        return perDegree(room.isCovered(), room.size(), room.loss());
    }

    /** Watts that keep a room at a temperature, for heat as well as for cooling. */
    public static double needed(double perDegree, double outside, double wanted) {
        return perDegree * Math.abs(wanted - outside);
    }

    /** The temperature that a device reaches with the power that it has, but never more than what is wanted. */
    public static double reached(double perDegree, double outside, double wanted, double watts) {
        double most = watts / Math.max(perDegree, WALL);
        return outside + Math.clamp(wanted - outside, -most, most);
    }
}
