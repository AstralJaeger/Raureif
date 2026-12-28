package io.github.astraljaeger.raureif.wetter.domain;

import java.util.List;

/**
 * Random numbers that depend on a text: FNV-1a turns it into the first state, and SplitMix64 makes the numbers. Not a
 * class of Java, so that no other version of it can change the plans.
 */
final class Randomness {
    private long state = 0xCBF29CE484222325L;

    Randomness(String source) {
        for (int i = 0; i < source.length(); i++) {
            state = (state ^ source.charAt(i)) * 0x100000001B3L;
        }
    }

    /** From 0 to the bound, without the bound itself. */
    long next(long bound) {
        state += 0x9E3779B97F4A7C15L;
        long mixed = (state ^ state >>> 30) * 0xBF58476D1CE4E5B9L;
        mixed = (mixed ^ mixed >>> 27) * 0x94D049BB133111EBL;
        return Long.remainderUnsigned(mixed ^ mixed >>> 31, bound);
    }

    /**
     * Turns how often something happens in a season of the usual length into a number for another length. A part of it
     * becomes a chance, so on average nothing is lost by rounding.
     */
    long scale(long number, int seasonLength) {
        long parts = number * seasonLength;
        return parts / WeatherEvent.USUAL_SEASON
                + (next(WeatherEvent.USUAL_SEASON) < parts % WeatherEvent.USUAL_SEASON ? 1 : 0);
    }

    /**
     * Any number of some ranges, each equally likely.
     *
     * @param ranges pairs of first and last number
     * @return the number, or -1 if there are no ranges
     */
    long pick(List<long[]> ranges) {
        long possible = 0;
        for (long[] range : ranges) {
            possible += range[1] - range[0] + 1;
        }
        if (possible == 0) {
            return -1;
        }
        long chosen = next(possible);
        for (long[] range : ranges) {
            long size = range[1] - range[0] + 1;
            if (chosen < size) {
                return range[0] + chosen;
            }
            chosen -= size;
        }
        throw new AssertionError();
    }
}
