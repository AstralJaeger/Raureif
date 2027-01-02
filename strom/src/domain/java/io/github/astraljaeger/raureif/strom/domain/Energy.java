package io.github.astraljaeger.raureif.strom.domain;

/** Between the watts of Kern and the energy of other mods. */
public final class Energy {
    /** One FE per tick. So the first generator of a tech mod is as strong as the heating of a small house. */
    public static final int WATTS = 200;

    private Energy() {}

    /** FE per tick, rounded up, so that a little is never shown as nothing. */
    public static int perTick(int watts) {
        return Math.ceilDiv(watts, WATTS);
    }
}
