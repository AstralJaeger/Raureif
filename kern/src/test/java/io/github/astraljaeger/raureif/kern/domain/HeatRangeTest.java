package io.github.astraljaeger.raureif.kern.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class HeatRangeTest {
    @ParameterizedTest
    @CsvSource({
        "0, 0, 0, 0, true", // radius 0 is the block itself
        "1, 0, 0, 0, false",
        "7, 0, 0, 8, true",
        "8, 0, 0, 8, true",
        "0, -8, 0, 8, true",
        "0, 0, 9, 8, false",
        "-9, 0, 0, 8, false",
        "8, 1, 0, 8, false", // just outside the sphere, but inside a cube
        "4, 4, 5, 8, true", // 57 of 64
        "-5, 5, -4, 8, false", // 66 of 64
        "3, 4, 0, 5, true", // exactly 5 blocks away
        "3, 4, 1, 5, false",
    })
    void rangeIsASphereThatIncludesItsRadius(int dx, int dy, int dz, int radius, boolean expected) {
        assertEquals(expected, HeatRange.contains(dx, dy, dz, radius));
    }

    @ParameterizedTest
    @CsvSource({
        "0, 0, 1, true",
        "9, -9, 1, true", // far to the side, but still in front
        "0, 0, 0, false", // the device itself
        "1, 0, 0, false", // the wall that it is in
        "0, 5, 0, false",
        "0, 0, -1, false",
    })
    void frontIsOneHalfWithoutTheMiddle(int dx, int dy, int dz, boolean expected) {
        assertEquals(expected, HeatRange.isInFront(dx, dy, dz, 0, 0, 1), "to the south");
        assertEquals(expected, HeatRange.isInFront(-dz, dx, dy, -1, 0, 0), "to the west");
        assertEquals(expected, HeatRange.isInFront(dx, dz, dy, 0, 1, 0), "up");
    }
}
