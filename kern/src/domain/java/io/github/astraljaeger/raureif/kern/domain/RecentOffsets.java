package io.github.astraljaeger.raureif.kern.domain;

/**
 * The same answers as {@link YearCurve}, but it remembers the last ones. In a tick, hundreds of places ask for the same date,
 * and some also for the days before it.
 */
public final class RecentOffsets {
    /** Days next to each other never push each other out. */
    private static final int SIZE = 8;

    /** One object for each answer, so that another thread never sees a half of it. */
    private record Answer(long time, int seasonLength, float offset) {}

    private final Answer[] answers = new Answer[SIZE];

    /** See {@link YearCurve#offset}. */
    public float offset(long elapsedTicks, int seasonLength) {
        int slot = (int) Math.floorMod(Math.floorDiv(elapsedTicks, (long) WorldCalendar.TICKS_PER_DAY), (long) SIZE);
        Answer known = answers[slot];
        if (known == null || known.time != elapsedTicks || known.seasonLength != seasonLength) {
            known = new Answer(elapsedTicks, seasonLength, YearCurve.offset(elapsedTicks, seasonLength));
            answers[slot] = known;
        }
        return known.offset;
    }
}
