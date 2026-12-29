package io.github.astraljaeger.raureif.wetter.domain;

/**
 * How far a player can see in a blizzard. The view shrinks and grows slowly, so nothing jumps at a door. It is never
 * further than without the blizzard, and the blizzard alone never leaves less than {@value #SHORTEST} blocks.
 */
public final class BlizzardView {
    /** Blocks. */
    static final float SHORTEST = 32f;

    static final int FADE_TICKS = 100;

    /** Where the fog begins, as a part of the view. */
    private static final float START = 0.25f;

    private int progress;
    private int lastProgress;

    /** @param inBlizzard whether the player stands in the open while it snows */
    public void tick(boolean inBlizzard) {
        lastProgress = progress;
        progress = Math.clamp(progress + (inBlizzard ? 1 : -1), 0, FADE_TICKS);
    }

    /** Without fading, for another world. */
    public void reset() {
        progress = 0;
        lastProgress = 0;
    }

    public boolean isVisible() {
        return progress > 0 || lastProgress > 0;
    }

    /**
     * How thick the fog is now, from 0 to 1.
     *
     * @param strength setting of the player, from 0 to 1
     * @param partialTick part of the current tick that has passed, from 0 to 1
     */
    public float amount(float strength, float partialTick) {
        return strength * (lastProgress + (progress - lastProgress) * partialTick) / FADE_TICKS;
    }

    /**
     * Where the fog hides everything.
     *
     * @param usual the same without the blizzard, also for a player who is blind
     */
    public static float end(float usual, float amount) {
        // Each step takes the same share of the view. Otherwise it would seem to close all at once at the end.
        return usual <= SHORTEST ? usual : usual * (float) Math.pow(SHORTEST / usual, amount);
    }

    /**
     * Where the fog begins. Fog that is close already, such as that of a blind player, stays exactly as it is.
     *
     * @param usual the same without the blizzard, which can also lie behind the player
     * @param usualEnd the usual end of the fog
     */
    public static float start(float usual, float usualEnd, float amount) {
        if (usualEnd <= SHORTEST) {
            return usual;
        }
        float part = usual / usualEnd;
        // Without a jump while other fog comes closer.
        float weight = amount * Math.min(1, usualEnd / SHORTEST - 1);
        return Math.min(usual, end(usualEnd, amount) * (part + (START - part) * weight));
    }
}
