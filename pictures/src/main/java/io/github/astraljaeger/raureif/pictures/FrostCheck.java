package io.github.astraljaeger.raureif.pictures;

import java.util.List;
import java.util.Locale;

/**
 * How much whiter leaves have become between two pictures of the same view.
 *
 * @param leaves how many places on leaves were compared
 * @param before how white they were on average, from 0 to 255
 * @param whiteBefore how many of them were white, from 0 to 1
 * @param others how much whiter everything else has become, which should be close to 0
 */
record FrostCheck(int leaves, double before, double after, double whiteBefore, double whiteAfter, double others) {
    /** Fewer say nothing. */
    private static final int LEAST_LEAVES = 500;

    private static final double LEAST_DIFFERENCE = 15;
    private static final double LEAST_WHITE = 0.1;

    /** Leaves are darker than this, also in the sun. */
    private static final int WHITE = 110;

    /** One place in both pictures. */
    record Place(int x, int y, boolean isLeaf) {}

    static FrostCheck of(Picture without, Picture with, List<Place> places) {
        int leaves = 0;
        double[] sums = new double[5];
        for (Place place : places) {
            int before = Picture.whiteness(without.at(place.x, place.y));
            int after = Picture.whiteness(with.at(place.x, place.y));
            if (place.isLeaf) {
                leaves++;
                sums[0] += before;
                sums[1] += after;
                sums[2] += before >= WHITE ? 1 : 0;
                sums[3] += after >= WHITE ? 1 : 0;
            } else {
                sums[4] += after - before;
            }
        }
        int some = Math.max(1, leaves);
        return new FrostCheck(
                leaves,
                sums[0] / some,
                sums[1] / some,
                sums[2] / some,
                sums[3] / some,
                sums[4] / Math.max(1, places.size() - leaves));
    }

    boolean isFrostThere() {
        return leaves >= LEAST_LEAVES
                && after - before >= LEAST_DIFFERENCE
                && whiteAfter - whiteBefore >= LEAST_WHITE
                && after - before > 2 * Math.abs(others);
    }

    @Override
    public String toString() {
        return String.format(
                Locale.ROOT,
                "Compared %d places on leaves. Whiteness from %.1f to %.1f of 255, white places from %.0f%% to %.0f%%. "
                        + "Everything else changed by %.1f.",
                leaves,
                before,
                after,
                100 * whiteBefore,
                100 * whiteAfter,
                others);
    }
}
