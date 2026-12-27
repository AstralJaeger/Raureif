package io.github.astraljaeger.raureif.wetter.domain;

/** The season as crops see it. */
public enum Season {
    SPRING(1.2f),
    SUMMER(1f),
    FALL(0.8f),
    WINTER(0f);

    private final float cropSpeed;

    Season(float cropSpeed) {
        this.cropSpeed = cropSpeed;
    }

    /** Speed of a crop under the open sky, if nothing else is set for it. */
    public float cropSpeed() {
        return cropSpeed;
    }
}
