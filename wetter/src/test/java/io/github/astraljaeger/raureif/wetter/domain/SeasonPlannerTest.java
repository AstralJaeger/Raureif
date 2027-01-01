package io.github.astraljaeger.raureif.wetter.domain;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.ToIntFunction;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Checks the rules for many worlds. They are written down here again, so a wrong number in the code is noticed. */
class SeasonPlannerTest {
    private static final long DAY = 24_000;
    private static final int MINUTE = 1_200;
    private static final int WARNING = 2 * MINUTE;
    private static final String OVERWORLD = "minecraft:overworld";
    private static final int[] LENGTHS = {
        1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 17, 20, 24, 30, 36, 48, 100, 365, 1000
    };

    /** Two events that follow each other, also from one season to the next. */
    @Test
    void harmfulEventsHaveACalmDayBetweenThem() {
        forManyYears(WeatherEvent::defaultMaximum, WARNING, 2_000, year -> assertDistances(year, WARNING));
    }

    /** A pack can ask for more than fits. The rules must hold anyway. */
    @Test
    void distancesHoldWithManyEventsAndLongWarnings() {
        for (int warning : new int[] {WARNING, 7 * MINUTE, 20 * MINUTE}) {
            forManyYears(type -> type.isFrost() ? 1 : 30, warning, 500, year -> assertDistances(year, warning));
        }
    }

    private static void assertDistances(Year year, int warning) {
        PlannedEvent before = null;
        PlannedEvent harmfulBefore = null;
        for (PlannedEvent event : year.events()) {
            assertEquals(event.start() - warning, event.warning(), year::toString);
            assertTrue(before == null || event.warning() >= before.end(), year::toString);
            before = event;
            if (event.type() != WeatherEvent.THUNDERSTORM) {
                assertTrue(harmfulBefore == null || event.warning() - harmfulBefore.end() >= DAY, year::toString);
                assertTrue(event.start() >= 4 * DAY, year::toString);
                harmfulBefore = event;
            }
        }
    }

    @Test
    void eventsStayInTheirSeasonAndWindow() {
        forManyYears(WeatherEvent::defaultMaximum, WARNING, 2_000, year -> {
            for (int season = 0; season < 4; season++) {
                long start = year.start() + season * year.length() * DAY;
                for (PlannedEvent event : year.seasons().get(season).events()) {
                    List<Season> seasons =
                            switch (event.type()) {
                                case LATE_FROST -> List.of(Season.SPRING);
                                case EARLY_FROST -> List.of(Season.FALL);
                                case HEATWAVE -> List.of(Season.SUMMER);
                                case BLIZZARD -> List.of(Season.WINTER);
                                case HAIL -> List.of(Season.SPRING, Season.SUMMER);
                                case THUNDERSTORM -> List.of(Season.SUMMER, Season.FALL);
                            };
                    assertTrue(seasons.contains(Season.values()[season]), year::toString);
                    // With 36 days, from the start of day 10 to the end of day 18, and from day 16 to day 27.
                    int[] window =
                            switch (event.type()) {
                                case LATE_FROST -> new int[] {9, 18};
                                case EARLY_FROST -> new int[] {15, 27};
                                default -> new int[] {0, 36};
                            };
                    assertTrue(event.start() >= start + window[0] * year.length() * DAY / 36, year::toString);
                    assertTrue(event.end() <= start + window[1] * year.length() * DAY / 36, year::toString);
                    assertTrue(event.warning() >= start, year::toString);
                }
            }
        });
    }

    @Test
    void numbersAndDurationsStayWithinTheirLimits() {
        forManyYears(WeatherEvent::defaultMaximum, WARNING, 2_000, year -> {
            for (SeasonSchedule season : year.seasons()) {
                for (Map.Entry<WeatherEvent, Integer> entry : count(season).entrySet()) {
                    int most =
                            switch (entry.getKey()) {
                                case LATE_FROST, EARLY_FROST -> 1;
                                case HEATWAVE, HAIL -> 6 * year.length() / 36;
                                case BLIZZARD, THUNDERSTORM -> 9 * year.length() / 36;
                            };
                    assertTrue(entry.getValue() <= most, year::toString);
                }
                for (PlannedEvent event : season.events()) {
                    double minutes = (event.end() - event.start()) / (double) MINUTE;
                    double longest = year.length() * 20 / 8.0; // an eighth of the season
                    double[] range =
                            switch (event.type()) {
                                case LATE_FROST, EARLY_FROST -> new double[] {20, 20};
                                case HEATWAVE -> new double[] {20, 30};
                                case BLIZZARD -> new double[] {10, 20};
                                case HAIL -> new double[] {2, 4};
                                case THUNDERSTORM -> new double[] {5, 10};
                            };
                    assertTrue(minutes >= Math.min(range[0], longest) - 1e-9 && minutes <= Math.min(range[1], longest) + 1e-9, year::toString);
                }
            }
        });
    }

    /**
     * WEA-4 for a field of wheat in rows without a roof, over a year, in every place of the harvest table in the wiki and
     * with every season length. Hail takes one stage from each plant except from those in their first, but only where it
     * could rain: not in a desert, and not at 0 °C or colder. Frosts, heatwaves and blizzards change the temperature. A field
     * with water gains from a heatwave, and a dry one loses.
     *
     * <p>Snowy plains are the one exception in the table, with seasons shorter than the usual one. They have so few harvests a
     * year that a single hailstorm takes a large part of them. The wiki says so for all places that are as cold.
     */
    @Test
    void farmLosesAtMostAFifthOfTheYear() {
        Map<String, Float> places = Map.of(
                "jungle", 14f, "plains", 11f, "forest", 9f, "high plains", 6f, "river", 5f, "desert", 35f, "taiga", 0f,
                "snowy plains", -5f);
        Map<String, Double> worst = new HashMap<>();
        Map<String, Double> worstWet = new HashMap<>();
        forManyYears(WeatherEvent::defaultMaximum, WARNING, 300, year -> places.forEach((place, average) -> {
            double all = new Field(average, year, false).harvests(false);
            double lost = 1 - new Field(average, year, false).harvests(true) / all;
            double lostWet = 1 - new Field(average, year, true).harvests(true) / all;
            worst.merge(place + " " + year.length(), lost, Math::max);
            worstWet.merge(place + " " + year.length(), lostWet, Math::max);
            boolean exception = place.equals("snowy plains") && year.length() < WeatherEvent.USUAL_SEASON;
            assertTrue(lost <= (exception ? 0.45 : 0.2), () -> place + " loses " + lost + " in " + year);
            assertTrue(lostWet <= lost + 1e-9, () -> place + " loses more with water in " + year);
        }));
        // The worst of these years. A desert only gains, from cooler days. They change if the events, the curve or the model of the field do.
        Map.of(
                        "jungle 36", 0.116,
                        "plains 36", 0.118,
                        "forest 36", 0.112,
                        "high plains 36", 0.110,
                        "river 36", 0.114,
                        "desert 36", -0.012,
                        "taiga 36", 0.126,
                        "snowy plains 36", 0.053,
                        "plains 12", 0.169,
                        "plains 6", 0.195)
                .forEach((place, lost) -> assertEquals(lost, worst.get(place), 0.002, place));
        assertAll(Map.of(
                        "jungle 36", 0.066,
                        "plains 36", 0.069,
                        "taiga 36", 0.041,
                        "snowy plains 36", -0.040,
                        "plains 12", 0.126,
                        "plains 6", 0.169)
                .entrySet()
                .stream()
                .map(wet -> () -> assertEquals(
                        wet.getValue(), worstWet.get(wet.getKey()), 0.002, wet.getKey() + " with water")));
    }

    /** The same in plains without gaps between the rows, where wheat takes twice as long. Only for the usual season. */
    @Test
    void solidFieldLosesAtMostAFifthToo() {
        double[] worst = {0};
        forManyYears(WeatherEvent::defaultMaximum, WARNING, 300, year -> {
            if (year.length() == WeatherEvent.USUAL_SEASON) {
                double all = new Field(11f, year, false, 7.2).harvests(false);
                worst[0] = Math.max(worst[0], 1 - new Field(11f, year, false, 7.2).harvests(true) / all);
            }
        });
        assertEquals(0.167, worst[0], 0.005);
    }

    /** With the limits of presets/evening, a season of 3 days mostly has its event. With the usual ones, there is none. */
    @Test
    void anEveningHasWeather() {
        ToIntFunction<WeatherEvent> limits = type -> switch (type) {
            case LATE_FROST, EARLY_FROST -> 1;
            case HEATWAVE, BLIZZARD, HAIL -> 30;
            case THUNDERSTORM -> 12;
        };
        int worlds = 10_000;
        int heatwaves = 0;
        int blizzards = 0;
        for (int seed = 0; seed < worlds; seed++) {
            heatwaves += has(SeasonPlanner.plan(seed, OVERWORLD, 1, 3, 0, WARNING, limits), WeatherEvent.HEATWAVE);
            blizzards += has(SeasonPlanner.plan(seed, OVERWORLD, 3, 3, 0, WARNING, limits), WeatherEvent.BLIZZARD);
            SeasonSchedule usual = SeasonPlanner.plan(seed, OVERWORLD, 3, 3, 0, WARNING, WeatherEvent::defaultMaximum);
            assertEquals(List.of(), usual.events());
        }
        assertEquals(0.87, heatwaves / (double) worlds, 0.02);
        assertEquals(0.87, blizzards / (double) worlds, 0.02);
    }

    private static int has(SeasonSchedule season, WeatherEvent type) {
        return season.events().stream().anyMatch(event -> event.type() == type) ? 1 : 0;
    }

    /** Plants in all stages at once, as in a field that is harvested and planted again all the time. */
    private static final class Field {
        private static final int STAGES = 7;

        private final float average;
        private final Year year;
        private final boolean wet;
        private final double daysPerHarvest;
        private double[] stages = new double[STAGES];
        private double harvests;

        /** In rows. */
        Field(float average, Year year, boolean wet) {
            this(average, year, wet, 3.6);
        }

        Field(float average, Year year, boolean wet, double daysPerHarvest) {
            this.daysPerHarvest = daysPerHarvest;
            this.average = average;
            this.year = year;
            this.wet = wet;
            Arrays.fill(stages, 1.0 / STAGES);
        }

        double harvests(boolean withEvents) {
            long yearTicks = 4L * year.length() * DAY;
            double time = 0;
            for (PlannedEvent event : withEvents ? year.events() : List.<PlannedEvent>of()) {
                double start = event.start() - year.start();
                double end = event.end() - year.start();
                if (start >= yearTicks) {
                    break;
                }
                float offset =
                        switch (event.type()) {
                            case LATE_FROST, EARLY_FROST -> WeatherEvent.FROST;
                            case HEATWAVE -> WeatherEvent.HEAT;
                            case BLIZZARD -> WeatherEvent.COLD;
                            case HAIL, THUNDERSTORM -> 0f;
                        };
                grow(time, start, 0);
                if (event.type() == WeatherEvent.HAIL && isRainy(event.start())) {
                    // Each plant that falls back a stage has to grow a seventh of a harvest again.
                    harvests -= (1 - stages[0]) / STAGES;
                    double first = stages[0] + stages[1];
                    System.arraycopy(stages, 1, stages, 0, STAGES - 1);
                    stages[STAGES - 1] = 0;
                    stages[0] = first;
                }
                grow(start, end, offset);
                time = end;
            }
            grow(time, yearTicks, 0);
            return harvests;
        }

        private boolean isRainy(long time) {
            long inDay = time % DAY;
            boolean night = inDay >= 13_000 && inDay < 23_000; // as long as nobody sleeps
            double part = (double) (time - year.start()) / (4L * year.length() * DAY);
            double temperature = average + 13 * Math.cos(2 * Math.PI * (part - 0.375)) - (night ? 6 : 0);
            return average < 30 && temperature > 0;
        }

        private void grow(double from, double to, float offset) {
            double yearTicks = 4.0 * year.length() * DAY;
            int steps = (int) Math.ceil((to - from) / Math.min(DAY / 4.0, yearTicks / 200));
            for (int i = 0; i < steps; i++) {
                double part = (from + (i + 0.5) / steps * (to - from)) / yearTicks;
                float temperature = average + offset + 13f * (float) Math.cos(2 * Math.PI * (part - 0.375));
                float harmless = wet && offset == WeatherEvent.HEAT ? offset : 0;
                double grown = new CropPlace(
                                        PlantClimate.USUAL, temperature, CropGrowth.seasonFactor(part), true, harmless)
                                .speed(CropPlace.Protection.OPEN_SKY)
                        * (to - from) / steps / DAY / daysPerHarvest;
                harvests += grown;
                double share = grown * STAGES;
                double last = stages[STAGES - 1];
                for (int stage = STAGES - 1; stage > 0; stage--) {
                    stages[stage] += (stages[stage - 1] - stages[stage]) * share;
                }
                stages[0] += (last - stages[0]) * share;
            }
        }
    }

    /** The table in the wiki. The limits are at least five standard errors, and the seeds are always the same. */
    @Test
    void eventsAreAsFrequentAsPromised() {
        int worlds = 40_000;
        double[][] mean = new double[4][WeatherEvent.values().length];
        int[][] hail = new int[2][7];
        int peacefulSprings = 0;
        int peacefulFalls = 0;
        for (int seed = 0; seed < worlds; seed++) {
            for (int season = 0; season < 4; season++) {
                Map<WeatherEvent, Integer> count = count(plan(seed, 4 + season, 36));
                for (WeatherEvent type : WeatherEvent.values()) {
                    mean[season][type.ordinal()] += count.getOrDefault(type, 0) / (double) worlds;
                }
                if (season < 2) {
                    hail[season][count.getOrDefault(WeatherEvent.HAIL, 0)]++;
                }
                peacefulSprings += season == 0 && count.isEmpty() ? 1 : 0;
                peacefulFalls += season == 2 && !count.containsKey(WeatherEvent.EARLY_FROST) ? 1 : 0;
            }
        }
        assertMean(mean, Season.SPRING, WeatherEvent.LATE_FROST, 0.75);
        assertMean(mean, Season.SPRING, WeatherEvent.HAIL, 3);
        assertMean(mean, Season.SUMMER, WeatherEvent.HAIL, 3);
        assertMean(mean, Season.SUMMER, WeatherEvent.HEATWAVE, 4.5);
        assertMean(mean, Season.SUMMER, WeatherEvent.THUNDERSTORM, 6);
        assertMean(mean, Season.FALL, WeatherEvent.THUNDERSTORM, 4.5);
        assertMean(mean, Season.FALL, WeatherEvent.EARLY_FROST, 0.75);
        assertMean(mean, Season.WINTER, WeatherEvent.BLIZZARD, 6);
        for (int[] numbers : hail) {
            for (int number : numbers) {
                assertEquals(1 / 7.0, number / (double) worlds, 0.01, "0 to 6 hailstorms are equally likely");
            }
        }
        assertEquals(1 / 28.0, peacefulSprings / (double) worlds, 0.01, "springs without any event");
        assertEquals(0.25, peacefulFalls / (double) worlds, 0.015, "falls without a harmful event");
    }

    private static void assertMean(double[][] mean, Season season, WeatherEvent type, double expected) {
        assertEquals(expected, mean[season.ordinal()][type.ordinal()], 0.08, type + " in " + season);
    }

    /**
     * The reason for scaling the numbers: a longer season must not have less weather per day. Between multiples of 12,
     * rounding down costs a little, as the wiki says.
     */
    @Test
    void weatherIsAsFrequentFrom12Days() {
        for (int length : new int[] {12, 13, 15, 17, 24, 36, 41, 48, 100, 365, 1000}) {
            int worlds = Math.max(400, 400_000 / length);
            // Four standard errors. The number for a season varies by two thirds of its average, as 0 to 6 does around 3.
            double noise = 4 * 0.67 / Math.sqrt(worlds);
            double[] perSeason = new double[4];
            int frosts = 0;
            for (int seed = 0; seed < worlds; seed++) {
                for (int season = 0; season < 4; season++) {
                    for (PlannedEvent event : plan(seed, 4 + season, length).events()) {
                        if (event.type() == WeatherEvent.LATE_FROST || event.type() == WeatherEvent.EARLY_FROST) {
                            frosts++;
                        } else {
                            perSeason[season] += 36.0 / length / worlds;
                        }
                    }
                }
            }
            double[] expected = {3, 3 + 4.5 + 6, 4.5, 6};
            for (int season = 0; season < 4; season++) {
                String name = "events per 36 days in season " + season + " of " + length + " days";
                double least = length % 12 == 0 ? 1 : length > 36 ? 0.96 : 0.88;
                double share = perSeason[season] / expected[season];
                assertTrue(share > least - noise && share < 1 + noise, name + ": " + share);
            }
            assertEquals(1.5, frosts / (double) worlds, 0.15, "frosts per year with " + length);
        }
    }

    /** The wiki promises at most 17% fewer events over a year. */
    @Test
    void shortSeasonsLoseOnlyAFewEvents() {
        for (int length = 6; length < 12; length++) {
            int worlds = 5_000;
            int events = 0;
            for (int seed = 0; seed < worlds; seed++) {
                for (int season = 4; season < 8; season++) {
                    for (PlannedEvent event : plan(seed, season, length).events()) {
                        events += event.type().isFrost() ? 0 : 1;
                    }
                }
            }
            double share = events / (double) worlds / (27 * length / 36.0); // 27 per year with 36 days per season
            assertTrue(share > 0.82 && share < 1.01, "with " + length + " days: " + share);
        }
    }

    /** With 72 days, 30 blizzards do not all fit. Fewer have to, and there must be more than with the usual limit. */
    @ParameterizedTest
    @CsvSource({"12, 30, 10, 3.2", "36, 30, 30, 10", "72, 30, 60, 20", "36, 2, 2, 1.9", "72, 2, 4, 3.9", "72, 12, 24, 14.5"})
    void otherLimitsScaleToo(int length, int limit, int most, double least) {
        int worlds = 2_000;
        int greatest = 0;
        double sum = 0;
        for (int seed = 0; seed < worlds; seed++) {
            int number = SeasonPlanner.plan(seed, OVERWORLD, 7, length, 0, WARNING, type -> limit)
                    .events()
                    .size(); // a winter has only blizzards
            greatest = Math.max(greatest, number);
            sum += number;
        }
        assertTrue(greatest <= most, "most blizzards: " + greatest);
        assertTrue(sum / worlds > least, "average: " + sum / worlds);
    }

    /** Nothing harmful comes before day 5. In short seasons that leaves less room, but a frost is placed first. */
    @ParameterizedTest
    @CsvSource({"36, 9, 18", "12, 4, 6"})
    void firstSpringHasAFrostAsOftenAsOthers(int length, int firstDay, int lastDay) {
        int worlds = 40_000;
        int frosts = 0;
        long earliest = Long.MAX_VALUE;
        long latest = 0;
        for (int seed = 0; seed < worlds; seed++) {
            for (PlannedEvent event : plan(seed, 0, length).events()) {
                if (event.type() == WeatherEvent.LATE_FROST) {
                    frosts++;
                    earliest = Math.min(earliest, event.start());
                    latest = Math.max(latest, event.end());
                }
            }
        }
        assertEquals(0.75, frosts / (double) worlds, 0.015);
        assertTrue(earliest >= firstDay * DAY && earliest < firstDay * DAY + 100, "earliest start " + earliest);
        assertTrue(latest <= lastDay * DAY && latest > lastDay * DAY - 100, "latest end " + latest);
    }

    /** Whatever day the calendar starts on, also the last one of a season. */
    @Test
    void newWorldIsPeacefulForFourDays() {
        for (int length : new int[] {1, 2, 5, 12, 36, 100}) {
            Map<Season, Long> earliest = new EnumMap<>(Season.class);
            for (int startDay = 0; startDay < 4 * length; startDay += Math.max(1, length / 6)) {
                long start = startDay * DAY;
                for (int seed = 0; seed < 200; seed++) {
                    for (int season = startDay / length; season < 8; season++) {
                        for (PlannedEvent event : SeasonPlanner.plan(
                                        seed, OVERWORLD, season, length, start, WARNING, type -> type.isFrost() ? 1 : 30)
                                .events()) {
                            if (event.type().isHarmful()) {
                                assertTrue(event.start() >= start + 4 * DAY, event + " after a start at " + start);
                                earliest.merge(Season.ofIndex(startDay / length), event.start() - start, Math::min);
                            }
                        }
                    }
                }
            }
            // No longer than needed, except in fall, which has only a frost.
            if (length == 36) {
                for (Season season : List.of(Season.SPRING, Season.SUMMER, Season.WINTER)) {
                    assertTrue(earliest.get(season) < 5 * DAY, season + ": " + earliest);
                }
            }
        }
    }

    /** A command can move the date back to a season before the start, which must not be peaceful for months. */
    @Test
    void startOnlyMattersInTheFirstDays() {
        for (int seed = 0; seed < 500; seed++) {
            for (int season = 1; season < 3; season++) {
                assertEquals(
                        plan(seed, season, 36).events(),
                        SeasonPlanner.plan(
                                        seed, OVERWORLD, season, 36, 3 * 36 * DAY, WARNING, WeatherEvent::defaultMaximum)
                                .events());
            }
            for (int season = 1; season < 4; season++) {
                assertEquals(
                        plan(seed, season, 36).events(),
                        SeasonPlanner.plan(seed, OVERWORLD, season, 36, 18 * DAY, WARNING, WeatherEvent::defaultMaximum)
                                .events());
            }
        }
    }

    /** Otherwise a window that is too small would not be noticed. */
    @Test
    void eventsUseTheirWholeWindow() {
        Map<WeatherEvent, long[]> range = new EnumMap<>(WeatherEvent.class);
        for (int seed = 0; seed < 20_000; seed++) {
            for (int season = 4; season < 8; season++) {
                for (PlannedEvent event : plan(seed, season, 36).events()) {
                    long[] days = range.computeIfAbsent(event.type(), type -> new long[] {Long.MAX_VALUE, 0});
                    days[0] = Math.min(days[0], event.start() - season * 36 * DAY);
                    days[1] = Math.max(days[1], event.end() - season * 36 * DAY);
                }
            }
        }
        long afterCalmDay = DAY + WARNING;
        assertRange(range, WeatherEvent.LATE_FROST, 9 * DAY, 18 * DAY);
        assertRange(range, WeatherEvent.EARLY_FROST, 15 * DAY, 27 * DAY);
        assertRange(range, WeatherEvent.HEATWAVE, afterCalmDay, 36 * DAY);
        assertRange(range, WeatherEvent.BLIZZARD, afterCalmDay, 36 * DAY);
        assertRange(range, WeatherEvent.HAIL, afterCalmDay, 36 * DAY);
        assertRange(range, WeatherEvent.THUNDERSTORM, WARNING, 36 * DAY);
    }

    private static void assertRange(Map<WeatherEvent, long[]> range, WeatherEvent type, long first, long last) {
        assertEquals(first, range.get(type)[0], 250, "first start of " + type);
        assertEquals(last, range.get(type)[1], 250, "last end of " + type);
    }

    @ParameterizedTest
    @CsvSource({
        "1, ''",
        "2, 'EARLY_FROST'",
        "3, 'LATE_FROST, EARLY_FROST'",
        "4, 'LATE_FROST, EARLY_FROST, BLIZZARD, THUNDERSTORM'",
        "5, 'LATE_FROST, EARLY_FROST, BLIZZARD, THUNDERSTORM'",
        "6, 'LATE_FROST, EARLY_FROST, HEATWAVE, BLIZZARD, HAIL, THUNDERSTORM'",
        "1000, 'LATE_FROST, EARLY_FROST, HEATWAVE, BLIZZARD, HAIL, THUNDERSTORM'",
    })
    void shortSeasonsHaveFewerKindsOfEvents(int length, String expected) {
        // A limit of 1 means fewer events than the default, but not other kinds.
        for (int limit : new int[] {1, 9}) {
            Map<WeatherEvent, Integer> seen = new EnumMap<>(WeatherEvent.class);
            for (int seed = 0; seed < Math.min(2_000, 24_000 / length); seed++) {
                for (int season = 4; season < 8; season++) {
                    Map<WeatherEvent, Integer> count = count(SeasonPlanner.plan(
                            seed, OVERWORLD, season, length, 0, WARNING, type -> Math.min(limit, type.defaultMaximum())));
                    count.forEach((type, number) -> seen.merge(type, number, Math::max));
                }
            }
            assertEquals(expected, seen.keySet().stream().map(Enum::name).collect(Collectors.joining(", ")));
            int most = Math.max(1, length / 36);
            assertTrue(limit > 1 || seen.values().stream().allMatch(number -> number <= most), "limit of 1");
        }
    }

    @Test
    void zeroSwitchesAnEventOff() {
        for (WeatherEvent off : WeatherEvent.values()) {
            forManyYears(type -> type == off ? 0 : type.defaultMaximum(), WARNING, 20, year -> assertTrue(
                    year.events().stream().noneMatch(event -> event.type() == off), year::toString));
        }
    }

    @Test
    void planDependsOnWorldDimensionYearAndSeason() {
        String plan = describe(plan(42, 5, 12));
        assertEquals(plan, describe(plan(42, 5, 12)));
        assertNotEquals(plan, describe(plan(43, 5, 12)));
        assertNotEquals(
                plan,
                describe(SeasonPlanner.plan(42, "other:world", 5, 12, 0, WARNING, WeatherEvent::defaultMaximum)));
        // Also relative to the start of the season, in the same season of the next year.
        assertNotEquals(relative(plan(42, 5, 12)), relative(plan(42, 9, 12)));
    }

    /** One world over many years must be as varied as many worlds, without a pattern from year to year. */
    @Test
    void yearsOfOneWorldAreIndependent() {
        int years = 40_000;
        int frosts = 0;
        int inARow = 0;
        int hailWithFrost = 0;
        boolean before = false;
        for (int year = 1; year <= years; year++) {
            Map<WeatherEvent, Integer> count = count(plan(42, 4L * year, 12));
            boolean frost = count.containsKey(WeatherEvent.LATE_FROST);
            frosts += frost ? 1 : 0;
            inARow += frost && before ? 1 : 0;
            hailWithFrost += frost ? count.getOrDefault(WeatherEvent.HAIL, 0) : 0;
            before = frost;
        }
        assertEquals(0.75, frosts / (double) years, 0.015);
        assertEquals(0.75 * 0.75, inARow / (double) years, 0.015, "frosts in two years in a row");
        assertEquals(1, hailWithFrost / (double) frosts, 0.03, "hailstorms do not depend on the frost");
    }

    /**
     * Calculated with a second implementation in another language. If this fails, the algorithm has changed: worlds keep
     * the saved plan of their current season, but all later seasons will be different.
     */
    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {
                "0 | 36 | hail:231425-233825-238621 hail:389352-391752-395359"
                        + " hail:452439-454839-458372 hail:487320-489720-493329 hail:520102-522502-525133"
                        + " hail:670948-673348-676217",
                "1 | 36 | hail:932781-935181-939131 hail:970044-972444-975923"
                        + " heatwave:1002232-1004632-1039334 thunderstorm:1040993-1043393-1052760"
                        + " heatwave:1068787-1071187-1098216 hail:1163494-1165894-1170282"
                        + " thunderstorm:1182774-1185174-1193140 thunderstorm:1206004-1208404-1214577"
                        + " heatwave:1272307-1274707-1304172 heatwave:1329464-1331864-1360018"
                        + " thunderstorm:1391331-1393731-1399984 heatwave:1422087-1424487-1453494"
                        + " thunderstorm:1460277-1462677-1470087 heatwave:1637959-1640359-1672568"
                        + " thunderstorm:1686313-1688713-1699919",
                "2 | 36 | thunderstorm:1815025-1817425-1826908 early_frost:2127089-2129489-2153489"
                        + " thunderstorm:2175469-2177869-2187668 thunderstorm:2429359-2431759-2440615"
                        + " thunderstorm:2442207-2444607-2455098",
                "3 | 36 | blizzard:2672103-2674503-2697568 blizzard:2726062-2728462-2742123"
                        + " blizzard:2775159-2777559-2797318 blizzard:2833629-2836029-2859245"
                        + " blizzard:2923551-2925951-2948432 blizzard:3027687-3030087-3051900"
                        + " blizzard:3229149-3231549-3251693 blizzard:3333739-3336139-3351145"
                        + " blizzard:3393040-3395440-3411617",
                "4 | 36 | hail:3557297-3559697-3562667 hail:3629372-3631772-3636191"
                        + " late_frost:3830416-3832816-3856816 hail:4107827-4110227-4113854",
                "0 | 12 | hail:192865-195265-198874 hail:224722-227122-229753",
                "1 | 12 | heatwave:327271-329671-357825 heatwave:446241-448641-475670"
                        + " thunderstorm:517180-519580-530786 thunderstorm:539040-541440-550807"
                        + " hail:553840-556240-560190",
                "1 | 7 | heatwave:240470-242870-263870 thunderstorm:279200-281600-290967"
                        + " hail:314362-316762-320712",
            })
    void knownPlans(int season, int length, String expected) {
        assertEquals(expected, describe(plan(42, season, length)));
    }

    /** The first four seasons and those of a late year, of many worlds and with all season lengths. */
    private static void forManyYears(
            ToIntFunction<WeatherEvent> maximum, int warning, int worlds, Consumer<Year> check) {
        for (int length : LENGTHS) {
            // Long seasons have hundreds of events each, and each of them is compared with all others.
            int seeds = Math.max(5, Math.min(worlds, worlds * 2_000 / (length * length)));
            for (int seed = 0; seed < seeds; seed++) {
                for (long firstSeason : new long[] {0, 4, 4_000_000}) {
                    List<SeasonSchedule> seasons = new ArrayList<>();
                    // One more, to see the change of year.
                    for (int season = 0; season < 5; season++) {
                        seasons.add(SeasonPlanner.plan(
                                seed, OVERWORLD, firstSeason + season, length, 0, warning, maximum));
                    }
                    check.accept(new Year(seed, length, firstSeason * length * DAY, seasons));
                }
            }
        }
    }

    private record Year(int seed, int length, long start, List<SeasonSchedule> seasons) {
        List<PlannedEvent> events() {
            return seasons.stream().flatMap(season -> season.events().stream()).toList();
        }
    }

    private static SeasonSchedule plan(long seed, long season, int length) {
        return SeasonPlanner.plan(seed, OVERWORLD, season, length, 0, WARNING, WeatherEvent::defaultMaximum);
    }

    private static Map<WeatherEvent, Integer> count(SeasonSchedule season) {
        Map<WeatherEvent, Integer> count = new EnumMap<>(WeatherEvent.class);
        season.events().forEach(event -> count.merge(event.type(), 1, Integer::sum));
        return count;
    }

    private static String describe(SeasonSchedule season) {
        return season.events().stream()
                .map(event -> event.type().id() + ":" + event.warning() + "-" + event.start() + "-" + event.end())
                .collect(Collectors.joining(" "));
    }

    private static List<Long> relative(SeasonSchedule season) {
        return season.events().stream()
                .map(event -> event.start() - season.seasonIndex() * season.seasonLength() * DAY)
                .toList();
    }
}
