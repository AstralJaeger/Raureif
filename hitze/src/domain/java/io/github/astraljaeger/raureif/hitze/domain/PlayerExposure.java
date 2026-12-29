package io.github.astraljaeger.raureif.hitze.domain;

/**
 * How far one player has cooled down or overheated: from -100 for cold to 100 for heat. Only a dangerous event can bring it
 * beyond 75. It changes in steps of one second.
 */
public final class PlayerExposure {
    public static final int TICKS_PER_STEP = 20;

    /** Without exposure after the first join and after each respawn. */
    public static final int PROTECTED_TICKS = 5 * 60 * 20;

    private static final float MAXIMUM = 100f;
    private static final float MAXIMUM_WITHOUT_DANGER = 75f;

    /** Per second and degree outside of the comfort range. */
    private static final float RISE = 0.05f;

    /** Per second in comfort. */
    private static final float FALL = 2f;

    /** Seconds between two losses of health, the same as for hunger. */
    private static final int HARM_INTERVAL = 4;

    /** Others see the value in steps of this size, so that it does not have to be sent every second. */
    private static final int SHOWN_STEP = 5;

    private float value;
    private Stage stage = Stage.COMFORTABLE;
    private int protectedTicks;

    // Not saved.
    private int trend;
    private int harmfulSeconds;

    /** For a player who has just joined for the first time, or respawned. */
    public PlayerExposure() {
        protectedTicks = PROTECTED_TICKS;
    }

    /** From saved data, which can contain anything. */
    public PlayerExposure(float value, int protectedTicks) {
        this.value = Float.isNaN(value) ? 0f : Math.clamp(value, -MAXIMUM, MAXIMUM);
        this.protectedTicks = Math.clamp(protectedTicks, 0, PROTECTED_TICKS);
        stage = Stage.of(amount());
    }

    /** For the same player in a new body. Unlike saved data, it keeps the stage, which can last longer than its value. */
    public PlayerExposure copy() {
        PlayerExposure copy = new PlayerExposure(value, protectedTicks);
        copy.stage = stage;
        copy.trend = trend;
        copy.harmfulSeconds = harmfulSeconds;
        return copy;
    }

    /** Below 0 for cold, above 0 for heat. */
    public float value() {
        return value;
    }

    public boolean isHot() {
        return value > 0;
    }

    public Stage stage() {
        return stage;
    }

    public int protectedTicks() {
        return protectedTicks;
    }

    /** Whether there is nothing to undo. */
    public boolean isClear() {
        return value == 0 && trend == 0;
    }

    /** The value in steps of 5, rounded towards 0, so that a stage is never shown too early. */
    public int shown() {
        return (int) (value / SHOWN_STEP) * SHOWN_STEP;
    }

    /** 1 while it gets worse, -1 while it gets better, and 0 while it stays the same. */
    public int trend() {
        return trend;
    }

    /**
     * One second.
     *
     * @param discomfort degrees outside of the comfort range, from {@link Comfort#discomfort}
     * @param danger degrees that come from dangerous events, so that everyday cold stays harmless in a heatwave
     * @param rate how many times as fast as usual it gets worse
     */
    public void advance(float discomfort, float danger, float rate) {
        float worse = discomfort;
        if (protectedTicks > 0) {
            protectedTicks -= TICKS_PER_STEP;
            worse = 0;
        }
        float before = amount();
        float direction = value != 0 ? Math.signum(value) : Math.signum(worse);
        float after = nextAmount(before, worse * direction, danger * direction > 0, rate);
        value = after == 0 ? 0 : after * direction;
        trend = (int) Math.signum(after - before);
        stage = stage.next(after);
        harmfulSeconds = stage == Stage.HARMFUL ? harmfulSeconds + 1 : 0;
    }

    /** @param degrees out of comfort in the direction of the exposure, or 0 or less if this makes it better */
    private static float nextAmount(float amount, float degrees, boolean dangerous, float rate) {
        if (degrees <= 0) {
            return Math.max(0, amount - FALL);
        }
        float maximum = dangerous ? MAXIMUM : MAXIMUM_WITHOUT_DANGER;
        return amount > maximum
                ? Math.max(maximum, amount - FALL)
                : Math.min(maximum, amount + RISE * degrees * rate);
    }

    /** Whether the player loses health in this second. */
    public boolean isHarmDue() {
        return harmfulSeconds > 0 && harmfulSeconds % HARM_INTERVAL == 0;
    }

    /** Takes away heat at once, but never cools down further. */
    public void coolDown(float amount) {
        if (isHot()) {
            value = Math.max(0, value - amount);
            stage = stage.next(value);
        }
    }

    /** For somebody who cannot feel heat and cold any more. What is left of the first minutes stays. */
    public void clear() {
        value = 0;
        trend = 0;
        stage = Stage.COMFORTABLE;
        harmfulSeconds = 0;
    }

    private float amount() {
        return Math.abs(value);
    }
}
