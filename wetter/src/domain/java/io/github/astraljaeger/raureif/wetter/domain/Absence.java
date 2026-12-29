package io.github.astraljaeger.raureif.wetter.domain;

/**
 * Works out what snow and ice have done while nobody was there. All temperatures are the usual ones, without events. A blizzard only counts for snow, not
 * for ice.
 *
 * @param weather nights, rain and snowfall
 * @param dayTemperature the usual temperature by day at some place. Others only differ from it by the same number of
 *     degrees on every day.
 * @param nightOffset degrees that a night is colder, as a negative number
 * @param turnsPerTick how often a column gets a turn, which is 1 / {@link SnowCover#TICKS_PER_TURN} with the usual speed
 */
public record Absence(PastWeather weather, Curve dayTemperature, float nightOffset, double turnsPerTick) {
    /** Temperature by time. */
    @FunctionalInterface
    public interface Curve {
        float at(long time);
    }

    /** From here on, all still water is frozen, however far it is from the shore. The same three days as for a stream. */
    public static final double TURNS_FOR_ALL = 18;

    /** More turns make no difference any more. */
    public static final int MOST_TURNS = 64;

    /** The temperature changes by less than 0.03 degrees in this time. */
    private static final long SNOW_STEP = 1_000;

    private static final long ICE_STEP = 6_000;

    private static final long DAY = SeasonSchedule.TICKS_PER_DAY;

    /**
     * @param offset degrees that the place is warmer than the one of the curve
     * @param open whether snow can fall there. If not, it only melts.
     */
    public SnowOdds snow(long from, long to, float offset, boolean open, int limit) {
        SnowOdds odds = new SnowOdds(limit);
        weather.visit(from, to, (start, end, night, falling) -> {
            for (long time = start; time < end; ) {
                long next = Math.min(end, Math.floorDiv(time, SNOW_STEP) * SNOW_STEP + SNOW_STEP);
                float temperature = offset
                        + dayTemperature.at((time + next) / 2)
                        + (night ? nightOffset : 0)
                        + (falling == Falling.HEAVY ? WeatherEvent.COLD : 0);
                odds.pass((next - time) * turnsPerTick, temperature, open ? falling : Falling.NOTHING);
                time = next;
            }
        });
        return odds;
    }

    /** Chance from 0 to 1 that ice has thawed by the end. */
    public double thawed(long from, long to, float offset, boolean flowing) {
        double turns = 0;
        // Back to the last frost, because ice from before that does not matter.
        for (long time = to; time > from && turns < MOST_TURNS; time -= ICE_STEP) {
            long part = Math.min(ICE_STEP, time - from);
            float chance = IceCover.thawing(offset + dayTemperature.at(time - part / 2), flowing);
            if (chance <= 0) {
                break;
            }
            turns += chance * part * turnsPerTick;
        }
        return 1 - Math.exp(-turns);
    }

    /** How many turns a column has had since water of this kind can freeze, or 0 if it cannot now. */
    public double turnsInFrost(long from, long to, float offset, boolean flowing) {
        long wait = flowing ? IceCover.DAYS_OF_FROST * DAY : 0;
        double longest = MOST_TURNS / turnsPerTick + wait;
        long time = to;
        while (to - time <= longest && IceCover.isFrost(offset + dayTemperature.at(time), flowing)) {
            time -= ICE_STEP;
        }
        return Math.clamp(Math.min(to - time - wait, to - from) * turnsPerTick, 0, MOST_TURNS);
    }
}
