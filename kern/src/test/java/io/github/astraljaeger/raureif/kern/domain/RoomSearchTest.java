package io.github.astraljaeger.raureif.kern.domain;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.astraljaeger.raureif.kern.domain.RoomSearch.Space;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.junit.jupiter.api.Test;

class RoomSearchTest {
    /** A world of air below the sky, far away from 0 and with negative numbers. */
    private static final class World implements Space {
        private static final int X = -1_003;
        private static final int Y = 70;
        private static final int Z = 5_001;

        private final Map<List<Integer>, Integer> blocks = new HashMap<>();
        private int roof = Integer.MIN_VALUE;

        void set(int x, int y, int z, int what) {
            blocks.put(List.of(x, y, z), what);
        }

        /** With walls around so much air. Everything below its roof has no sky. */
        World house(int width, int height, int depth) {
            for (int x = -1; x <= width; x++) {
                for (int y = -1; y <= height; y++) {
                    for (int z = -1; z <= depth; z++) {
                        boolean wall = x < 0 || y < 0 || z < 0 || x == width || y == height || z == depth;
                        set(x, y, z, wall ? WALL : FREE);
                    }
                }
            }
            roof = height;
            return this;
        }

        @Override
        public int at(int x, int y, int z) {
            return blocks.getOrDefault(List.of(x - X, y - Y, z - Z), y - Y > roof ? SKY : FREE);
        }

        /** In steps of a few blocks, as in a real server. */
        Room search(RoomSearch search, int x, int y, int z) {
            search.begin(x + X, y + Y, z + Z);
            search.enter(this, x + X, y + Y, z + Z);
            int steps = 0;
            while (!search.isDone()) {
                search.step(this, 7);
                assertTrue(steps++ < 10_000, "it must end");
            }
            return search.result();
        }

        int at(Room room, int x, int y, int z) {
            return room.at(x + X, y + Y, z + Z);
        }
    }

    private final RoomSearch search = new RoomSearch();

    @Test
    void aHouseHasWallsAndARoof() {
        World world = new World().house(5, 3, 7);
        Room room = world.search(search, 2, 0, 2);
        assertTrue(room.isCovered());
        assertTrue(room.isComplete());
        assertNull(room.opening());
        assertEquals(5 * 3 * 7, room.size());
        assertEquals(2 * (5 * 3 + 5 * 7 + 3 * 7), room.loss());
        for (int x = -3; x < 8; x++) {
            for (int y = -3; y < 6; y++) {
                for (int z = -3; z < 10; z++) {
                    boolean inX = x >= 0 && x < 5;
                    boolean inY = y >= 0 && y < 3;
                    boolean inZ = z >= 0 && z < 7;
                    boolean wall = (x == -1 || x == 5) && inY && inZ
                            || (y == -1 || y == 3) && inX && inZ
                            || (z == -1 || z == 7) && inX && inY;
                    int expected = inX && inY && inZ ? Room.INSIDE : wall ? Room.EDGE : Room.OUTSIDE;
                    assertEquals(expected, world.at(room, x, y, z), x + " " + y + " " + z);
                }
            }
        }
    }

    /** What lies behind the hole does not belong to it. Closing the hole is a change in what it has seen, so it looks again. */
    @Test
    void oneHoleIsEnough() {
        World world = new World().house(5, 3, 7);
        world.roof = -10;
        world.set(5, 1, 3, Space.FREE);
        Room room = world.search(search, 0, 0, 0);
        assertFalse(room.isCovered());
        assertEquals(Room.INSIDE, world.at(room, 5, 1, 3), "the hole");
        assertArrayEquals(new int[] {6 + World.X, 1 + World.Y, 3 + World.Z}, room.opening());
        assertEquals(Room.INSIDE, search.at(5 + World.X, 1 + World.Y, 3 + World.Z));
        assertEquals(5 * 3 * 7 + 2, room.size(), "the house, the hole, and one place behind it");
        world.set(5, 1, 3, Space.THIN_WALL);
        Room closed = world.search(search, 0, 0, 0);
        assertTrue(closed.isCovered());
        assertEquals(2 * (5 * 3 + 5 * 7 + 3 * 7) + 1, closed.loss(), "glass counts twice");
    }

    /** About what {@code RoomPower} makes of it. */
    private static double power(Room room) {
        return room.loss() + 0.17 * room.size();
    }

    /**
     * Nobody must pay more for closing a roof. Without one, a room costs three times as much. So whatever is missing, a third of it must
     * be known.
     */
    @Test
    void aHallWithoutARoofIsKnownToo() {
        Room closed = new World().house(32, 8, 32).search(search, 3, 0, 3);
        for (int half : new int[] {0, 1, 4, 9, 15, 16}) {
            World world = new World().house(32, 8, 32);
            int from = 16 - half;
            int to = Math.min(31, 16 + half);
            for (int x = from; x <= to; x++) {
                for (int z = from; z <= to; z++) {
                    for (int y = 0; y <= 8; y++) {
                        world.set(x, y, z, Space.SKY);
                    }
                }
            }
            for (int start : new int[] {0, 3, 16}) {
                Room open = world.search(search, start, 0, start);
                String what = "a hole of " + (to - from + 1) + " blocks, seen from " + start;
                assertFalse(open.isCovered(), what);
                assertTrue(3 * power(open) >= power(closed), what + ": " + power(open) + " of " + power(closed));
                if (half == 0) {
                    assertEquals(closed.loss(), open.loss(), what);
                    assertEquals(closed.size(), open.size(), what);
                }
            }
        }
    }

    /** So nobody has to pay more while they build a roof, from the first block of it to the last. */
    @Test
    void aHallWithoutAnyRoofIsAsLargeAsWithOne() {
        for (int[] hall : new int[][] {{32, 8, 32}, {20, 20, 20}, {7, 4, 7}}) {
            Room closed = new World().house(hall[0], hall[1], hall[2]).search(search, 1, 0, 1);
            World world = new World().house(hall[0], hall[1], hall[2]);
            for (int x = 0; x < hall[0]; x++) {
                for (int z = 0; z < hall[2]; z++) {
                    for (int y = 0; y <= hall[1]; y++) {
                        world.set(x, y, z, Space.SKY);
                    }
                }
            }
            Room open = world.search(search, 1, 0, 1);
            assertFalse(open.isCovered());
            assertEquals(closed.size(), open.size());
            // The walls go one block higher, up to where the roof was.
            assertEquals(closed.loss(), open.loss(), 2 * (hall[0] + hall[2]));
        }
    }

    /** 20 x 20 blocks with a fence around them. */
    @Test
    void aTreeMakesNoHallOfAFarm() {
        double[] power = new double[2];
        for (int i = 0; i < 2; i++) {
            World world = new World().house(20, 1, 20);
            for (int x = 0; x < 20; x++) {
                for (int z = 0; z < 20; z++) {
                    world.set(x, 0, z, Space.SKY);
                    world.set(x, 1, z, Space.SKY);
                }
            }
            for (int y = 0; i == 1 && y < 10; y++) {
                world.set(10, y, 10, Space.WALL);
            }
            power[i] = power(world.search(search, 1, 0, 1));
        }
        assertEquals(1, power[1] / power[0], 0.15);
    }

    /** With grass as far as one can see. It must not take long, and nothing of it belongs to a room. */
    @Test
    void aFieldIsNoHall() {
        World world = new World();
        for (int x = -70; x <= 70; x++) {
            for (int z = -70; z <= 70; z++) {
                world.set(x, -1, z, Space.WALL);
            }
        }
        Room room = world.search(search, 0, 0, 0);
        assertFalse(room.isCovered());
        assertEquals(1, room.size());
        assertTrue(search.effort() < 3_000, "blocks: " + search.effort());
    }

    @Test
    void openAirIsNoRoom() {
        World world = new World();
        Room room = world.search(search, 0, 0, 0);
        assertFalse(room.isCovered());
        assertEquals(1, room.size());
    }

    @Test
    void tooLargeIsNoRoom() {
        assertTrue(new World().house(32, 8, 32).search(search, 3, 3, 3).isCovered(), "exactly as large as possible");
        Room large = new World().house(33, 8, 32).search(search, 3, 3, 3);
        assertFalse(large.isCovered());
        assertNull(large.opening());
        assertEquals(RoomSearch.LARGEST, large.size());
        assertTrue(new World().house(RoomSearch.FARTHEST + 1, 2, 1).search(search, 0, 0, 0).isCovered(), "a long corridor");
        assertFalse(new World().house(RoomSearch.FARTHEST + 2, 2, 1).search(search, 0, 0, 0).isCovered(), "too long");
    }

    /** A device that is walled in. Digging it out is a change of what it has seen. */
    @Test
    void wallsAroundTheStartAreKnown() {
        World world = new World().house(1, 1, 1);
        search.begin(World.X, World.Y, World.Z);
        search.enter(world, 1 + World.X, World.Y, World.Z);
        assertTrue(search.isDone());
        Room room = search.result();
        assertTrue(room.isCovered());
        assertEquals(0, room.size());
        assertEquals(Room.EDGE, world.at(room, 1, 0, 0));
        assertEquals(Room.OUTSIDE, world.at(room, -1, 0, 0), "nobody has asked for the other side");
    }

    @Test
    void whatIsNotLoadedIsAWallForNow() {
        World world = new World().house(4, 3, 4);
        world.set(4, 1, 1, Space.UNKNOWN);
        Room room = world.search(search, 0, 0, 0);
        assertTrue(room.isCovered());
        assertFalse(room.isComplete());
    }

    /** Nothing of one search is left in the next one, whatever shape both have. */
    @Test
    void memoryIsCleanAfterEachSearch() {
        Random random = new Random(5);
        for (int i = 0; i < 200; i++) {
            World world = new World().house(1 + random.nextInt(12), 1 + random.nextInt(6), 1 + random.nextInt(12));
            for (int k = random.nextInt(30); k > 0; k--) {
                world.set(random.nextInt(12), random.nextInt(6), random.nextInt(12), random.nextInt(4) == 0 ? Space.FREE : Space.WALL);
            }
            world.set(0, 0, 0, Space.FREE);
            Room again = world.search(search, 0, 0, 0);
            Room fresh = world.search(new RoomSearch(), 0, 0, 0);
            assertEquals(fresh.size(), again.size());
            assertEquals(fresh.loss(), again.loss());
            assertEquals(fresh.isCovered(), again.isCovered());
            for (int x = -2; x < 15; x++) {
                for (int y = -2; y < 9; y++) {
                    for (int z = -2; z < 15; z++) {
                        assertEquals(world.at(fresh, x, y, z), world.at(again, x, y, z));
                    }
                }
            }
        }
    }
}
