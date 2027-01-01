package io.github.astraljaeger.raureif.dunst.domain;

/**
 * What smoke does to the view of a player: first a dirty colour at the horizon, then a shorter view. It follows slowly, so
 * nothing jumps at the border of a chunk or at the entrance of a cave. The view is never longer than without it.
 */
public final class HazeView {
    /** Blocks that players can always see. */
    static final float SHORTEST = 64f;

    /** Ticks from clear air to the thickest smoke. */
    static final int FADE_TICKS = 100;

    /** Up to here, smoke only has a colour. */
    static final float ONLY_COLOUR = 0.25f;

    /** Blocks below the surface where the haze begins to disappear, and where nothing is left of it. */
    private static final int SHALLOW = 8;

    private static final int DEEP = 24;

    /** Where the fog begins, as a part of the view. */
    private static final float START = 0.25f;

    /** Grey with a little brown. Made for the brightness of a clear sky by day. */
    private static final float[] COLOUR = {0.62f, 0.57f, 0.49f};

    private static final float DAY = 0.64f;

    /** How far the colours move towards that at most. */
    private static final float STRONGEST = 0.6f;

    private float thickness;
    private float lastThickness;

    /**
     * @param wanted thickness of the smoke here, from 0 to 1. A server could send anything, and more than 1 counts as 1.
     * @param depth blocks below the surface, or less than 0 above it
     */
    public void tick(float wanted, int depth) {
        lastThickness = thickness;
        float target = Math.clamp(wanted, 0f, 1f) * Math.clamp((DEEP - depth) / (float) (DEEP - SHALLOW), 0f, 1f);
        thickness += Math.clamp(target - thickness, -1f / FADE_TICKS, 1f / FADE_TICKS);
    }

    /** Without fading, for another world or dimension. */
    public void reset() {
        thickness = 0;
        lastThickness = 0;
    }

    public boolean isVisible() {
        return thickness > 0 || lastThickness > 0;
    }

    /**
     * How thick the smoke looks now, from 0 to 1.
     *
     * @param strength setting of the player, from 0 to 1
     * @param partialTick part of the current tick that has passed, from 0 to 1
     */
    public float amount(float strength, float partialTick) {
        return strength * (lastThickness + (thickness - lastThickness) * partialTick);
    }

    /**
     * Where the fog hides everything.
     *
     * @param usual the same without smoke, also for a player who is blind
     */
    public static float end(float usual, float amount) {
        if (usual <= SHORTEST || amount <= ONLY_COLOUR) {
            return usual;
        }
        // Each step takes the same share of the view.
        return usual * (float) Math.pow(SHORTEST / usual, (amount - ONLY_COLOUR) / (1 - ONLY_COLOUR));
    }

    /**
     * Where the fog begins. Fog that is close already, such as that of a blind player, stays exactly as it is.
     *
     * @param usual the same without smoke
     * @param usualEnd the usual end of the fog
     */
    public static float start(float usual, float usualEnd, float amount) {
        if (usualEnd <= SHORTEST) {
            return usual;
        }
        float part = usual / usualEnd;
        // Without a jump while other fog comes closer.
        float weight = Math.min(1, 2 * amount) * Math.min(1, usualEnd / SHORTEST - 1);
        return Math.min(usual, end(usualEnd, amount) * (part + (START - part) * weight));
    }

    /** The colour of the horizon. As dark as it was, so nights stay dark. */
    public static float[] colour(float red, float green, float blue, float amount) {
        float[] result = {red, green, blue};
        float weight = STRONGEST * Math.min(1, 2.4f * amount);
        float brightness = (red * 0.3f + green * 0.59f + blue * 0.11f) / DAY;
        for (int i = 0; i < 3; i++) {
            result[i] += (Math.min(1, COLOUR[i] * brightness) - result[i]) * weight;
        }
        return result;
    }
}
