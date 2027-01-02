package io.github.astraljaeger.raureif.bruecke.create.domain;

/** Between the stress of Create and the watts of Kern. */
public final class Work {
    /**
     * 16,384 SU are 480 FE per tick, as in Create Crafts and Additions, whose motors and alternators most packs have. And 1 FE per tick is
     * 200 W, as for the devices of Strom.
     */
    public static final double WATTS = 480 * 200 / 16_384.0;

    /** RPM that a shaft reaches with the usual settings of Create. Everything beyond that gives nothing more. */
    public static final int FASTEST = 256;

    private Work() {}

    /** @param impact SU for each RPM */
    public static int watts(int impact, float speed) {
        return (int) (impact * Math.min(Math.abs(speed), FASTEST) * WATTS);
    }

    /** Rounded up, so that it is enough. */
    public static int stress(int watts) {
        return (int) Math.ceil(watts / WATTS);
    }

    /** At which a machine does so much work. Rounded up, so that it is enough. */
    public static int speed(int impact, int watts) {
        return (int) Math.ceil(watts / (impact * WATTS));
    }
}
