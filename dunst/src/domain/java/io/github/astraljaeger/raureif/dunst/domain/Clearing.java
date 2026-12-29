package io.github.astraljaeger.raureif.dunst.domain;

/**
 * How fast the air of a chunk clears.
 *
 * @param dry part of the smoke that is gone after a minute without rain, from 0 to 1
 * @param rain the same while it rains or snows in the dimension
 */
public record Clearing(double dry, double rain) {
    public Clearing {
        dry = Math.clamp(dry, 0, 1);
        rain = Math.clamp(rain, 0, 1);
    }

    /** With more or less of everything, for example because of trees. */
    public Clearing times(double factor) {
        return new Clearing(dry * factor, rain * factor);
    }
}
