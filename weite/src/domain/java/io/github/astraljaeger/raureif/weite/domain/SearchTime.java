package io.github.astraljaeger.raureif.weite.domain;

/**
 * How long the game may still search for a place, in nanoseconds. Searches share the time, also those of the next ticks: a server
 * that is behind runs its ticks without a pause, and stops itself once it is a minute behind.
 */
public final class SearchTime {
    /** What each tick gives back. Half of its length, because a server that is behind catches up by a bit less than all of it. */
    private static final long BACK_PER_TICK = 25_000_000;

    private long tick;
    private long used;

    /**
     * @param now tick of the server
     * @param allowed for searches soon after each other
     * @return what is left for the next one. After a long search, there is still a tenth for each of the next ones, so that they
     *     find what is close. At once, all together never take more than twice the time.
     */
    public long left(long now, long allowed) {
        used = Math.max(0, used - (now - tick) * BACK_PER_TICK);
        tick = now;
        long few = Math.min(allowed / 10, 2 * allowed - used);
        return Math.max(0, Math.max(few, allowed - used));
    }

    /** After a search. */
    public void use(long time) {
        used += time;
    }
}
