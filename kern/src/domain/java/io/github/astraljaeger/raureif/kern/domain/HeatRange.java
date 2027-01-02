package io.github.astraljaeger.raureif.kern.domain;

/** How far a heat source reaches. Uses primitives only, because it runs per block. */
public final class HeatRange {
    private HeatRange() {}

    /**
     * Whether a block at this offset is within the radius. The range is a sphere around the block centre, and a block
     * at exactly the radius counts.
     */
    public static boolean contains(int dx, int dy, int dz, int radius) {
        return dx * dx + dy * dy + dz * dz <= radius * radius;
    }

    /**
     * Whether a block at this offset is in front of one side of a device, and neither beside nor behind it.
     *
     * @param stepX one block towards that side, like the two others
     */
    public static boolean isInFront(int dx, int dy, int dz, int stepX, int stepY, int stepZ) {
        return dx * stepX + dy * stepY + dz * stepZ > 0;
    }
}
