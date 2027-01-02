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

    /** Places on the ground below the open sky, until it is a field and no room without a roof. */
    private static final int LARGEST_OPEN = 2_048;

    private static final int BITS = 7;
    private static final int MIDDLE = 64;
    private static final int MASK = 127;

    /** Beside the number of a place: nothing but the sky is above it. */
    private static final int SKY = 1 << 3 * BITS;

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

    /** The first place where it has seen the sky, or null. */
    private int[] opening;

    private final int[] box = new int[6];

    /** Whether all places with a roof are done, and it goes on below the sky. */
    private boolean isOutside;

    /** Places on the ground below the sky, and the sum of their heights. */
    private int open;

    private int openHeights;

    /** All places below the sky that are found, also those high above the ground. */
    private int skies;

    /**
     * How many walls it has climbed, and the sum of where they end. The air up to there belongs to a room that has lost its roof. On
     * average, or a single tree on a farm with a fence would count like a hall.
     */
    private int climbed;

    private int tops;

    // What belongs to the room for sure, if it is a field behind the opening.
    private int roofed;
    private int roofedEdges;
    private int roofedLoss;
    private final int[] roofedBox = new int[6];
    private int originX;
    private int originY;
    private int originZ;

    /** Begins again. Then {@link #enter} says where the air comes out. */
    public void begin(int x, int y, int z) {
        for (int i = 0; i < count; i++) {
            inside[(found[i] & ~SKY) >> 6] = 0;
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
        isOutside = false;
        open = 0;
        openHeights = 0;
        skies = 0;
        climbed = 0;
        tops = 0;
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
            if (what == Space.SKY && opening == null) {
                opening = new int[] {x, y, z};
            }
            if (count == LARGEST || isFar(x - originX) || isFar(y - originY) || isFar(z - originZ)) {
                tooLarge = true;
                return;
            }
            set(inside, cell);
            found[count++] = what == Space.SKY ? cell | SKY : cell;
            skies += what == Space.SKY ? 1 : 0;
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
     * Goes on for a while. It first looks at everything that has a roof. If there was an opening, it then goes over the ground below
     * the sky, until there are walls all around. So a hall with a hole in its roof, or without one, is about as large as it will be
     * with a new roof.
     *
     * @param most blocks to look around from
     * @return how many of them are left
     */
    public int step(Space space, int most) {
        int left = most;
        while (left > 0 && !isDone()) {
            if (next == count) {
                goOutside();
            }
            int place = found[next++];
            boolean isSky = (place & SKY) != 0;
            if (isOutside ? !isSky && next <= roofed : isSky) {
                continue; // done already, or for later
            }
            int x = (place & MASK) + originX;
            int z = (place >> BITS & MASK) + originZ;
            int y = (place >> 2 * BITS & MASK) + originY;
            left--;
            enter(space, x, y - 1, z);
            if (isSky) {
                if (space.at(x, y - 1, z) == Space.SKY) {
                    continue; // only on the ground, or a field would take as long as a large cave
                }
                open++;
                openHeights += y;
                loss++; // the roof that is missing
                left -= climb(space, x + 1, y, z) + climb(space, x - 1, y, z) + climb(space, x, y, z + 1) + climb(space, x, y, z - 1);
            } else {
                enter(space, x, y + 1, z);
            }
            enter(space, x + 1, y, z);
            enter(space, x - 1, y, z);
            enter(space, x, y, z + 1);
            enter(space, x, y, z - 1);
        }
        return left;
    }

    /** Counts the wall above this block, beside a place below the sky. @return its height */
    private int climb(Space space, int x, int y, int z) {
        int height = 0;
        while (!isFar(y + height - originY)) {
            int what = space.at(x, y + height, z);
            if (what != Space.WALL && what != Space.THIN_WALL) {
                break;
            }
            if (height > 0) { // the lowest one counts like all others
                loss += what == Space.THIN_WALL ? 2 : 1;
            }
            height++;
        }
        if (height > 0) {
            climbed++;
            tops += y + height - 1;
        }
        return height;
    }

    /** What nobody has gone through, between the ground below the sky and the top of the walls. */
    private int airAbove() {
        return climbed == 0 ? 0 : Math.max(0, (int) ((long) open * tops / climbed) - openHeights - skies);
    }

    private void goOutside() {
        isOutside = true;
        next = 0;
        roofed = count;
        roofedEdges = edges;
        roofedLoss = loss;
        System.arraycopy(box, 0, roofedBox, 0, box.length);
    }

    public boolean isDone() {
        return tooLarge || next == count && (isOutside || opening == null) || isField();
    }

    private boolean isField() {
        return isOutside && (tooLarge || open > LARGEST_OPEN);
    }

    /** How much work it was, in blocks. */
    public int effort() {
        return count;
    }

    /** What the search has seen at this place until now, with the numbers of {@link Room}. */
    public int at(int x, int y, int z) {
        if (isFar(x - originX) || isFar(y - originY) || isFar(z - originZ)) {
            return Room.OUTSIDE;
        }
        int cell = cell(x, y, z);
        return has(inside, cell) ? Room.INSIDE : has(edge, cell) ? Room.EDGE : Room.OUTSIDE;
    }

    private int index(int[] box, int place) {
        return Room.index(
                box,
                (place & MASK) + originX,
                (place >> 2 * BITS & MASK) + originY,
                (place >> BITS & MASK) + originZ);
    }

    /** What it has found, in as little memory as possible. */
    public Room result() {
        boolean isField = isField();
        int[] box = Arrays.copyOf(isField ? roofedBox : this.box, this.box.length);
        int size = isField ? roofed : count;
        int words = Room.words(box);
        long[] smallInside = new long[words];
        long[] smallEdge = new long[words];
        for (int i = 0; i < size; i++) {
            set(smallInside, index(box, found[i]));
        }
        for (int i = 0; i < (isField ? roofedEdges : edges); i++) {
            set(smallEdge, index(box, foundEdge[i]));
        }
        return new Room(
                box,
                smallInside,
                smallEdge,
                isField ? size : size + airAbove(),
                isField ? roofedLoss : loss,
                opening == null && !tooLarge,
                complete,
                opening);
    }
}
