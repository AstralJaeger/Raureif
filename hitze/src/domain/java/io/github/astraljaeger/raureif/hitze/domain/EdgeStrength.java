package io.github.astraljaeger.raureif.hitze.domain;

/** How much of the screen edge is visible. */
public final class EdgeStrength {
    private static final float WEAKEST = 0.25f;
    private static final float STRONGEST = 0.85f;

    private EdgeStrength() {}

    /**
     * @param exposure from -100 to 100
     * @param percent setting of the player, from 0 to 100
     * @return 0 for nothing to 1 for everything
     */
    public static float of(float exposure, int percent) {
        int first = Stage.NOTICEABLE.start();
        float amount = Math.abs(exposure);
        if (amount < first) {
            return 0f;
        }
        float part = (amount - first) / (Stage.HARMFUL.start() - first);
        return (WEAKEST + (STRONGEST - WEAKEST) * part) * percent / 100f;
    }
}
