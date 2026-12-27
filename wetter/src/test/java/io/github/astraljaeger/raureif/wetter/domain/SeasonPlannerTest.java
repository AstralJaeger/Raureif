package io.github.astraljaeger.raureif.wetter.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.EnumMap;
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
        1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 17, 20, 24, 30, 48, 100, 365, 1000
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
            forManyYears(type -> type.isFrost() ? 1 : 10, warning, 500, year -> assertDistances(year, warning));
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
            long day = year.length() * DAY / 12; // a twelfth of the season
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
                    // From the start of day 4 to the end of day 6, and from the start of day 6 to the end of day 9.
                    int[] window =
                            switch (event.type()) {
                                case LATE_FROST -> new int[] {3, 6};
                                case EARLY_FROST -> new int[] {5, 9};
                                default -> new int[] {0, 12};
                            };
                    assertTrue(event.start() >= start + window[0] * day, year::toString);
                    assertTrue(event.end() <= start + window[1] * day, year::toString);
                    assertTrue(event.warning() >= start, year::toString);
                }
            }
        });
    }

    @Test
    void numbersAndDurationsStayWithinTheirLimits() {
        forManyYears(WeatherEvent::defaultMaximum, WARNING, 2_000, year -> {
            boolean usual = year.length() >= 12;
            for (SeasonSchedule season : year.seasons()) {
                for (Map.Entry<WeatherEvent, Integer> entry : count(season).entrySet()) {
                    int most =
                            switch (entry.getKey()) {
                                case LATE_FROST, EARLY_FROST -> 1;
                                case HEATWAVE, HAIL -> usual ? 2 : 2 * year.length() / 12;
                                case BLIZZARD, THUNDERSTORM -> usual ? 3 : 3 * year.length() / 12;
                            };
                    assertTrue(entry.getValue() <= most, year::toString);
                }
                for (PlannedEvent event : season.events()) {
                    double minutes = (event.end() - event.start()) / (double) MINUTE;
                    double scale = Math.min(1, year.length() / 12.0);
                    double[] range =
                            switch (event.type()) {
                                case LATE_FROST, EARLY_FROST -> new double[] {20 * scale, 20 * scale};
                                case HEATWAVE -> new double[] {20 * scale, 30 * scale};
                                case BLIZZARD -> new double[] {10 * scale, 20 * scale};
                                case HAIL -> new double[] {2, 4};
                                case THUNDERSTORM -> new double[] {5, 10};
                            };
                    assertTrue(minutes >= range[0] - 1e-9 && minutes <= range[1] + 1e-9, year::toString);
                }
            }
        });
    }

    /**
     * WEA-4 for wheat in rows without a roof: 7 stages, each with a chance of 1 in 3 per random tick, which comes every
     * 4096 / 3 ticks. Walks through the season. Crops grow during warnings, calm days, heatwaves and thunderstorms, stand
     * still during a frost, and lose one stage in each hailstorm.
     */
    @Test
    void farmLosesAtMostAFifthOfTheSeason() {
        double[] worst = new double[4];
        forManyYears(WeatherEvent::defaultMaximum, WARNING, 2_000, year -> {
            for (int season = 0; season < 3; season++) {
                double stagesPerTick = CropGrowth.chance(Season.values()[season].cropSpeed(), 3f) / 4096;
                long from = year.start() + season * year.length() * DAY;
                long end = from + year.length() * DAY;
                double undisturbed = (end - from) * stagesPerTick;
                double grown = 0;
                for (PlannedEvent event : year.seasons().get(season).events()) {
                    boolean frost = event.type() == WeatherEvent.LATE_FROST || event.type() == WeatherEvent.EARLY_FROST;
                    grown += ((frost ? event.start() : event.end()) - from) * stagesPerTick;
                    grown -= event.type() == WeatherEvent.HAIL ? 1 : 0;
                    from = event.end();
                }
                grown += (end - from) * stagesPerTick;
                double lost = 1 - grown / undisturbed;
                assertTrue(lost <= 0.2, () -> lost + " in " + year);
                if (year.length() == 12) {
                    worst[season] = Math.max(worst[season], lost);
                }
            }
        });
        assertEquals(0.154, worst[0], 0.002, "two hailstorms and a frost in spring");
        assertEquals(0.085, worst[1], 0.002, "two hailstorms in summer");
        assertEquals(0.083, worst[2], 0.002, "a frost in fall");
    }

    /** The table in the README. The limits are at least five standard errors, and the seeds are always the same. */
    @Test
    void eventsAreAsFrequentAsPromised() {
        int worlds = 40_000;
        double[][] mean = new double[4][WeatherEvent.values().length];
        int[][] hail = new int[2][3];
        int peacefulSprings = 0;
        int peacefulFalls = 0;
        for (int seed = 0; seed < worlds; seed++) {
            for (int season = 0; season < 4; season++) {
                Map<WeatherEvent, Integer> count = count(plan(seed, 4 + season, 12));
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
        assertMean(mean, Season.SPRING, WeatherEvent.HAIL, 1);
        assertMean(mean, Season.SUMMER, WeatherEvent.HAIL, 1);
        assertMean(mean, Season.SUMMER, WeatherEvent.HEATWAVE, 1.5);
        assertMean(mean, Season.SUMMER, WeatherEvent.THUNDERSTORM, 2);
        assertMean(mean, Season.FALL, WeatherEvent.THUNDERSTORM, 1.5);
        assertMean(mean, Season.FALL, WeatherEvent.EARLY_FROST, 0.75);
        assertMean(mean, Season.WINTER, WeatherEvent.BLIZZARD, 2);
        for (int[] numbers : hail) {
            for (int number : numbers) {
                assertEquals(1 / 3.0, number / (double) worlds, 0.015, "0, 1 and 2 hailstorms are equally likely");
            }
        }
        assertEquals(1 / 12.0, peacefulSprings / (double) worlds, 0.01, "springs without any event");
        assertEquals(0.25, peacefulFalls / (double) worlds, 0.015, "falls without a harmful event");
    }

    private static void assertMean(double[][] mean, Season season, WeatherEvent type, double expected) {
        assertEquals(expected, mean[season.ordinal()][type.ordinal()], 0.03, type + " in " + season);
    }

    /** Only days 5 and 6 are left for it, but a frost finds its place before all other events. */
    @Test
    void firstSpringHasAFrostAsOftenAsOthers() {
        int worlds = 40_000;
        int frosts = 0;
        long earliest = Long.MAX_VALUE;
        long latest = 0;
        for (int seed = 0; seed < worlds; seed++) {
            for (PlannedEvent event : plan(seed, 0, 12).events()) {
                if (event.type() == WeatherEvent.LATE_FROST) {
                    frosts++;
                    earliest = Math.min(earliest, event.start());
                    latest = Math.max(latest, event.end());
                }
            }
        }
        assertEquals(0.75, frosts / (double) worlds, 0.015);
        assertTrue(earliest >= 4 * DAY && earliest < 4 * DAY + 100, "earliest start " + earliest);
        assertTrue(latest <= 6 * DAY && latest > 6 * DAY - 100, "latest end " + latest);
    }

    /** Otherwise a window that is too small would not be noticed. */
    @Test
    void eventsUseTheirWholeWindow() {
        Map<WeatherEvent, long[]> range = new EnumMap<>(WeatherEvent.class);
        for (int seed = 0; seed < 20_000; seed++) {
            for (int season = 4; season < 8; season++) {
                for (PlannedEvent event : plan(seed, season, 12).events()) {
                    long[] days = range.computeIfAbsent(event.type(), type -> new long[] {Long.MAX_VALUE, 0});
                    days[0] = Math.min(days[0], event.start() - season * 12 * DAY);
                    days[1] = Math.max(days[1], event.end() - season * 12 * DAY);
                }
            }
        }
        long afterCalmDay = DAY + WARNING;
        assertRange(range, WeatherEvent.LATE_FROST, 3 * DAY, 6 * DAY);
        assertRange(range, WeatherEvent.EARLY_FROST, 5 * DAY, 9 * DAY);
        assertRange(range, WeatherEvent.HEATWAVE, afterCalmDay, 12 * DAY);
        assertRange(range, WeatherEvent.BLIZZARD, afterCalmDay, 12 * DAY);
        assertRange(range, WeatherEvent.HAIL, afterCalmDay, 12 * DAY);
        assertRange(range, WeatherEvent.THUNDERSTORM, WARNING, 12 * DAY);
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
        // A limit of 1 means fewer events, but not other kinds.
        for (int limit : new int[] {1, 10}) {
            Map<WeatherEvent, Integer> seen = new EnumMap<>(WeatherEvent.class);
            for (int seed = 0; seed < 2_000; seed++) {
                for (int season = 4; season < 8; season++) {
                    Map<WeatherEvent, Integer> count = count(SeasonPlanner.plan(
                            seed, OVERWORLD, season, length, WARNING, type -> Math.min(limit, type.defaultMaximum())));
                    count.forEach((type, number) -> seen.merge(type, number, Math::max));
                }
            }
            assertEquals(expected, seen.keySet().stream().map(Enum::name).collect(Collectors.joining(", ")));
            assertTrue(limit > 1 || seen.values().stream().allMatch(number -> number == 1), "limit of 1");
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
                describe(SeasonPlanner.plan(42, "other:world", 5, 12, WARNING, WeatherEvent::defaultMaximum)));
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
                "0 | 12 | hail:108630-111030-113951",
                "1 | 12 | thunderstorm:316664-319064-330103 hail:349855-352255-356578"
                        + " hail:385461-387861-392608 heatwave:425748-428148-460297"
                        + " thunderstorm:501605-504005-514860 heatwave:523522-525922-557671",
                "2 | 12 | early_frost:748905-751305-775305",
                "3 | 12 | blizzard:899708-902108-916709 blizzard:949408-951808-967975",
                "4 | 12 | late_frost:1252411-1254811-1278811",
                "1 | 1000 | hail:27309972-27312372-27317119 thunderstorm:28008217-28010617-28021656"
                        + " hail:31770869-31773269-31777592 heatwave:38207780-38210180-38241929"
                        + " thunderstorm:41816647-41819047-41829902 heatwave:46060452-46062852-46095001",
            })
    void knownPlans(int season, int length, String expected) {
        assertEquals(expected, describe(plan(42, season, length)));
    }

    /** The first four seasons and those of a late year, of many worlds and with all season lengths. */
    private static void forManyYears(
            ToIntFunction<WeatherEvent> maximum, int warning, int worlds, Consumer<Year> check) {
        for (int length : LENGTHS) {
            for (int seed = 0; seed < worlds; seed++) {
                for (long firstSeason : new long[] {0, 4, 4_000_000}) {
                    List<SeasonSchedule> seasons = new ArrayList<>();
                    // One more, to see the change of year.
                    for (int season = 0; season < 5; season++) {
                        seasons.add(SeasonPlanner.plan(
                                seed, OVERWORLD, firstSeason + season, length, warning, maximum));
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
        return SeasonPlanner.plan(seed, OVERWORLD, season, length, WARNING, WeatherEvent::defaultMaximum);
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
