package io.github.astraljaeger.raureif.warte.domain;

/** How far away some weather is. Nobody is told more than that, and no minutes. */
public enum Distance {
    /** More than a day. From there, nobody can tell what it is, only whether it is cold, hot or a storm. */
    LATER,
    TODAY,
    SOON,
    NOW;

    /** Up to its start, because that is what people think of. All times are ticks of the calendar. */
    public static Distance of(long now, long start) {
        long left = start - now;
        return left <= 0 ? NOW : left <= Reach.DAY / 2 ? SOON : left <= Reach.DAY ? TODAY : LATER;
    }
}
