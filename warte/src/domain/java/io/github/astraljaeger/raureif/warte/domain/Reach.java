package io.github.astraljaeger.raureif.warte.domain;

/** How far a station sees. All times are ticks. */
public final class Reach {
    public static final long DAY = 24_000;

    private Reach() {}

    /**
     * It sees as far ahead as it has watched, up to this. In a short year, a day is a large part of a season, so it is less there.
     *
     * @param seasonLength in days
     */
    public static long most(int seasonLength, boolean hasBarometer) {
        long season = seasonLength * DAY;
        return hasBarometer ? Math.min(3 * DAY, season / 3) : Math.min(DAY, season / 6);
    }

    public static long of(long watched, int seasonLength, boolean hasBarometer) {
        return Math.clamp(watched, 0, most(seasonLength, hasBarometer));
    }
}
