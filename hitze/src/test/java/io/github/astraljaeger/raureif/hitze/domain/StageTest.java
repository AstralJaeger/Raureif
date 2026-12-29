package io.github.astraljaeger.raureif.hitze.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class StageTest {
    @ParameterizedTest
    @CsvSource({
        // on the way up
        "COMFORTABLE, 24.9, COMFORTABLE",
        "COMFORTABLE, 25, NOTICEABLE",
        "NOTICEABLE, 50, STRONG",
        "STRONG, 75, SEVERE",
        "SEVERE, 99.9, SEVERE",
        "SEVERE, 100, HARMFUL",
        "COMFORTABLE, 80, SEVERE",
        // on the way down, 5 points later
        "SEVERE, 70.1, SEVERE",
        "SEVERE, 70, STRONG",
        "STRONG, 45.1, STRONG",
        "STRONG, 45, NOTICEABLE",
        "NOTICEABLE, 20.1, NOTICEABLE",
        "NOTICEABLE, 20, COMFORTABLE",
        // except for the harm
        "HARMFUL, 99.9, SEVERE",
        // several at once
        "HARMFUL, 60, STRONG",
        "SEVERE, 47, STRONG",
        "SEVERE, 22, NOTICEABLE",
        "SEVERE, 0, COMFORTABLE",
    })
    void stagesFollowTheExposure(Stage before, float amount, Stage expected) {
        assertEquals(expected, before.next(amount));
    }

    @Test
    void loadedExposureHasTheStageOfItsValue() {
        assertEquals(Stage.COMFORTABLE, Stage.of(0));
        assertEquals(Stage.STRONG, Stage.of(74.9f));
        assertEquals(Stage.HARMFUL, Stage.of(100));
    }
}
