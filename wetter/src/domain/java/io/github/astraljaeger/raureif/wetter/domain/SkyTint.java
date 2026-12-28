package io.github.astraljaeger.raureif.wetter.domain;

/**
 * Colour that sky and fog take on during an event and its warning. It comes and goes slowly, and is as dark as the sky
 * itself, so nights stay dark.
 */
public final class SkyTint {
    /** As long as the game takes to fade rain in and out. */
    static final int FADE_TICKS = 100;

    /** How far the colours move towards the tint. */
    private static final float STRENGTH = 0.6f;

    /** Brightness of a clear sky by day, for which the colours of the tints are made. */
    private static final float DAY = 0.64f;

    /** Colour of the last event, also while it fades out. Null if there was none. */
    private WeatherEvent event;

    private int progress;
    private int lastProgress;

    /** @param wanted event that is announced or running, or null */
    public void tick(WeatherEvent wanted) {
        lastProgress = progress;
        if (progress == 0 && wanted != null) {
            event = wanted;
        }
        // Another colour only comes after the old one is gone.
        boolean in = wanted != null && colour(wanted) == colour(event);
        progress = Math.clamp(progress + (in ? 1 : -1), 0, FADE_TICKS);
    }

    /** Without fading, for a new dimension. */
    public void reset() {
        progress = 0;
        lastProgress = 0;
    }

    public boolean isVisible() {
        return progress > 0 || lastProgress > 0;
    }

    /**
     * Changes a colour of the sky or the fog.
     *
     * @param partialTick part of the current tick that has passed, from 0 to 1
     * @return red, green and blue
     */
    public float[] apply(float red, float green, float blue, float partialTick) {
        float[] result = {red, green, blue};
        if (!isVisible()) {
            return result;
        }
        float amount = STRENGTH * (lastProgress + (progress - lastProgress) * partialTick) / FADE_TICKS;
        float brightness = brightness(red, green, blue) / DAY;
        int tint = colour(event);
        for (int i = 0; i < 3; i++) {
            float target = Math.min(1, (tint >> 16 - 8 * i & 0xFF) / 255f * brightness);
            result[i] += (target - result[i]) * amount;
        }
        return result;
    }

    /** The same weights as the game uses to make the sky grey in the rain. */
    static float brightness(float red, float green, float blue) {
        return red * 0.3f + green * 0.59f + blue * 0.11f;
    }

    private static int colour(WeatherEvent event) {
        return switch (event) {
            case LATE_FROST, EARLY_FROST -> 0xBFE6F5; // pale and icy
            case HEATWAVE -> 0xE0A860; // dusty yellow
            case BLIZZARD -> 0xBFC6CC; // white-grey
            case HAIL -> 0x66897A; // the green of hail clouds
            case THUNDERSTORM -> 0x4E5564; // dark slate
        };
    }
}
