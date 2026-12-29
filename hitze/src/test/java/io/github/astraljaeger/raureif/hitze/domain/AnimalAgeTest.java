package io.github.astraljaeger.raureif.hitze.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class AnimalAgeTest {
    @ParameterizedTest
    @CsvSource({"1, 0", "1.1, 80", "1.25, 200", "1.5, 400", "1.7, 560", "2, 800", "4, 2400"})
    void wholeTicksAreTheSameEachTime(double speed, int expected) {
        for (int look = 0; look < 10_000; look++) {
            assertEquals(expected, AnimalAge.extraTicks(look, speed), "look " + look);
        }
    }

    /** Wherever it starts, because the number of the look depends on the animal. */
    @ParameterizedTest
    @ValueSource(doubles = {1.0001, 1.001, 1.0123, 1.1, 1.3333, 1.77777, 3.99999})
    void partsOfTicksAreNotLost(double speed) {
        double each = 800 * (speed - 1);
        for (int first : new int[] {0, 1, 7, 5_000_000}) {
            long sum = 0;
            for (int number = 1; number <= 20_000; number++) {
                int ticks = AnimalAge.extraTicks(first + number - 1, speed);
                assertTrue(ticks >= 0 && Math.abs(ticks - each) < 1, "one look: " + ticks);
                sum += ticks;
                assertTrue(Math.abs(sum - number * each) <= 1.001, "after " + number + " looks: " + sum);
            }
        }
    }

    @ParameterizedTest
    @CsvSource({
        "-24000, 200, -23800",
        "6000, 200, 5800",
        "-201, 200, -1",
        "-200, 200, 0",
        "-199, 200, 0",
        "-1, 1200, 0",
        "201, 200, 1",
        "200, 200, 0",
        "1, 1200, 0",
        "0, 200, 0",
        "-2147483648, 1200, -2147482448", // babies that another mod keeps small
        "2147483647, 1200, 2147482447",
    })
    void ageOnlyMovesTowardsZero(int age, int ticks, int expected) {
        assertEquals(expected, AnimalAge.closerToZero(age, ticks));
    }

    /** The times in the README: a baby, a sniffer, and the wait before breeding again. */
    @ParameterizedTest
    @CsvSource({"-24000, 16000", "-48000, 32000", "6000, 4000"})
    void timesHold(int age, int expected) {
        for (int offset = 0; offset < AnimalAge.INTERVAL; offset++) {
            int now = age;
            int ticks = 0;
            while (now != 0) {
                ticks++;
                now += now < 0 ? 1 : -1;
                if (now != 0 && (ticks + offset) % AnimalAge.INTERVAL == 0) {
                    now = AnimalAge.closerToZero(now, AnimalAge.extraTicks((ticks + offset) / AnimalAge.INTERVAL, 1.5));
                }
            }
            assertTrue(Math.abs(ticks - expected) <= 400, "from " + age + ": " + ticks);
        }
    }
}
