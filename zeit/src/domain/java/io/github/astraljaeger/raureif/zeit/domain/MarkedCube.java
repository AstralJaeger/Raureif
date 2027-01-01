package io.github.astraljaeger.raureif.zeit.domain;

/**
 * Places in a cube that lie in at least one of many boxes. Each box takes the same short time, however large it is, and so does
 * the question afterwards, however many boxes there are.
 */
public final class MarkedCube {
    private final int lowX;
    private final int lowY;
    private final int lowZ;
    private final int size;

    /**
     * One more in each direction than the cube is wide. While boxes are added, only their corners. Afterwards, the number of boxes
     * at each place.
     */
    private final int[] counts;

    private boolean isSummed;

    /** @param radius blocks from the middle in each direction */
    public MarkedCube(int middleX, int middleY, int middleZ, int radius) {
        lowX = middleX - radius;
        lowY = middleY - radius;
        lowZ = middleZ - radius;
        size = 2 * radius + 1;
        counts = new int[(size + 1) * (size + 1) * (size + 1)];
    }

    /** All places up to a distance in each direction. Only before the first question. */
    public void add(int x, int y, int z, int distance) {
        add(x - distance, y - distance, z - distance, x + distance, y + distance, z + distance);
    }

    /** All places from one corner to the other, both included. Only before the first question. */
    public void add(int fromX, int fromY, int fromZ, int toX, int toY, int toZ) {
        int x1 = Math.max(fromX - lowX, 0);
        int y1 = Math.max(fromY - lowY, 0);
        int z1 = Math.max(fromZ - lowZ, 0);
        int x2 = Math.min(toX - lowX + 1, size);
        int y2 = Math.min(toY - lowY + 1, size);
        int z2 = Math.min(toZ - lowZ + 1, size);
        if (x1 >= x2 || y1 >= y2 || z1 >= z2) {
            return;
        }
        for (int corner = 0; corner < 8; corner++) {
            int index = index((corner & 1) == 0 ? x1 : x2, (corner & 2) == 0 ? y1 : y2, (corner & 4) == 0 ? z1 : z2);
            counts[index] += Integer.bitCount(corner) % 2 == 0 ? 1 : -1;
        }
    }

    /** Only for places in the cube. */
    public boolean contains(int x, int y, int z) {
        if (!isSummed) {
            sum();
            isSummed = true;
        }
        return counts[index(x - lowX, y - lowY, z - lowZ)] > 0;
    }

    private int index(int x, int y, int z) {
        return (y * (size + 1) + z) * (size + 1) + x;
    }

    /** Along one direction after the other. */
    private void sum() {
        for (int step = 1; step < counts.length; step *= size + 1) {
            for (int i = 0; i < counts.length; i++) {
                if (i / step % (size + 1) > 0) {
                    counts[i] += counts[i - step];
                }
            }
        }
    }
}
