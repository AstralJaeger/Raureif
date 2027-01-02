package io.github.astraljaeger.raureif.kern.api;

import org.jetbrains.annotations.ApiStatus;

/**
 * The answer to the question of every player who looks at a device: is it enough? See {@link ClimateDevice#verdict}. A later version can
 * add more, so a {@code switch} over them needs a default.
 */
@ApiStatus.Experimental
public enum Verdict {
    // Mods send them to their clients. So a new one also needs a new network version of Kern.

    /** Nothing that a player can change: the settings of the world, or Raureif itself is off. */
    DISABLED,
    /** Nobody knows the room yet, right after the device was placed or loaded. */
    MEASURING,
    OFF,
    NO_POWER,
    /** It is warm or cold enough without any device. */
    NOT_NEEDED,
    /** Other devices in the room do all the work. */
    OTHERS,
    ENOUGH,
    /** The device could do more, but not enough energy comes in. */
    TOO_LITTLE_POWER,
    /** It does all that it can, and the room needs more. */
    TOO_WEAK,
    /** The same without a roof or a wall. There, other devices do not help, because the heat of each one is gone at once. */
    TOO_OPEN;

    /**
     * @param needed what the room needs altogether
     * @param isReached whether the room is as warm or cold as it should be
     * @param isOpen whether the sky can be seen from the room
     */
    static Verdict of(boolean on, boolean empty, int needed, int drawn, int rated, boolean isReached, boolean isOpen) {
        if (!on) {
            return OFF;
        }
        if (empty) {
            return NO_POWER;
        }
        if (needed == 0) {
            return NOT_NEEDED;
        }
        if (isReached) {
            return drawn == 0 ? OTHERS : ENOUGH;
        }
        if (drawn < rated) {
            return TOO_LITTLE_POWER;
        }
        return isOpen ? TOO_OPEN : TOO_WEAK;
    }
}
