package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.wetter.api.WeatherAnnouncedEvent;
import io.github.astraljaeger.raureif.wetter.api.WeatherEndedEvent;
import io.github.astraljaeger.raureif.wetter.api.WeatherStartedEvent;
import io.github.astraljaeger.raureif.wetter.domain.PlannedEvent;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.common.NeoForge;
import org.jetbrains.annotations.Nullable;

/**
 * What other mods have been told about the events of one dimension. Each announcement is followed by exactly one end,
 * whatever commands, settings and other mods do. A listener can start or stop events itself: that only counts from the next
 * tick on.
 */
final class EventReport {
    /** Announced or started, and not ended yet. Saved with the plan, so that a restart repeats and forgets nothing. */
    @Nullable
    private PlannedEvent told;

    private boolean started;

    /** In one tick. */
    private static final int MOST_STARTS = 8;

    /** Started by commands and other mods since the last tick, and already announced. The last one has replaced the others. */
    private List<PlannedEvent> commands = new ArrayList<>();

    /** Whether listeners are just being told of an event that somebody starts, or of one that it replaces. */
    private boolean busy;

    /** How often somebody has asked for a start since the last tick, also if a mod has cancelled it. */
    private int starts;

    /** Nothing has been told yet. */
    EventReport() {}

    /** Continues after loading. */
    EventReport(@Nullable PlannedEvent told, boolean started) {
        this.told = told;
        this.started = started;
    }

    /** The event that mods believe to be announced or running, or null. */
    @Nullable
    PlannedEvent told() {
        return told;
    }

    boolean hasStarted() {
        return started;
    }

    /**
     * If a listener could start an event now, it would be told of that too, and could go on for ever. A command that it runs can
     * wait until the listener is done, so the starts of one tick are counted too.
     */
    boolean isBusy() {
        return busy || starts >= MOST_STARTS;
    }

    /**
     * Asks whether somebody may start an event.
     *
     * @return false if a mod has cancelled it
     */
    boolean accepts(ServerLevel level, PlannedEvent event) {
        starts++;
        busy = true;
        try {
            if (isCancelled(level, event)) {
                return false;
            }
        } finally {
            busy = false;
        }
        commands.add(event);
        return true;
    }

    /** What a tick has changed. */
    enum Result {
        SAME,
        CHANGED,
        /** A mod has cancelled the event, so it must be removed from the plan. */
        CANCELLED
    }

    /** @param now the event that is announced or running, or null */
    Result update(ServerLevel level, @Nullable PlannedEvent now, long time) {
        starts = 0;
        // From here on, the list only gets what listeners start.
        List<PlannedEvent> before = List.of();
        if (!commands.isEmpty()) {
            before = commands;
            commands = new ArrayList<>();
        }
        Result result = Result.SAME;
        // What an operator starts replaces everything before it, even if it is of the same kind.
        if (told != null && (!before.isEmpty() || now == null || !isSame(told, now))) {
            PlannedEvent ended = told;
            told = null;
            if (before.isEmpty()) {
                end(level, ended, started);
            } else {
                endReplaced(level, ended, started);
            }
            result = Result.CHANGED;
        }
        boolean announced = now != null && !before.isEmpty() && isSame(before.getLast(), now);
        // The last one can be missing too, for example a thunderstorm while a command keeps the sky clear.
        for (int i = 0; i < before.size() - (announced ? 1 : 0); i++) {
            endReplaced(level, before.get(i), false);
        }
        if (now == null) {
            return result;
        }
        if (told == null) {
            if (!announced && commands.isEmpty()) {
                if (isCancelled(level, now)) {
                    return Result.CANCELLED;
                }
                announced = true;
            }
            if (!commands.isEmpty()) {
                // A listener has just replaced it.
                if (announced) {
                    endReplaced(level, now, false);
                }
                return Result.CHANGED;
            }
            started = false;
            result = Result.CHANGED;
        }
        told = now;
        if (!started && now.start() <= time) {
            started = true;
            NeoForge.EVENT_BUS.post(new WeatherStartedEvent(level, WeatherApiImpl.info(now)));
            result = Result.CHANGED;
        }
        return result;
    }

    private void endReplaced(ServerLevel level, PlannedEvent event, boolean started) {
        busy = true;
        try {
            end(level, event, started);
        } finally {
            busy = false;
        }
    }

    private static void end(ServerLevel level, PlannedEvent event, boolean started) {
        NeoForge.EVENT_BUS.post(new WeatherEndedEvent(level, WeatherApiImpl.info(event), started));
    }

    private static boolean isCancelled(ServerLevel level, PlannedEvent event) {
        return NeoForge.EVENT_BUS
                .post(new WeatherAnnouncedEvent(level, WeatherApiImpl.info(event)))
                .isCanceled();
    }

    /** The end can change. */
    private static boolean isSame(PlannedEvent one, PlannedEvent other) {
        return one.type() == other.type() && one.start() == other.start();
    }
}
