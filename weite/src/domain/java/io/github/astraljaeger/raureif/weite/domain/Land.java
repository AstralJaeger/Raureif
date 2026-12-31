package io.github.astraljaeger.raureif.weite.domain;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Function;

/** Whether there is enough land around a place that nobody has to swim to get wood and food. */
public enum Land {
    SEA,
    /** Too hot, too cold, or no place to begin for another reason. */
    HARSH,
    MILD;

    /** With places 50 blocks apart, about 300 x 300 blocks. */
    private static final int LEAST_LAND = 40;

    /** About 150 x 150 blocks. In plains, which have the fewest trees, some grow on that. */
    private static final int LEAST_MILD = 10;

    /**
     * Only counts land that is connected with the middle. Looks at few places if there is plenty.
     *
     * @param reach how far to look in each direction, in blocks
     * @param step between two places
     */
    public static boolean isRoomy(int reach, int step, Function<Rings.Place, Land> lands) {
        int land = 0;
        int mild = 0;
        Deque<Rings.Place> next = new ArrayDeque<>();
        Set<Rings.Place> seen = new HashSet<>();
        Rings.Place middle = new Rings.Place(0, 0);
        next.add(middle);
        seen.add(middle);
        while (!next.isEmpty()) {
            Rings.Place place = next.remove();
            Land here = lands.apply(place);
            if (here == SEA) {
                continue;
            }
            land++;
            if (here == MILD) {
                mild++;
            }
            if (land >= LEAST_LAND && mild >= LEAST_MILD) {
                return true;
            }
            for (int side = 0; side < 4; side++) {
                int x = place.x() + (side == 0 ? step : side == 1 ? -step : 0);
                int z = place.z() + (side == 2 ? step : side == 3 ? -step : 0);
                Rings.Place neighbour = new Rings.Place(x, z);
                if (Math.abs(x) <= reach && Math.abs(z) <= reach && seen.add(neighbour)) {
                    next.add(neighbour);
                }
            }
        }
        return false;
    }
}
