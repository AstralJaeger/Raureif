package io.github.astraljaeger.raureif.dunst.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class StagesTest {
    private static final Stages USUAL = new Stages(40, 120, 360);

    @Test
    void limitsBelongToTheHigherStage() {
        assertEquals(Stages.CLEAR, USUAL.of(39.9, 0));
        assertEquals(Stages.HAZE, USUAL.of(40, 0));
        assertEquals(Stages.HAZE, USUAL.of(119.9, 0));
        assertEquals(Stages.SMOG, USUAL.of(120, 0));
        assertEquals(Stages.HEAVY, USUAL.of(360, 0));
    }

    @Test
    void doesNotGoBackAndForth() {
        assertEquals(Stages.HAZE, USUAL.of(36, Stages.HAZE));
        assertEquals(Stages.CLEAR, USUAL.of(35.9, Stages.HAZE));
        assertEquals(Stages.SMOG, USUAL.of(110, Stages.HEAVY), "two limits at once");
        assertEquals(Stages.HEAVY, USUAL.of(330, Stages.HEAVY));
        assertEquals(Stages.SMOG, USUAL.of(330, Stages.SMOG));
    }

    @Test
    void wrongOrderOfTheSettings() {
        Stages same = new Stages(100, 50, 20);
        assertEquals(Stages.CLEAR, same.of(99, 0));
        assertEquals(Stages.HEAVY, same.of(100, 0));
        assertEquals(0, same.thickness(0));
        assertTrue(same.thickness(100) >= 0.6);
    }

    @Test
    void thicknessHasNoJumps() {
        assertEquals(0, USUAL.thickness(40));
        assertEquals(0.25, USUAL.thickness(120), 1e-9);
        assertEquals(0.6, USUAL.thickness(360), 1e-9);
        assertEquals(1, USUAL.thickness(2_000));
        for (int smoke = 0; smoke < 2_000; smoke++) {
            double step = USUAL.thickness(smoke + 1) - USUAL.thickness(smoke);
            assertTrue(step >= 0 && step < 0.005, "at " + smoke);
        }
    }
}
