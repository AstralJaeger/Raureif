package io.github.astraljaeger.raureif.wetter.domain;

/**
 * Limits how many blocks change per tick. If more want to change, chance decides and not the order in which they ask. So
 * no place has to wait for much longer than others.
 */
public final class ChangeBudget {
    /** Leaves room for ticks in which chance lets more through, so that the last ones are not always too late. */
    private static final float AIM = 0.85f;

    private final int limit;
    private long tick = Long.MIN_VALUE;
    private int used;
    private int wanted;
    private int wantedBefore;

    /** @param limit block changes per tick */
    public ChangeBudget(int limit) {
        this.limit = limit;
    }

    /**
     * Asks for a change.
     *
     * @param now any count of ticks
     * @param blocks how many blocks would change
     * @param random from 0 to 1, without 1
     * @return whether it may happen
     */
    public boolean take(long now, int blocks, float random) {
        if (now != tick) {
            wantedBefore = now == tick + 1 ? wanted : 0;
            tick = now;
            wanted = 0;
            used = 0;
        }
        wanted += blocks;
        // As many as in the last tick will ask again.
        if (used + blocks > limit || random * wantedBefore >= limit * AIM && wantedBefore > limit) {
            return false;
        }
        used += blocks;
        return true;
    }
}
