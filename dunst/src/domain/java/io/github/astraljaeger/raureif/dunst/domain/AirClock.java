package io.github.astraljaeger.raureif.dunst.domain;

/**
 * Counts for a whole dimension how long it was dry and how long it rained. A chunk only remembers these numbers from the last
 * time that somebody looked at it. So its air also clears while it is not loaded, and nothing has to be done for it in between.
 */
public final class AirClock {
    /** Raise this when the meaning of the saved numbers changes. */
    public static final int FORMAT = 1;

    /** A number that is only the same as long as the counters belong together. */
    private final int era;

    private long dryTicks;
    private long rainTicks;
    private long rainingFor;

    /** How many times rain has begun since the world was loaded. */
    private int rains;

    public AirClock(int era) {
        this.era = era;
    }

    /** @param rainingFor ticks since the current rain has begun, or 0 without rain */
    public record Saved(int era, long dryTicks, long rainTicks, long rainingFor) {}

    public static AirClock restore(Saved saved) {
        if (saved.dryTicks < 0 || saved.rainTicks < 0 || saved.rainingFor < 0) {
            throw new IllegalArgumentException("Impossible times: " + saved);
        }
        AirClock clock = new AirClock(saved.era);
        clock.dryTicks = saved.dryTicks;
        clock.rainTicks = saved.rainTicks;
        clock.rainingFor = saved.rainingFor;
        return clock;
    }

    public Saved save() {
        return new Saved(era, dryTicks, rainTicks, rainingFor);
    }

    /** @param isRaining rain or snow, somewhere in the dimension */
    public void advance(int ticks, boolean isRaining) {
        if (isRaining) {
            rains += rainingFor == 0 ? 1 : 0;
            rainingFor += ticks;
            rainTicks += ticks;
        } else {
            rainingFor = 0;
            dryTicks += ticks;
        }
    }

    /** After a time in which nobody has counted. The next rain, or what is left of this one, is a new one. */
    public void interrupt() {
        rainingFor = 0;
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

    public long rainingFor() {
        return rainingFor;
    }

    /** The number of the current rain. */
    public int rain() {
        return rains;
    }
}
