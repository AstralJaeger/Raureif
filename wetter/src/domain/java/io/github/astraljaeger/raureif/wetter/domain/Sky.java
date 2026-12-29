package io.github.astraljaeger.raureif.wetter.domain;

/** What the sky of a dimension looks like. */
public enum Sky {
    DRY(false, false),
    RAIN(true, false),
    /** The same as rain for the game. */
    HAIL(true, false),
    THUNDERSTORM(true, true);

    private final boolean raining;
    private final boolean thundering;

    Sky(boolean raining, boolean thundering) {
        this.raining = raining;
        this.thundering = thundering;
    }

    public boolean isRaining() {
        return raining;
    }

    public boolean isThundering() {
        return thundering;
    }
}
