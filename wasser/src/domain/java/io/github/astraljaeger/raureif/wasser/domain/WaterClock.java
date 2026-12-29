package io.github.astraljaeger.raureif.wasser.domain;

import java.util.function.BooleanSupplier;

/**
 * Counts for a whole dimension how long water could come back, and decides when there is a drought. A chunk only remembers
 * these numbers from the last time that somebody looked at it. So it also fills up while it is not loaded, and nothing has to
 * be done for it in between.
 */
public final class WaterClock {
    /** Raise this when the meaning of the saved numbers changes. */
    public static final int FORMAT = 1;

    private static final long NEVER = -1;

    /** A number that is only the same as long as the counters belong together. */
    private final int era;

    private long dryTicks;
    private long rainTicks;
    private long sinceRain;
    private long last = NEVER;
    private boolean drought;
    private boolean calledOff;

    public WaterClock(int era) {
        this.era = era;
    }

    /** What is saved. A drought goes on after a restart. */
    public record Saved(
            int era, long dryTicks, long rainTicks, long sinceRain, long last, boolean drought, boolean calledOff) {}

    public static WaterClock restore(Saved saved) {
        if (saved.dryTicks < 0 || saved.rainTicks < 0 || saved.sinceRain < 0) {
            throw new IllegalArgumentException("Impossible times: " + saved);
        }
        WaterClock clock = new WaterClock(saved.era);
        clock.dryTicks = saved.dryTicks;
        clock.rainTicks = saved.rainTicks;
        clock.sinceRain = saved.sinceRain;
        clock.last = saved.last;
        clock.drought = saved.drought;
        clock.calledOff = saved.calledOff;
        return clock;
    }

    public Saved save() {
        return new Saved(era, dryTicks, rainTicks, sinceRain, last, drought, calledOff);
    }

    /**
     * What is going on in the dimension now.
     *
     * @param isRaining rain or snow
     * @param isHot something that starts a drought at once, such as a heatwave
     * @param isSummer the season in which it can become too dry
     * @param canRain false if the server has stopped the weather. Nobody should then wait for rain.
     * @param dryLimit ticks without rain until a drought starts in summer
     * @param hasDroughts false if droughts are switched off, or if the dimension has no seasons
     */
    public record Weather(
            boolean isRaining,
            boolean isHot,
            boolean isSummer,
            boolean canRain,
            long dryLimit,
            boolean hasDroughts) {}

    public enum Change {
        NONE,
        DROUGHT_STARTED,
        /** The summer or the heat is over, or somebody has switched it off. */
        DROUGHT_ENDED,
        DROUGHT_ENDED_BY_RAIN
    }

    /**
     * Must be called regularly.
     *
     * @param now time of the calendar. It can stand still, and a command can move it.
     * @param longestStep ticks between two calls at most. If there are more, somebody has moved the calendar, and no time
     *     has passed.
     * @param isAllowed asked once before a drought starts. If not, there is none until the reason for it is over.
     */
    public Change advance(long now, long longestStep, Weather weather, BooleanSupplier isAllowed) {
        long step = now - last;
        if (last == NEVER || step < 0 || step > longestStep) {
            step = 0;
        }
        last = now;
        if (weather.isRaining) {
            rainTicks += step;
            sinceRain = 0;
            calledOff = false;
            boolean ended = drought;
            drought = false;
            return ended ? Change.DROUGHT_ENDED_BY_RAIN : Change.NONE;
        }
        sinceRain = weather.canRain ? sinceRain + step : 0;
        Change change = Change.NONE;
        boolean waitsForRain = weather.isSummer && weather.canRain;
        boolean isTooDry = weather.hasDroughts
                && (weather.isHot || waitsForRain && (drought || sinceRain >= weather.dryLimit));
        if (!isTooDry) {
            change = drought ? Change.DROUGHT_ENDED : Change.NONE;
            drought = false;
            calledOff = false;
        } else if (!drought && !calledOff) {
            drought = isAllowed.getAsBoolean();
            calledOff = !drought;
            change = drought ? Change.DROUGHT_STARTED : Change.NONE;
        }
        if (!drought) {
            dryTicks += step;
        }
        return change;
    }

    public int era() {
        return era;
    }

    /** Ticks without rain and without a drought. */
    public long dryTicks() {
        return dryTicks;
    }

    public long rainTicks() {
        return rainTicks;
    }

    public boolean isDrought() {
        return drought;
    }
}
