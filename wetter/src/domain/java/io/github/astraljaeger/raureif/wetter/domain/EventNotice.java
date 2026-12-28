package io.github.astraljaeger.raureif.wetter.domain;

/**
 * What a player is told about an event: which one, and when it starts and ends.
 *
 * <p>The times are game time, not calendar time. A client knows the game time, and it stands still whenever the calendar
 * does while somebody is playing. So nothing has to be sent for the countdown.
 *
 * @param start first tick of the event
 * @param end first tick after the event
 */
public record EventNotice(WeatherEvent type, long start, long end) {
    private static final int TICKS_PER_SECOND = 20;

    public boolean isRunning(long gameTime) {
        return start <= gameTime && gameTime < end;
    }

    public boolean isOver(long gameTime) {
        return gameTime >= end;
    }

    /** Seconds until the event starts, or until it ends if it is running. Rounded up, so it never shows 0. */
    public long secondsLeft(long gameTime) {
        long ticks = (gameTime < start ? start : end) - gameTime;
        return Math.max(0, (ticks + TICKS_PER_SECOND - 1) / TICKS_PER_SECOND);
    }

    /** Minutes and seconds, such as 1:05. */
    public static String clock(long seconds) {
        long rest = seconds % 60;
        return seconds / 60 + (rest < 10 ? ":0" : ":") + rest;
    }
}
