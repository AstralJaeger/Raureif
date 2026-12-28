package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.wetter.domain.EventDisplay;

/**
 * The event the server last sent to this client. Only used on the client thread.
 *
 * <p>Must not use client classes, because the server loads this class too.
 */
final class ClientEvents {
    static final EventDisplay DISPLAY = new EventDisplay();

    private ClientEvents() {}

    static void accept(EventPayload payload) {
        DISPLAY.show(payload.notice().orElse(null));
    }
}
