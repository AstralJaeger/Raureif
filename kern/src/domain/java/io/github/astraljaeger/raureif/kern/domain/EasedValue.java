package io.github.astraljaeger.raureif.kern.domain;

/** A number that moves evenly to a new value instead of jumping there. */
public final class EasedValue {
    private final int duration;
    private float value;
    private float target;
    private int ticksLeft;

    /** @param duration ticks to reach a new value */
    public EasedValue(int duration) {
        this.duration = duration;
    }

    public float value() {
        return value;
    }

    public void jumpTo(float target) {
        value = target;
        ticksLeft = 0;
    }

    /** Always takes the same time, however far it is. A new target on the way starts from the current value. */
    public void moveTo(float target) {
        this.target = target;
        ticksLeft = duration;
    }

    public void tick() {
        if (ticksLeft > 0) {
            value += (target - value) / ticksLeft;
            ticksLeft--;
        }
    }
}
