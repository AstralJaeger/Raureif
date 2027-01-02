package io.github.astraljaeger.raureif.glut.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.astraljaeger.raureif.glut.domain.Joining.Cell;
import io.github.astraljaeger.raureif.glut.domain.Joining.Place;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.junit.jupiter.api.Test;

class JoiningTest {
    /** A small world of two chunks, with a border at x = 3. */
    private static final class World implements Joining.Ground {
        private static final int BORDER = 3;

        final Map<Cell, Place> blocks = new HashMap<>();
        final boolean[] loaded = {true, true};

        private static int chunk(Cell cell) {
            return cell.x() < BORDER ? 0 : 1;
        }

        @Override
        public boolean isLoaded(Cell cell) {
            return loaded[chunk(cell)];
        }

        @Override
        public Place at(Cell cell) {
            return isLoaded(cell) ? blocks.get(cell) : null;
        }

        void place(int x, int y, int z) {
            Cell cell = new Cell(x, y, z);
            blocks.put(cell, Place.ALONE);
            apply(Joining.afterLooking(this, cell));
        }

        void remove(int x, int y, int z) {
            Cell cell = new Cell(x, y, z);
            Place was = blocks.remove(cell);
            apply(Joining.afterRemoving(this, cell, was));
        }

        void load(int chunk) {
            loaded[chunk] = true;
            for (Cell cell : List.copyOf(blocks.keySet())) {
                if (isLoaded(cell)) {
                    apply(Joining.afterLooking(this, cell));
                }
            }
        }

        private void apply(Map<Cell, Place> changes) {
            changes.forEach((cell, place) -> {
                assertTrue(isLoaded(cell), "changes only what is loaded: " + cell);
                assertTrue(blocks.containsKey(cell), "changes only what is there: " + cell);
                assertNotNull(place);
                blocks.put(cell, place);
            });
        }

        void square(int size, int x, int y, int z) {
            for (int i = 0; i < size * size; i++) {
                place(x + i % size, y, z + i / size);
            }
        }

        int size(int x, int y, int z) {
            return blocks.get(new Cell(x, y, z)).size();
        }

        int layer(int x, int y, int z) {
            return blocks.get(new Cell(x, y, z)).layer();
        }

        /** Each square is whole, and the layers count from below. Together, that also means that none of them overlap. */
        void check(String when) {
            blocks.forEach((cell, place) -> {
                for (Cell partner : Joining.square(cell, place)) {
                    Place expected = new Place(
                            place.size(), place.x() + partner.x() - cell.x(), place.z() + partner.z() - cell.z(), place.layer());
                    assertEquals(expected, blocks.get(partner), partner + " as a partner of " + cell + " " + when);
                }
                Place below = blocks.get(new Cell(cell.x(), cell.y() - 1, cell.z()));
                boolean goesOn = below != null && below.size() == place.size() && below.x() == place.x() && below.z() == place.z();
                assertEquals(goesOn ? (below.layer() + 1) % Joining.HIGHEST : 0, place.layer(), "layer of " + cell + " " + when);
            });
        }
    }

    @Test
    void fullSquaresJoinInEveryOrder() {
        Random random = new Random(1);
        for (int size = 2; size <= 3; size++) {
            for (int run = 0; run < 500; run++) {
                World world = new World();
                List<Integer> order = new ArrayList<>();
                for (int i = 0; i < size * size; i++) {
                    order.add(i);
                }
                Collections.shuffle(order, random);
                for (int i : order) {
                    world.place(i % size, 0, i / size);
                    world.check("in the order " + order);
                }
                assertEquals(size, world.size(1, 0, 1), "size in the order " + order);
            }
        }
    }

    @Test
    void whatDoesNotFitStaysAlone() {
        World world = new World();
        world.square(2, 0, 0, 0);
        world.place(0, 0, 2);
        world.place(1, 0, 2);
        assertEquals(2, world.size(0, 0, 0));
        assertEquals(1, world.size(0, 0, 2), "the third row");
        world.square(3, 2, 0, 0);
        world.check("with a large one beside it");
        assertEquals(2, world.size(0, 0, 0), "nobody takes a part of another one");
        assertEquals(3, world.size(2, 0, 0));
    }

    @Test
    void sameSquaresStackUpToSeven() {
        World world = new World();
        for (int y = 0; y < 9; y++) {
            world.square(2, 0, y, 0);
            world.check("with the height " + (y + 1));
        }
        assertEquals(6, world.layer(0, 6, 0));
        assertEquals(0, world.layer(0, 7, 0), "the eighth one begins a new reservoir");
        world.remove(0, 0, 0);
        world.check("without one at the bottom");
        assertEquals(0, world.layer(1, 1, 1));
        assertEquals(0, world.layer(1, 0, 1));
        world.square(3, 0, 9, 0);
        assertEquals(0, world.layer(0, 9, 0), "another size stays by itself");
    }

    @Test
    void theRestFormsSmallerSquares() {
        World world = new World();
        world.square(3, 0, 0, 0);
        world.remove(0, 0, 0);
        world.check("without a corner");
        assertEquals(4, world.blocks.values().stream().filter(place -> place.size() == 2).count());
        world.remove(1, 0, 1);
        world.check("without its middle");
        assertTrue(world.blocks.values().stream().allMatch(Place.ALONE::equals));
    }

    @Test
    void chunksCanBeLoadedOneByOne() {
        World world = new World();
        world.square(3, 1, 0, 0); // from 1 to 3, so its last column is beyond the border
        world.loaded[1] = false;
        world.remove(1, 0, 0);
        assertEquals(3, world.size(3, 0, 0), "nobody touches what is not loaded");
        world.load(1);
        world.check("after loading the other chunk");
        assertEquals(1, world.size(3, 0, 0));

        world = new World();
        world.square(3, 1, 0, 0);
        world.loaded[1] = false;
        world.load(0);
        assertEquals(3, world.size(1, 0, 0), "a partner that is not loaded is not gone");
    }

    /** Whatever players do, and whatever is loaded while they do it. */
    @Test
    void everythingAlwaysFitsTogether() {
        for (int seed = 0; seed < 300; seed++) {
            Random random = new Random(seed);
            World world = new World();
            for (int step = 0; step < 400; step++) {
                if (random.nextInt(20) == 0) {
                    world.loaded[random.nextInt(2)] = false;
                } else if (random.nextInt(10) == 0) {
                    world.load(0);
                    world.load(1);
                }
                Cell cell = new Cell(random.nextInt(7), random.nextInt(9), random.nextInt(4));
                if (world.isLoaded(cell)) {
                    if (!world.blocks.containsKey(cell)) {
                        world.place(cell.x(), cell.y(), cell.z());
                    } else if (random.nextInt(3) == 0) {
                        world.remove(cell.x(), cell.y(), cell.z());
                    }
                }
                if (world.loaded[0] && world.loaded[1]) {
                    world.check("with the seed " + seed + " after step " + step);
                }
            }
        }
    }
}
