package io.github.astraljaeger.raureif.glut.domain;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * How blocks of a reservoir become one. Full squares of 2x2 or 3x3 join, and up to seven of the same square above each other. What
 * does not fit stays alone. A larger square takes in smaller ones, but only if they lie wholly in it, so that no other one is ever torn
 * apart.
 *
 * <p>One object is for one change. It only reads the world, and says what has to be different.
 */
public final class Joining {
    public static final int WIDEST = 3;
    public static final int HIGHEST = 7;

    public record Cell(int x, int y, int z) {
        Cell offset(int dx, int dy, int dz) {
            return new Cell(x + dx, y + dy, z + dz);
        }
    }

    /**
     * Where a block is in its reservoir.
     *
     * @param size blocks from one side to the other
     * @param x from the western side
     * @param z from the northern side
     * @param layer from below
     */
    public record Place(int size, int x, int z, int layer) {
        public static final Place ALONE = new Place(1, 0, 0, 0);

        private boolean isSameColumn(Place other) {
            return size == other.size && x == other.x && z == other.z;
        }
    }

    /** What is there now. */
    public interface Ground {
        boolean isLoaded(Cell cell);

        /** Null if there is no reservoir, or if its chunk is not loaded. */
        Place at(Cell cell);
    }

    private final Ground ground;

    /** With null for a block that is gone. */
    private final Map<Cell, Place> changes = new LinkedHashMap<>();

    private Joining(Ground ground) {
        this.ground = ground;
    }

    /** What changes after a block is gone. */
    public static Map<Cell, Place> afterRemoving(Ground ground, Cell gone, Place was) {
        Joining joining = new Joining(ground);
        joining.changes.put(gone, null);
        joining.split(gone, was);
        Map<Cell, Place> result = joining.result();
        result.remove(gone);
        return result;
    }

    /**
     * What changes at a block that looks around: it is new, or something has happened to its partners while its chunk was not loaded.
     * Nobody tells a block when the chunk of a partner comes back, so it has to ask again and again. Nothing changes because of
     * partners that are not loaded now.
     */
    public static Map<Cell, Place> afterLooking(Ground ground, Cell cell) {
        Joining joining = new Joining(ground);
        Place place = ground.at(cell);
        joining.changes.put(cell, place);
        if (square(cell, place).stream().allMatch(partner -> joining.fits(cell, place, partner))) {
            joining.grow(List.of(cell));
        } else {
            joining.split(cell, place);
        }
        return joining.result();
    }

    private boolean fits(Cell cell, Place place, Cell partner) {
        Place found = ground.at(partner);
        return !ground.isLoaded(partner) || found != null && found.isSameColumn(expected(cell, place, partner));
    }

    /** All blocks of the same layer, in a fixed order. */
    public static List<Cell> square(Cell cell, Place place) {
        List<Cell> square = new ArrayList<>();
        for (int z = 0; z < place.size; z++) {
            for (int x = 0; x < place.size; x++) {
                square.add(cell.offset(x - place.x, 0, z - place.z));
            }
        }
        return square;
    }

    private static Place expected(Cell cell, Place place, Cell partner) {
        return new Place(place.size, place.x + partner.x - cell.x, place.z + partner.z - cell.z, place.layer);
    }

    private Place at(Cell cell) {
        return changes.containsKey(cell) ? changes.get(cell) : ground.at(cell);
    }

    private void split(Cell cell, Place was) {
        List<Cell> rest = new ArrayList<>();
        for (Cell partner : square(cell, was)) {
            Place place = at(partner);
            if (place != null && place.isSameColumn(expected(cell, was, partner))) {
                rest.add(partner);
            }
        }
        rest.forEach(partner -> changes.put(partner, Place.ALONE));
        grow(rest);
    }

    private void grow(List<Cell> cells) {
        for (Cell cell : cells) {
            for (int size = WIDEST; size > at(cell).size; size--) {
                join(cell, size);
            }
        }
    }

    /** In the first full square around the block, if there is one. */
    private void join(Cell cell, int size) {
        for (int z = 0; z < size; z++) {
            for (int x = 0; x < size; x++) {
                Place place = new Place(size, x, z, 0);
                List<Cell> square = square(cell, place);
                if (square.stream().allMatch(each -> isFree(each, expected(cell, place, each)))) {
                    square.forEach(each -> changes.put(each, expected(cell, place, each)));
                    return;
                }
            }
        }
    }

    /** Whether the block could have this place, together with everything that belongs to it now. */
    private boolean isFree(Cell cell, Place wanted) {
        Place now = at(cell);
        return now != null
                && now.size < wanted.size
                && now.x <= wanted.x
                && now.z <= wanted.z
                && wanted.x - now.x + now.size <= wanted.size
                && wanted.z - now.z + now.size <= wanted.size;
    }

    private Map<Cell, Place> result() {
        for (Cell cell : List.copyOf(changes.keySet())) {
            for (int dy = -1; dy <= 1; dy++) {
                stack(cell.offset(0, dy, 0));
            }
        }
        changes.entrySet().removeIf(change -> Objects.equals(change.getValue(), ground.at(change.getKey())));
        return changes;
    }

    /** Counts the layers from the lowest one of the same column. All blocks of a square come to the same result. */
    private void stack(Cell cell) {
        Place place = at(cell);
        if (place == null) {
            return;
        }
        Cell lowest = cell;
        while (isSameColumn(place, lowest.offset(0, -1, 0))) {
            lowest = lowest.offset(0, -1, 0);
        }
        int layer = 0;
        for (Cell next = lowest; isSameColumn(place, next); next = next.offset(0, 1, 0)) {
            changes.put(next, new Place(place.size, place.x, place.z, layer));
            layer = (layer + 1) % HIGHEST;
        }
    }

    private boolean isSameColumn(Place place, Cell cell) {
        Place other = at(cell);
        return other != null && other.isSameColumn(place);
    }
}
