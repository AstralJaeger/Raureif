package io.github.astraljaeger.raureif.wetter.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** What a client makes of the event that the server has sent. */
class EventNoticeTest {
    /** Also for a server that has been running for years, and after commands that moved the calendar far ahead. */
    @ParameterizedTest
    @ValueSource(longs = {0, 1_000, 5_000_000_000L, 4_000_000_000_000_000_000L, -50_000})
    void countsDownToTheStartAndThenToTheEnd(long start) {
        EventNotice hail = new EventNotice(WeatherEvent.HAIL, start, start + 3_000);
        assertEquals(120, hail.secondsLeft(start - 2_400));
        assertEquals(120, hail.secondsLeft(start - 2_381));
        assertEquals(119, hail.secondsLeft(start - 2_380));
        assertEquals(1, hail.secondsLeft(start - 1), "never 0 before the start");
        assertEquals(150, hail.secondsLeft(start));
        assertEquals(1, hail.secondsLeft(start + 2_999));
        assertEquals(0, hail.secondsLeft(start + 3_000));
        assertEquals(0, hail.secondsLeft(start + 9_000));

        assertFalse(hail.isRunning(start - 1));
        assertTrue(hail.isRunning(start));
        assertTrue(hail.isRunning(start + 2_999));
        assertFalse(hail.isRunning(start + 3_000));
        assertFalse(hail.isOver(start + 2_999));
        assertTrue(hail.isOver(start + 3_000));
    }

    @ParameterizedTest
    @CsvSource({"0, 0:00", "1, 0:01", "59, 0:59", "60, 1:00", "65, 1:05", "120, 2:00", "1800, 30:00", "7265, 121:05"})
    void clock(long seconds, String expected) {
        assertEquals(expected, EventNotice.clock(seconds));
    }

    @Test
    void eventDisappearsByItself() {
        EventDisplay display = new EventDisplay();
        assertNull(display.current(0));
        assertNull(display.takeNew(0));
        EventNotice hail = new EventNotice(WeatherEvent.HAIL, 100, 200);
        display.show(hail);
        assertSame(hail, display.current(0));
        assertSame(hail, display.current(199));
        assertNull(display.current(200));
        display.show(null);
        assertNull(display.current(0), "cancelled");
    }

    /** At 10 ticks per second, the client runs 20 ticks ahead of 10 and is then set back. */
    @Test
    void timeLeftNeverJumpsBackOnASlowServer() {
        for (int offset = 0; offset < 20; offset++) {
            EventDisplay display = new EventDisplay();
            EventNotice hail = new EventNotice(WeatherEvent.HAIL, 100 + offset, 200 + offset);
            display.show(hail);
            long last = Long.MAX_VALUE;
            boolean running = false;
            for (int server = 0; server < 190; server += 10) {
                for (int client = server; client < server + 20; client++) {
                    long now = display.now(client);
                    assertTrue(now >= client && now < server + 20, "at most one second ahead");
                    if (!running && hail.isRunning(now)) {
                        running = true;
                        last = Long.MAX_VALUE;
                    }
                    assertEquals(running, now >= hail.start(), "back to the warning at " + client);
                    assertTrue(hail.secondsLeft(now) <= last, "seconds at " + client);
                    last = hail.secondsLeft(now);
                }
            }
        }
        // After a hang of a minute, the client must not wait until the server has caught up.
        EventDisplay hung = new EventDisplay();
        EventNotice storm = new EventNotice(WeatherEvent.THUNDERSTORM, 1_800, 7_800);
        hung.show(storm);
        assertEquals(90, storm.secondsLeft(hung.now(0)));
        assertEquals(30, storm.secondsLeft(hung.now(1_200)));
        assertEquals(90, storm.secondsLeft(hung.now(1)));
        assertNull(hung.current(hung.now(8_000)), "over during the hang");
        assertSame(storm, hung.current(hung.now(2_000)), "still running after the hang");

        // If the game time itself is changed, the server sends the event again.
        EventDisplay display = new EventDisplay();
        display.show(new EventNotice(WeatherEvent.HAIL, 5_000, 6_000));
        assertEquals(4_000, display.now(4_000));
        display.show(new EventNotice(WeatherEvent.HAIL, 1_020, 2_020));
        assertEquals(20, display.now(20));
    }

    @Test
    void eachEventIsAnnouncedOnce() {
        EventDisplay display = new EventDisplay();
        EventNotice hail = new EventNotice(WeatherEvent.HAIL, 100, 200);
        display.show(hail);
        assertSame(hail, display.takeNew(0));
        assertNull(display.takeNew(1), "once");
        assertNull(display.takeNew(100), "not again when it starts");

        display.show(null);
        assertNull(display.takeNew(101));
        display.show(hail);
        assertNull(display.takeNew(102), "after a trip to another dimension");
        display.show(new EventNotice(WeatherEvent.HAIL, 100, 150));
        assertNull(display.takeNew(103), "with another end");

        display.show(new EventNotice(WeatherEvent.HAIL, 500, 600));
        assertNotNull(display.takeNew(104), "the next one of the same kind");
        display.show(new EventNotice(WeatherEvent.THUNDERSTORM, 500, 600));
        assertNotNull(display.takeNew(105), "another kind at the same time");
        display.show(new EventNotice(WeatherEvent.HAIL, 700, 800));
        assertNull(display.takeNew(800), "already over");

        display.show(hail);
        display.clear();
        assertNull(display.current(110), "from another world");
        display.show(hail);
        assertNotNull(display.takeNew(110), "in another world");
    }
}
