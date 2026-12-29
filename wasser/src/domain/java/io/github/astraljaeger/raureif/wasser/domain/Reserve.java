package io.github.astraljaeger.raureif.wasser.domain;

/**
 * The water that a chunk can still renew. It remembers what is used and not what is left, so that every number in the settings
 * can change later, and a chunk that nobody has used needs no data.
 */
public final class Reserve {
    /**
     * Sources that can form at once although only one is left, because water looks at all four sides before it runs into any
     * of them. They are paid later. If a setting has made the reserve smaller, nothing else is owed.
     */
    private static final int MOST_OWED = 4;

    private double used;
    private int era;
    private long dryTicks;
    private long rainTicks;

    public Reserve() {}

    /** As saved. The numbers can come from a damaged file. */
    public Reserve(double used, int era, long dryTicks, long rainTicks) {
        this.used = used > 0 && used < Double.POSITIVE_INFINITY ? used : 0;
        this.era = era;
        this.dryTicks = dryTicks;
        this.rainTicks = rainTicks;
    }

    /** Lets everything come back that has come back since the last call. */
    public void refresh(WaterClock clock, Supply supply) {
        if (used > 0) {
            long dry = clock.dryTicks() - dryTicks;
            long rain = clock.rainTicks() - rainTicks;
            // Without its clock, nobody knows how much time has passed. Then the chunk is full.
            used = era != clock.era() || dry < 0 || rain < 0
                    ? 0
                    : Math.max(0, Math.min(used, supply.most() + MOST_OWED) - (double) dry * supply.perTick() - (double) rain * supply.perTickOfRain());
        }
        era = clock.era();
        dryTicks = clock.dryTicks();
        rainTicks = clock.rainTicks();
    }

    /** Sources that can still form. Right after {@link #refresh}. */
    public double left(Supply supply) {
        return Math.max(0, supply.most() - used);
    }

    /** One source has formed. */
    public void take() {
        used++;
    }

    public boolean isFull() {
        return used == 0;
    }

    public double used() {
        return used;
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
