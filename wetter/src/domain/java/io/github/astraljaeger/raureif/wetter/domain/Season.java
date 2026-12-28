package io.github.astraljaeger.raureif.wetter.domain;

/** The season of the year. */
public enum Season {
    SPRING,
    SUMMER,
    FALL,
    WINTER;

    private static final Season[] VALUES = values();

    /** @param index seasons since the world was created, starting at 0 for the first spring */
    static Season ofIndex(long index) {
        return VALUES[(int) (index % VALUES.length)];
    }
}
