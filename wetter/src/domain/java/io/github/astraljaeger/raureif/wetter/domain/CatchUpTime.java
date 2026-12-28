package io.github.astraljaeger.raureif.wetter.domain;

/** How much time of a tick may be used to bring chunks up to date, for all dimensions together. */
public final class CatchUpTime {
    private static final long MILLISECOND = 1_000_000;

    /** From here on, the server falls behind. */
    private static final long LONGEST_TICK = 50 * MILLISECOND;

    /** Always, so that chunks are finished some day on a slow server too. */
    static final long LEAST = MILLISECOND / 2;

    static final long USUAL = 2 * MILLISECOND;
    static final long MOST = 10 * MILLISECOND;

    private long tick = Long.MIN_VALUE;
    private long left;

    /**
     * @param averageTick nanoseconds that a tick has taken lately
     * @param hasTimeLeft whether this tick has not used up its time yet
     * @return nanoseconds. A third of what is free at most, so the slower the server, the less it is.
     */
    static long perTick(long averageTick, boolean hasTimeLeft) {
        return Math.clamp((LONGEST_TICK - averageTick) / 3, LEAST, hasTimeLeft ? MOST : USUAL);
    }

    /**
     * The time that one dimension may use now. What it does not need is left for the next ones.
     *
     * @param now number of the tick
     * @param others dimensions that also have something to do, but were not asked in this tick yet
     */
    public long share(long now, long averageTick, boolean hasTimeLeft, int others) {
        long most = perTick(averageTick, hasTimeLeft);
        left = now == tick ? Math.min(left, most) : most;
        tick = now;
        return Math.max(0, left) / (others + 1);
    }

    public void use(long nanoseconds) {
        left -= nanoseconds;
    }
}
