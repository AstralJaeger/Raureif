package io.github.astraljaeger.raureif.kern.domain;

/** The four phases of the year. The temperature does not follow them in steps, see {@link YearCurve}. */
public enum Season {
    SPRING,
    SUMMER,
    FALL,
    WINTER;

    /** Number of seasons in a year. */
    public static final int COUNT = 4;

    private static final Season[] VALUES = values();

    static Season ofIndex(long seasonsSinceStart) {
        return VALUES[(int) (seasonsSinceStart % COUNT)];
    }
}
