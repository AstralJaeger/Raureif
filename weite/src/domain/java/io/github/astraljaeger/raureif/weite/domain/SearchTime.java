package io.github.astraljaeger.raureif.weite.domain;

/**
 * How long the game may still search for a place. All searches of one tick share the time, because a villager can look for
 * several maps at once, and a server that needs a minute for a tick stops itself.
 */
public final class SearchTime {
    private long tick = Long.MIN_VALUE;
    private long used;

    /**
     * @param now tick of the server
     * @param allowed for all searches of a tick
     * @return what is left for the next one, in the same unit. It is never less than a tenth, so that a short search after a long one
     *     still finds what is close.
     */
    public long left(long now, long allowed) {
        if (now != tick) {
            tick = now;
            used = 0;
        }
        return Math.max(allowed / 10, allowed - used);
    }

    /** After a search. */
    public void use(long time) {
        used += time;
    }
}
