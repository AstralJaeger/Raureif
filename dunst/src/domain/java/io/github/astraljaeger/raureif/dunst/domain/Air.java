package io.github.astraljaeger.raureif.dunst.domain;

/**
 * The smoke in the air of a chunk. It is never below 0. Smoke that moves to another chunk is taken away here first, so
 * moving never makes more of it.
 */
public final class Air {
    /** More does not fit into a chunk. */
    public static final double MOST = 2_000;

    /** Less than this is as good as nothing, so it disappears. */
    public static final double TRACE = 0.5;

    private static final double TICKS_PER_MINUTE = 1_200;

    private double smoke;
    private int era;
    private long dryTicks;
    private long rainTicks;

    /** Clean air. */
    public Air(AirClock clock) {
        era = clock.era();
        dryTicks = clock.dryTicks();
        rainTicks = clock.rainTicks();
    }

    /** As saved. The numbers can come from a damaged file. */
    public Air(double smoke, int era, long dryTicks, long rainTicks) {
        this.smoke = smoke > 0 ? Math.min(smoke, MOST) : 0; // also for NaN
        this.era = era;
        this.dryTicks = dryTicks;
        this.rainTicks = rainTicks;
    }

    /** Lets everything clear that has cleared since the last call. Call it before anything else. */
    public void settle(AirClock clock, Clearing clearing) {
        if (era != clock.era()) {
            smoke = 0; // without its clock, nobody knows how much time has passed
        }
        // After a crash, the clock can be a little behind.
        long dry = Math.max(0, clock.dryTicks() - dryTicks);
        long rain = Math.max(0, clock.rainTicks() - rainTicks);
        if (smoke > 0 && dry + rain > 0) {
            smoke *= left(clearing.dry(), dry) * left(clearing.rain(), rain);
        }
        era = clock.era();
        dryTicks = clock.dryTicks();
        rainTicks = clock.rainTicks();
    }

    private static double left(double cleared, long ticks) {
        return ticks == 0 ? 1 : Math.pow(1 - cleared, ticks / TICKS_PER_MINUTE);
    }

    /** @param amount below 0 to take some away */
    public void add(double amount) {
        smoke = Math.clamp(smoke + amount, 0, MOST);
    }

    /**
     * Moves a part of the difference to the chunk that has less.
     *
     * @param share from 0 to 0.5, or the one with less would end with more
     */
    public void mixWith(Air other, double share) {
        double moved = (smoke - other.smoke) * share;
        smoke -= moved;
        other.smoke += moved;
    }

    /** Whether so little is left that it does not count. */
    public boolean isTrace() {
        return smoke < TRACE;
    }

    public double smoke() {
        return smoke;
    }

    public int era() {
        return era;
    }

    public long dryTicks() {
        return dryTicks;
    }

    public long rainTicks() {
        return rainTicks;
    }
}
