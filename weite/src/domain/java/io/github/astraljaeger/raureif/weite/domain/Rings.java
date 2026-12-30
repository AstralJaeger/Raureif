package io.github.astraljaeger.raureif.weite.domain;

import java.util.Optional;
import java.util.function.Predicate;

/** Looks around a place, ring by ring, so that what it finds is about the nearest. */
public final class Rings {
    /** Blocks from the middle. */
    public record Place(int x, int z) {}

    private Rings() {}

    /**
     * @param from distance of the first ring, in blocks. 0 is the middle itself.
     * @param to distance of the last one
     * @param step between two rings, and between two places on a ring
     */
    public static Optional<Place> find(int from, int to, int step, Predicate<Place> fits) {
        for (int distance = from; distance <= to; distance += step) {
            for (int along = -distance; along < distance || along == 0 && distance == 0; along += step) {
                // Once around, each corner only once.
                Place[] sides = {
                    new Place(along, -distance),
                    new Place(distance, along),
                    new Place(-along, distance),
                    new Place(-distance, -along)
                };
                for (int i = 0; i < (distance == 0 ? 1 : sides.length); i++) {
                    if (fits.test(sides[i])) {
                        return Optional.of(sides[i]);
                    }
                }
            }
        }
        return Optional.empty();
    }
}
