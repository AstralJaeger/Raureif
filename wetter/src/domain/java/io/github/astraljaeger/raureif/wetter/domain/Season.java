package io.github.astraljaeger.raureif.wetter.domain;

/** The season of the year. */
public enum Season {
    SPRING(1.2f, 1.2f),
    SUMMER(1f, 1f),
    FALL(0.8f, 0.8f),
    WINTER(0f, 0.25f);

    private static final Season[] VALUES = values();

    private final float cropSpeed;
    private final float saplingSpeed;

    Season(float cropSpeed, float saplingSpeed) {
        this.cropSpeed = cropSpeed;
        this.saplingSpeed = saplingSpeed;
    }

    /** @param index seasons since the world was created, starting at 0 for the first spring */
    static Season ofIndex(long index) {
        return VALUES[(int) (index % VALUES.length)];
    }

    /** Speed of a crop under the open sky, if nothing else is set for it. */
    public float cropSpeed() {
        return cropSpeed;
    }

    /** Speed of a sapling, if nothing else is set for it. */
    public float saplingSpeed() {
        return saplingSpeed;
    }
}
