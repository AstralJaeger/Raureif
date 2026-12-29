package io.github.astraljaeger.raureif.wetter.domain;

/** What the sky of a dimension looks like. */
public enum Sky {
    DRY(false, false),
    RAIN(true, false),
    /** The same as rain for the game. */
    HAIL(true, false),
    /** The same as rain for the game too. Snow builds up faster. */
    BLIZZARD(true, false),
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

    public Falling falling() {
        return this == BLIZZARD ? Falling.HEAVY : raining ? Falling.USUAL : Falling.NOTHING;
    }
}
