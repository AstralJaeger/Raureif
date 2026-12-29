package io.github.astraljaeger.raureif.wasser.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ReserveTest {
    private static final Supply USUAL = Supply.perMinute(200, 1, 10);
    private static final long MINUTE = 1_200;

    private final WaterClock clock = new WaterClock(7);
    private final Reserve reserve = new Reserve();
    private long now;

    private void pass(double minutes, boolean raining) {
        WaterClock.Weather weather = new WaterClock.Weather(raining, false, false, true, 1, false);
        clock.advance(now, Long.MAX_VALUE, weather, () -> true);
        now += (long) (minutes * MINUTE);
        clock.advance(now, Long.MAX_VALUE, weather, () -> true);
    }

    private double left(Supply supply) {
        reserve.refresh(clock, supply);
        return reserve.left(supply);
    }

    private void take(int count) {
        for (int i = 0; i < count; i++) {
            reserve.take();
        }
    }

    @Test
    void fillsWithTimeAndFasterInRain() {
        assertEquals(200, left(USUAL));
        take(150);
        assertEquals(50, left(USUAL));
        pass(20, false);
        assertEquals(70, left(USUAL), 0.001);
        pass(5, true);
        assertEquals(120, left(USUAL), 0.001);
        pass(1_000, false);
        assertEquals(200, left(USUAL));
        assertTrue(reserve.isFull());
    }

    /** A machine can ask in every tick, and that must not change what comes back. */
    @ParameterizedTest
    @ValueSource(ints = {200, 100_000})
    void askingOftenChangesNothing(int most) {
        Supply supply = Supply.perMinute(most, 1, 10);
        left(supply);
        take(most);
        for (int i = 0; i < 100 * 60; i++) {
            pass(1 / 60.0, false);
            left(supply);
        }
        assertEquals(100, left(supply), 0.01);
    }

    @Test
    void settingsCanChangeAtAnyTime() {
        left(USUAL);
        take(150);
        Supply less = Supply.perMinute(64, 1, 10);
        assertEquals(0, left(less));
        pass(7, false); // 4 of them for what could still be owed
        assertEquals(3, left(less), 0.001);
        assertEquals(139, left(USUAL), 0.001, "a larger one has more left at once");
    }

    /** Two sources can form in the same moment, although only one is left. */
    @Test
    void payLaterForWhatIsOwed() {
        left(USUAL);
        take(199);
        take(2);
        assertEquals(0, left(USUAL));
        pass(1, false);
        assertEquals(0, left(USUAL), 0.001);
        pass(1, false);
        assertEquals(1, left(USUAL), 0.001);
    }

    @Test
    void isFullWithoutItsClock() {
        left(USUAL);
        take(200);
        assertEquals(0, left(USUAL));
        reserve.refresh(new WaterClock(8), USUAL);
        assertEquals(200, reserve.left(USUAL));

        take(200);
        Reserve fromTheFuture = new Reserve(200, 7, clock.dryTicks() + 1, clock.rainTicks());
        fromTheFuture.refresh(clock, USUAL);
        assertEquals(200, fromTheFuture.left(USUAL));
    }

    @ParameterizedTest
    @ValueSource(doubles = {-5, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
    void damagedNumbersCountAsFull(double used) {
        assertTrue(new Reserve(used, 7, 0, 0).isFull());
        assertFalse(new Reserve(1, 7, 0, 0).isFull());
    }

    /** Also where rain does not reach the ground, or with odd settings. */
    @Test
    void rainNeverMakesItSlower() {
        assertEquals(Supply.perMinute(50, 0.25f, 0).perTick(), Supply.perMinute(50, 0.25f, 0).perTickOfRain());
    }
}
