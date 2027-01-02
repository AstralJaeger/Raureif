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

    /** Of the room that somebody could build around a device that has none. */
    private static final int HEIGHT = 4;

    private RoomPower() {}

    private static double perDegree(int size, int loss) {
        return loss * WALL + size * AIR;
    }

    static double perDegree(boolean covered, int size, int loss, int range) {
        if (covered) {
            return perDegree(size, loss);
        }
        int width = 2 * range;
        double reach = perDegree(width * width * HEIGHT, 2 * width * width + 4 * width * HEIGHT);
        return ClimateDevice.UNCOVERED * Math.max(reach, perDegree(size, loss));
    }

    /**
     * Watts for each degree of difference between the room and the air outside. Without walls and a roof on all sides, it is {@value
     * ClimateDevice#UNCOVERED} times as much as with them, and at least that for a room that is as large as the device reaches. So
     * closing a room between walls makes it cheaper. Without walls all around, nobody can know how large it will be.
     *
     * @param range blocks that the device reaches without a closed room
     */
    public static double ofRoom(RoomInfo room, int range) {
        return perDegree(room.isCovered(), room.size(), room.loss(), range);
    }

    /** Watts that keep a room at a temperature, for heat as well as for cooling. */
    public static double needed(double perDegree, double outside, double wanted) {
        return perDegree * Math.abs(wanted - outside);
    }

    /**
     * The temperature that a room reaches.
     *
     * @param watts that go into it, or below 0 if they are taken out of it
     */
    public static double reached(double perDegree, double outside, double watts) {
        return outside + watts / Math.max(perDegree, WALL);
    }
}
