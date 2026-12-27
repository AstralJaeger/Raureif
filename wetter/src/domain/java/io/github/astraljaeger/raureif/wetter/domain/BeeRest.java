package io.github.astraljaeger.raureif.wetter.domain;

/** When bees stay in their hive because of the cold. It depends on the temperature alone, so nothing has to be saved. */
public final class BeeRest {
    /** How far a heat source warms a sheltered hive, in blocks. The same as for crops. */
    public static final int HEAT_RADIUS = CropGrowth.HEAT_RADIUS;

    /**
     * Degrees Celsius by day below which bees rest. Nights are 6 °C colder, so this is when they start to freeze. Bees
     * therefore rest from the first frost of the year to the last one.
     */
    private static final float DAY_LIMIT = 6f;

    /** The same moment, seen at night. */
    private static final float NIGHT_LIMIT = 0f;

    private BeeRest() {}

    /**
     * Whether it is too cold for bees.
     *
     * <p>Around dusk and dawn it can already be dark while the temperature is still that of the day. A value between
     * both limits says nothing then, and the bees stay as they are.
     *
     * @param temperature degrees Celsius outside of the hive right now
     * @param dark whether it is night, or as dark as at night
     * @param resting whether the bees rest already
     */
    public static boolean isTooCold(float temperature, boolean dark, boolean resting) {
        return temperature < NIGHT_LIMIT || (temperature < DAY_LIMIT && (!dark || resting));
    }
}
