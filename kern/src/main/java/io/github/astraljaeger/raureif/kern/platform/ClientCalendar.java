package io.github.astraljaeger.raureif.kern.platform;

import io.github.astraljaeger.raureif.kern.api.SeasonInfo;
import io.github.astraljaeger.raureif.kern.application.CalendarService;
import org.jetbrains.annotations.Nullable;

/**
 * The date the server last sent to this client. Only used on the client thread.
 *
 * <p>Must not use client classes, because the server loads this class too.
 */
final class ClientCalendar {
    @Nullable
    private static SeasonInfo current;

    private ClientCalendar() {}

    @Nullable
    static SeasonInfo current() {
        return current;
    }

    static void accept(CalendarPayload payload) {
        current = CalendarService.toApi(payload.date());
    }

    static void clear() {
        current = null;
    }
}
