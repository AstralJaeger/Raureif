package io.github.astraljaeger.raureif.kern.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Random;
import org.junit.jupiter.api.Test;

class RecentOffsetsTest {
    private static final long DAY = WorldCalendar.TICKS_PER_DAY;

    @Test
    void sameAnswersAsTheCurve() {
        RecentOffsets recent = new RecentOffsets();
        Random random = new Random(3);
        long[] times = new long[12];
        for (int i = 0; i < times.length; i++) {
            times[i] = random.nextLong(-400 * DAY, 4_000 * DAY);
        }
        for (int i = 0; i < 20_000; i++) {
            // The same dates again and again, those next to them, and the same time of other days.
            long time = times[random.nextInt(times.length)] + random.nextInt(2) + random.nextInt(-9, 9) * DAY;
            int length = random.nextInt(2) == 0 ? 10 : 36;
            assertEquals(YearCurve.offset(time, length), recent.offset(time, length), "at " + time + ", " + length);
        }
    }
}
