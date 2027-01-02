package io.github.astraljaeger.raureif.kern.domain;

import java.util.Arrays;

/**
 * Finds the room around a place: everything that air can get to. It can be done in small steps, and the same object serves for one
 * search after the other, because its memory is large.
 */
public final class RoomSearch {
    /** What the world is like at a place. Asked several times for each, so it must be fast. */
    @FunctionalInterface
    public interface Space {
        int FREE = 0;
        int WALL = 1;
        /** A wall that lets through much heat, such as glass. */
        int THIN_WALL = 2;
        /** Free, and nothing but the sky above. */
        int SKY = 3;
        /** Nobody can know it now. Counts as a wall. */
        int UNKNOWN = 4;

        int at(int x, int y, int z);
    }

    /** Blocks of air. A greenhouse of 40 x 40 x 5 fits in. More than that is no room, but a cave. */
    public static final int LARGEST = 8_192;

    /** Blocks from the start in each direction. The memory has 128 in each. */
    public static final int FARTHEST = 62;

    private static final int BITS = 7;
    private static final int MIDDLE = 64;
    private static final int MASK = 127;

    private final long[] inside = new long[1 << 3 * BITS - 6];
    private final long[] edge = new long[1 << 3 * BITS - 6];

    /** All places that are inside, in the order in which they were found. */
    private final int[] found = new int[LARGEST];

    /** The same for walls. Each place inside has at most 6 of them, and a device of two blocks 10. */
    private final int[] foundEdge = new int[6 * LARGEST + 16];

    private int count;
    private int edges;
    private int next;
    private int loss;
    private boolean complete;
    private boolean tooLarge;

    /** Where it has seen the sky, or null. */
    private int[] opening;

    private final int[] box = new int[6];
    private int originX;
    private int originY;
    private int originZ;

    /** Begins again. Then {@link #enter} says where the air comes out. */
    public void begin(int x, int y, int z) {
        for (int i = 0; i < count; i++) {
            inside[found[i] >> 6] = 0;
        }
        for (int i = 0; i < edges; i++) {
            edge[foundEdge[i] >> 6] = 0;
        }
        originX = x - MIDDLE;
        originY = y - MIDDLE;
        originZ = z - MIDDLE;
        count = 0;
        edges = 0;
        next = 0;
        loss = 0;
        complete = true;
        tooLarge = false;
        opening = null;
        box[0] = box[3] = x;
        box[1] = box[4] = y;
        box[2] = box[5] = z;
        setEdge(cell(x, y, z));
    }

    private void setEdge(int cell) {
        if (!has(edge, cell)) {
            set(edge, cell);
            foundEdge[edges++] = cell;
        }
    }

    private static void set(long[] bits, int cell) {
        bits[cell >> 6] |= 1L << cell;
    }

    private static boolean has(long[] bits, int cell) {
        return (bits[cell >> 6] & 1L << cell) != 0;
    }

    private int cell(int x, int y, int z) {
        return (y - originY << 2 * BITS) + (z - originZ << BITS) + x - originX;
    }

    /** From here, it spreads. Nothing happens if it is a wall. */
    public void enter(Space space, int x, int y, int z) {
        int cell = cell(x, y, z);
        if (has(inside, cell)) {
            return;
        }
        int what = space.at(x, y, z);
        if (what == Space.FREE || what == Space.SKY) {
            if (what == Space.SKY) {
                opening = new int[] {x, y, z};
            }
            if (count == LARGEST || isFar(x - originX) || isFar(y - originY) || isFar(z - originZ)) {
                tooLarge = true;
                return;
            }
            set(inside, cell);
            found[count++] = cell;
        } else {
            setEdge(cell);
            loss += what == Space.THIN_WALL ? 2 : 1;
            complete &= what != Space.UNKNOWN;
        }
        box[0] = Math.min(box[0], x);
        box[1] = Math.min(box[1], y);
        box[2] = Math.min(box[2], z);
        box[3] = Math.max(box[3], x);
        box[4] = Math.max(box[4], y);
        box[5] = Math.max(box[5], z);
    }

    private static boolean isFar(int local) {
        return Math.abs(local - MIDDLE) > FARTHEST;
    }

    /**
     * Goes on for a while. As soon as it finds the sky, it is done.
     *
     * @param most blocks to look around from
     * @return how many of them are left
     */
    public int step(Space space, int most) {
        int left = most;
        while (left > 0 && !isDone()) {
            int cell = found[next++];
            int x = (cell & MASK) + originX;
            int z = (cell >> BITS & MASK) + originZ;
            int y = (cell >> 2 * BITS) + originY;
            enter(space, x, y + 1, z);
            enter(space, x + 1, y, z);
            enter(space, x - 1, y, z);
            enter(space, x, y, z + 1);
            enter(space, x, y, z - 1);
            enter(space, x, y - 1, z);
            left--;
        }
        return left;
    }

    public boolean isDone() {
        return opening != null || tooLarge || next == count;
    }

    /** What the search has seen at this place until now, with the numbers of {@link Room}. */
    public int at(int x, int y, int z) {
        if (isFar(x - originX) || isFar(y - originY) || isFar(z - originZ)) {
            return Room.OUTSIDE;
        }
        int cell = cell(x, y, z);
        return has(inside, cell) ? Room.INSIDE : has(edge, cell) ? Room.EDGE : Room.OUTSIDE;
    }

    private int index(int cell) {
        return Room.index(
                box, (cell & MASK) + originX, (cell >> 2 * BITS) + originY, (cell >> BITS & MASK) + originZ);
    }

    /** What it has found, in as little memory as possible. */
    public Room result() {
        int words = Room.words(box);
        long[] smallInside = new long[words];
        long[] smallEdge = new long[words];
        for (int i = 0; i < count; i++) {
            set(smallInside, index(found[i]));
        }
        for (int i = 0; i < edges; i++) {
            set(smallEdge, index(foundEdge[i]));
        }
        return new Room(
                Arrays.copyOf(box, box.length),
                smallInside,
                smallEdge,
                count,
                loss,
                opening == null && !tooLarge,
                complete,
                opening);
    }
}
