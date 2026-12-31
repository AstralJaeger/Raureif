package io.github.astraljaeger.raureif.wege.domain;

/** The eight directions that a sign can name. North is where z gets smaller, as in the game. */
public enum Compass {
    SOUTH,
    SOUTH_WEST,
    WEST,
    NORTH_WEST,
    NORTH,
    NORTH_EAST,
    EAST,
    SOUTH_EAST;

    private static final Compass[] ALL = values();

    /** The closest one, so it is never wrong by more than 22.5 degrees. */
    public static Compass towards(int dx, int dz) {
        double turns = Math.atan2(-dx, dz) / (2 * Math.PI);
        return ALL[Math.floorMod((int) Math.round(turns * ALL.length), ALL.length)];
    }
}
