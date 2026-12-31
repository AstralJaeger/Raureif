package io.github.astraljaeger.raureif.wege.domain;

/**
 * Chance that only depends on a seed and a place. Each chunk builds its part of a remain alone, so whatever two of them have to
 * agree on must not depend on what one of them has asked before.
 */
public final class Chance {
    private Chance() {}

    /** From 0 to just below 1. */
    public static float at(long seed, int a, int b) {
        long bits = seed ^ a * 0x9E3779B97F4A7C15L ^ b * 0xC2B2AE3D27D4EB4FL;
        bits = (bits ^ bits >>> 30) * 0xBF58476D1CE4E5B9L;
        bits = (bits ^ bits >>> 27) * 0x94D049BB133111EBL;
        return ((bits ^ bits >>> 31) >>> 40) / (float) (1 << 24);
    }

    /** The same, but it changes slowly along a line: about once within {@code length}. */
    public static float smooth(long seed, int channel, double along, int length) {
        double place = along / length;
        int cell = (int) Math.floor(place);
        double part = place - cell;
        double weight = part * part * (3 - 2 * part);
        return (float) (at(seed, cell, channel) * (1 - weight) + at(seed, cell + 1, channel) * weight);
    }
}
