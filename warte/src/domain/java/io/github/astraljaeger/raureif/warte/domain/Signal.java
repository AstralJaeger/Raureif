package io.github.astraljaeger.raureif.warte.domain;

/** When a station gives its redstone signal. All times are ticks of the calendar. */
public final class Signal {
    /** Before all players are warned. So whoever has a station hears of it first, and a bell has a reason to ring. */
    static final long LEAD = 6_000;

    private Signal() {}

    /**
     * Once for each danger, and until it is over. A bell rings when it goes on, and not again while it stays on.
     *
     * @param reach of the station. Nobody warns of what they do not see.
     * @param warning when all players are warned
     */
    public static boolean isOn(long now, long reach, long warning, long end) {
        return now >= warning - Math.min(LEAD, reach) && now < end;
    }
}
