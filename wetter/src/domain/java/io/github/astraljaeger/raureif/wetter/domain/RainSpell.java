package io.github.astraljaeger.raureif.wetter.domain;

/**
 * Rain without a thunderstorm. All times are calendar ticks since day 1 of the first spring.
 *
 * @param start first tick of the rain
 * @param end first tick after the rain
 */
public record RainSpell(long start, long end) {
    public RainSpell {
        if (start < 0 || end <= start) {
            throw new IllegalArgumentException("Times are not in order: " + start + ", " + end);
        }
    }

    public boolean covers(long time) {
        return start <= time && time < end;
    }
}
