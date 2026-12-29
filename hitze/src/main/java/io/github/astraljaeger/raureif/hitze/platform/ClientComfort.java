package io.github.astraljaeger.raureif.hitze.platform;

/**
 * What the player at this client can stand, as the server last sent it. Everything about protection that a client shows
 * depends on it, so nothing is shown while heat and cold do not matter to the player. A client never looks at its own mods
 * or settings, because only those of the server count. Only used on the client thread.
 *
 * <p>Must not use client classes, because the server loads this class too.
 */
final class ClientComfort {
    private static ComfortPayload current = ComfortPayload.NONE;

    private ClientComfort() {}

    static void accept(ComfortPayload payload) {
        current = payload;
    }

    static ComfortPayload current() {
        return current;
    }

    static void clear() {
        current = ComfortPayload.NONE;
    }
}
