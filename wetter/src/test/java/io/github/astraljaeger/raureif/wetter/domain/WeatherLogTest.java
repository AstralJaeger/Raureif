package io.github.astraljaeger.raureif.wetter.domain;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class WeatherLogTest {
    private static final long DAY = 24_000;

    /** Marks everything that is not written down. */
    private static final PastWeather UNKNOWN = (from, to, visitor) -> visitor.accept(-from, -to, false, Falling.NOTHING);

    @Test
    void remembersEveryChange() {
        WeatherLog log = new WeatherLog(1);
        for (long time = 100; time < 1_000; time++) {
            log.record(time, 36, time >= 400 && time < 700, wet(time >= 600 && time < 900));
        }
        assertEquals(
                List.of("-50 -100", "100 400", "400 600 night", "600 700 night wet", "700 900 wet", "900 1000"),
                visit(log, 50, 1_000));
        assertEquals(List.of("650 700 night wet", "700 750 wet"), visit(log, 650, 750));
        assertEquals(List.of(), visit(log, 500, 500));
        assertEquals(5, log.entries().length, "one entry for each change");
    }

    @Test
    void emptyLogKnowsNothing() {
        assertEquals(List.of("-10 -20"), visit(new WeatherLog(1), 10, 20));
    }

    /** During a pause the calendar stands still, but players can sleep or use commands. */
    @Test
    void lastWordCountsWhileTheCalendarStandsStill() {
        WeatherLog log = new WeatherLog(1);
        log.record(10, 36, false, Falling.NOTHING);
        log.record(11, 36, true, Falling.USUAL);
        log.record(11, 36, true, Falling.NOTHING);
        log.record(11, 36, false, Falling.NOTHING);
        log.record(12, 36, false, Falling.NOTHING);
        assertEquals(List.of("10 13"), visit(log, 10, 13));
        assertEquals(1, log.entries().length);
    }

    @Test
    void jumpForwardIsAGap() {
        WeatherLog log = new WeatherLog(1);
        log.record(10, 36, false, Falling.USUAL);
        int era = log.era();
        log.record(5_000, 36, false, Falling.USUAL);
        assertEquals(era, log.era());
        assertEquals(List.of("10 11 wet", "-11 -5000", "5000 5001 wet"), visit(log, 10, 5_001));
    }

    @Test
    void jumpBackAndNewLengthBeginANewEra() {
        WeatherLog log = new WeatherLog(1);
        log.record(5_000, 36, false, Falling.USUAL);
        int first = log.era();
        log.record(4_000, 36, true, Falling.NOTHING);
        int second = log.era();
        assertNotEquals(first, second);
        assertEquals(List.of("-3000 -4000", "4000 4001 night"), visit(log, 3_000, 4_001));
        log.record(4_001, 12, true, Falling.NOTHING);
        assertNotEquals(second, log.era());
        assertEquals(12, log.seasonLength());
        assertEquals(List.of("-4000 -4001", "4001 4002 night"), visit(log, 4_000, 4_002));
    }

    @Test
    void staysSmall() {
        WeatherLog log = new WeatherLog(1);
        // Four changes a day for five years.
        for (long time = 0; time < 720 * DAY; time += 6_000) {
            log.record(time, 36, time / 6_000 % 2 == 0, Falling.USUAL);
            log.record(time + 1, 36, time / 6_000 % 2 == 0, Falling.USUAL);
        }
        assertTrue(log.entries().length <= 2 * 4 * WeatherLog.DAYS + 2, "entries: " + log.entries().length);
        long now = log.last();
        long oldest = now - WeatherLog.DAYS * DAY;
        assertTrue(visit(log, oldest, now).getFirst().startsWith(oldest + " "), "must know the last 144 days");

        // Something changes the weather in every tick.
        for (long time = now + 1; time < now + 50_000; time++) {
            log.record(time, 36, false, wet(time % 2 == 0));
        }
        assertEquals(WeatherLog.MOST_ENTRIES, log.entries().length);
        WeatherLog.restore(WeatherLog.FORMAT, 1, 36, log.last(), log.entries());
    }

    @Test
    void survivesSaving() {
        WeatherLog log = new WeatherLog(7);
        log.record(10, 36, false, Falling.USUAL);
        log.record(500, 36, true, Falling.NOTHING);
        WeatherLog loaded = WeatherLog.restore(WeatherLog.FORMAT, log.era(), log.seasonLength(), log.last(), log.entries());
        assertEquals(log.era(), loaded.era());
        assertEquals(visit(log, 0, 600), visit(loaded, 0, 600));
        loaded.record(501, 36, true, Falling.NOTHING);
        assertEquals(log.era(), loaded.era());
        assertArrayEquals(log.entries(), loaded.entries());
    }

    @Test
    void refusesNonsense() {
        long[] good = {10L << 4 | 1, 20L << 4 | 2};
        assertEquals(2, WeatherLog.restore(WeatherLog.FORMAT, 1, 36, 20, good).entries().length);
        assertThrows(IllegalArgumentException.class, () -> WeatherLog.restore(WeatherLog.FORMAT, 1, 36, 19, good));
        assertThrows(IllegalArgumentException.class, () -> WeatherLog.restore(WeatherLog.FORMAT, 1, 0, 20, good));
        assertThrows(IllegalArgumentException.class, () -> WeatherLog.restore(WeatherLog.FORMAT, 1, 36, 20, new long[0]));
        for (long[] bad : List.of(
                new long[] {20L << 4, 10L << 4},
                new long[] {10L << 4, 10L << 4 | 1},
                new long[] {-5},
                new long[] {10L << 4 | 7},
                new long[] {10L << 4 | 8},
                new long[] {10L << 4 | 12},
                new long[WeatherLog.MOST_ENTRIES + 1])) {
            assertThrows(IllegalArgumentException.class, () -> WeatherLog.restore(WeatherLog.FORMAT, 1, 36, 20, bad));
        }
        for (int format : new int[] {0, WeatherLog.FORMAT + 1}) {
            assertThrows(IllegalArgumentException.class, () -> WeatherLog.restore(format, 1, 36, 20, good));
        }
    }

    /** The numbers are written out, because the code that has saved them is gone. */
    @Test
    void readsLogsFromBeforeBlizzards() {
        long[] old = {800, 3_201, 4_803, 5_602, 7_200, 8_004};
        WeatherLog log = WeatherLog.restore(1, 7, 36, 1_100, old);
        assertEquals(7, log.era());
        assertEquals(
                List.of("100 400", "400 600 night", "600 700 night wet", "700 900 wet", "900 1000", "-1000 -1100"),
                visit(log, 100, 1_100));
        log.record(1_101, 36, false, Falling.HEAVY);
        WeatherLog saved = WeatherLog.restore(WeatherLog.FORMAT, 7, 36, log.last(), log.entries());
        assertEquals(List.of("700 900 wet", "900 1000", "-1000 -1101", "1101 1200 blizzard"), visit(saved, 700, 1_200));
        assertArrayEquals(new long[] {800, 3_201, 4_803, 5_602, 7_200, 8_004}, old, "must not change the saved data");
        assertThrows(IllegalArgumentException.class, () -> WeatherLog.restore(1, 7, 36, 1_100, new long[] {807}));
    }

    @Test
    void remembersBlizzards() {
        WeatherLog log = new WeatherLog(1);
        for (long time = 0; time < 100; time++) {
            log.record(time, 36, time >= 50, time < 20 ? Falling.USUAL : time < 70 ? Falling.HEAVY : Falling.NOTHING);
        }
        assertEquals(
                List.of("0 20 wet", "20 50 blizzard", "50 70 night blizzard", "70 100 night"), visit(log, 0, 100));
    }

    private static Falling wet(boolean wet) {
        return wet ? Falling.USUAL : Falling.NOTHING;
    }

    private static List<String> visit(WeatherLog log, long from, long to) {
        List<String> parts = new ArrayList<>();
        log.orElse(UNKNOWN)
                .visit(from, to, (start, end, night, falling) ->
                        parts.add(start + " " + end + (night ? " night" : "") + switch (falling) {
                            case NOTHING -> "";
                            case USUAL -> " wet";
                            case HEAVY -> " blizzard";
                        }));
        return parts;
    }
}
