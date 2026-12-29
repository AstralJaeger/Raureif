package io.github.astraljaeger.raureif.dunst.domain;

/**
 * From how much smoke on a chunk has haze, smog and heavy smog. The stages are 0 to 3, and 0 is clear air.
 */
public record Stages(double haze, double smog, double heavy) {
    public static final int CLEAR = 0;
    public static final int HAZE = 1;
    public static final int SMOG = 2;
    public static final int HEAVY = 3;

    /** A stage only ends below this part of its limit. Otherwise a chunk close to a limit would change all the time. */
    private static final double END = 0.9;

    /** How much of the view the stages take, from 0 to 1. */
    private static final double SMOG_VIEW = 0.25;

    private static final double HEAVY_VIEW = 0.6;

    /** Times the limit of heavy smog at which the view is at its shortest. */
    private static final double THICKEST = 3;

    public Stages {
        // A server can choose any numbers.
        smog = Math.max(haze, smog);
        heavy = Math.max(smog, heavy);
    }

    /** @param before the stage until now, or 0 if nobody knows */
    public int of(double smoke, int before) {
        for (int stage = HEAVY; stage > CLEAR; stage--) {
            if (smoke >= from(stage) * (before >= stage ? END : 1)) {
                return stage;
            }
        }
        return CLEAR;
    }

    public double from(int stage) {
        return switch (stage) {
            case HAZE -> haze;
            case SMOG -> smog;
            case HEAVY -> heavy;
            default -> 0;
        };
    }

    /** How thick the smoke looks, from 0 to 1, without a jump between the stages. */
    public double thickness(double smoke) {
        if (smoke < smog) {
            return part(smoke, haze, smog) * SMOG_VIEW;
        }
        return smoke < heavy
                ? SMOG_VIEW + part(smoke, smog, heavy) * (HEAVY_VIEW - SMOG_VIEW)
                : HEAVY_VIEW + part(smoke, heavy, heavy * THICKEST) * (1 - HEAVY_VIEW);
    }

    private static double part(double value, double from, double to) {
        if (value <= from) {
            return 0;
        }
        return value >= to ? 1 : (value - from) / (to - from);
    }
}
