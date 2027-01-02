package io.github.astraljaeger.raureif.strom.domain;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class VerdictTest {
    private static Verdict running(int needed, int drawn, boolean isReached) {
        return Verdict.of(true, false, needed, drawn, 100, isReached, false);
    }

    @Test
    void saysWhatIsMissing() {
        assertEquals(Verdict.ENOUGH, running(40, 40, true));
        assertEquals(Verdict.TOO_LITTLE_POWER, running(40, 20, false));
        assertEquals(Verdict.TOO_WEAK, running(170, 100, false));
        assertEquals(Verdict.TOO_OPEN, Verdict.of(true, false, 170, 100, 100, false, true));
        assertEquals(Verdict.TOO_LITTLE_POWER, Verdict.of(true, false, 170, 20, 100, false, true));
    }

    @Test
    void doesNotComplainWhenNothingIsMissing() {
        assertEquals(Verdict.NOT_NEEDED, running(0, 0, true));
        assertEquals(Verdict.OTHERS, running(40, 0, true));
    }

    /** Somebody who has switched it off wants to read that, and not that there is no energy either. */
    @Test
    void theFirstReasonCounts() {
        assertEquals(Verdict.OFF, Verdict.of(false, true, 40, 0, 100, false, false));
        assertEquals(Verdict.NO_POWER, Verdict.of(true, true, 40, 0, 100, false, false));
    }

    @Test
    void aLittleEnergyIsNotNothing() {
        assertEquals(0, Energy.perTick(0));
        assertEquals(1, Energy.perTick(1));
        assertEquals(1, Energy.perTick(200));
        assertEquals(2, Energy.perTick(201));
    }
}
