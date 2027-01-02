package io.github.astraljaeger.raureif.kern.domain;

/** What a {@link RoomSearch} has found. It never changes. */
public final class Room {
    /** Somewhere else. */
    public static final int OUTSIDE = 0;

    /** Air, or something else that one can walk through. */
    public static final int INSIDE = 1;

    /** A wall, or something that stands in the room, such as a chest. */
    public static final int EDGE = 2;

    public final int minX;
    public final int minY;
    public final int minZ;
    public final int maxX;
    public final int maxY;
    public final int maxZ;

    private final int size;
    private final int loss;
    private final boolean complete;

    /** Or null. */
    private final int[] opening;

    private final boolean covered;
    private final long[] inside;
    private final long[] edge;

    /** @param box the corners with the lowest and the highest numbers */
    Room(int[] box, long[] inside, long[] edge, int size, int loss, boolean covered, boolean complete, int[] opening) {
        minX = box[0];
        minY = box[1];
        minZ = box[2];
        maxX = box[3];
        maxY = box[4];
        maxZ = box[5];
        this.inside = inside;
        this.edge = edge;
        this.size = size;
        this.loss = loss;
        this.covered = covered;
        this.complete = complete;
        this.opening = opening;
    }

    static int words(int[] box) {
        return (box[3] - box[0] + 1) * (box[4] - box[1] + 1) * (box[5] - box[2] + 1) + 63 >> 6;
    }

    static int index(int[] box, int x, int y, int z) {
        return ((y - box[1]) * (box[5] - box[2] + 1) + z - box[2]) * (box[3] - box[0] + 1) + x - box[0];
    }

    /** One of the three numbers above. */
    public int at(int x, int y, int z) {
        if (x < minX || x > maxX || y < minY || y > maxY || z < minZ || z > maxZ) {
            return OUTSIDE;
        }
        int index = ((y - minY) * (maxZ - minZ + 1) + z - minZ) * (maxX - minX + 1) + x - minX;
        long bit = 1L << index;
        return (inside[index >> 6] & bit) != 0 ? INSIDE : (edge[index >> 6] & bit) != 0 ? EDGE : OUTSIDE;
    }

    /** Whether it has walls and a roof on all sides, and is not too large. */
    public boolean isCovered() {
        return covered;
    }

    /** False if a part of it was not loaded. It then ends there, until somebody looks again. */
    public boolean isComplete() {
        return complete;
    }

    /** Blocks of air. */
    public int size() {
        return size;
    }

    /** Sides of blocks that lead to a wall. Those that let much heat through count twice. */
    public int loss() {
        return loss;
    }

    /** Where it is open to the sky, as x, y and z. Null if it is covered or too large. */
    public int[] opening() {
        return opening;
    }
}
