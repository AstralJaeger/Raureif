package io.github.astraljaeger.raureif.kern.domain;

/** The four phases of the year, with the temperature each adds to the local climate. */
public enum Season {
    SPRING(0f),
    SUMMER(10f),
    FALL(-3f),
    WINTER(-14f);

    /** Number of seasons in a year. */
    public static final int COUNT = 4;

    private static final Season[] VALUES = values();

    private final float temperatureOffset;

    Season(float temperatureOffset) {
        this.temperatureOffset = temperatureOffset;
    }

    /** Offset in degrees Celsius once the season has fully set in. */
    public float temperatureOffset() {
        return temperatureOffset;
    }

    static Season ofIndex(long seasonsSinceStart) {
        return VALUES[(int) (seasonsSinceStart % COUNT)];
    }
}
