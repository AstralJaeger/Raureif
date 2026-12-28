package io.github.astraljaeger.raureif.wetter.domain;

import java.util.HashSet;
import java.util.Set;

/**
 * The event that a client shows, and which ones it has already announced. Methods return null if there is no event,
 * because they are called in every frame.
 */
public final class EventDisplay {
    /** Without the end, because that changes when an event is stopped early. */
    private record Announced(WeatherEvent type, long start) {}

    /** Ticks. Being set back further means that the server or the connection has hung. */
    private static final int LARGEST_LAG = 100;

    private final Set<Announced> announced = new HashSet<>();
    private EventNotice notice;
    private long latest;

    /** @param notice what the server has sent, or null if there is no event any more */
    public void show(EventNotice notice) {
        this.notice = notice;
        latest = Long.MIN_VALUE + LARGEST_LAG;
    }

    /**
     * The time to use for the current event. On a slow server, the clock of a client runs ahead and is set back once per
     * second. The time left must not jump up and down with it. But if the server has hung, the time left is corrected.
     */
    public long now(long gameTime) {
        if (gameTime > latest || gameTime < latest - LARGEST_LAG) {
            latest = gameTime;
        }
        return latest;
    }

    /** The event that is announced or running. It ends here by itself, even if the server is late. */
    public EventNotice current(long gameTime) {
        return notice == null || notice.isOver(gameTime) ? null : notice;
    }

    /**
     * Returns the current event only once, when this player sees it for the first time. So the sound does not come again
     * after a trip to another dimension.
     */
    public EventNotice takeNew(long gameTime) {
        EventNotice current = current(gameTime);
        return current != null && announced.add(new Announced(current.type(), current.start())) ? current : null;
    }

    /** For another world, where the same times mean something else. */
    public void clear() {
        notice = null;
        announced.clear();
    }
}
