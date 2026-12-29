package io.github.astraljaeger.raureif.hitze.domain;

/** How much heat or cold affects a player. Each stage keeps the effects of those before it. */
public enum Stage {
    COMFORTABLE(0),
    /** Only visible at the edge of the screen. */
    NOTICEABLE(25),
    /** More hunger in the heat, slower movement in the cold. */
    STRONG(50),
    /** Slower mining. As far as it goes without a dangerous event. */
    SEVERE(75),
    /** Costs health. */
    HARMFUL(100);

    /** A stage ends this far below its start, so that effects do not flicker. */
    private static final float SLACK = 5f;

    private static final Stage[] ALL = values();

    private final int start;

    Stage(int start) {
        this.start = start;
    }

    /** Exposure from which on it counts, without the direction. */
    public int start() {
        return start;
    }

    public boolean isAtLeast(Stage other) {
        return ordinal() >= other.ordinal();
    }

    /** The stage for an exposure without a history. */
    static Stage of(float amount) {
        Stage result = COMFORTABLE;
        for (Stage stage : ALL) {
            if (amount >= stage.start) {
                result = stage;
            }
        }
        return result;
    }

    /** The stage after this one, for a new exposure. */
    Stage next(float amount) {
        for (int i = ordinal(); i > 0; i--) {
            Stage stage = ALL[i];
            // Harm must stop at once.
            boolean stays = stage == HARMFUL ? amount >= stage.start : amount > stage.start - SLACK;
            if (stays) {
                Stage reached = of(amount);
                return reached.isAtLeast(stage) ? reached : stage;
            }
        }
        return of(amount);
    }
}
