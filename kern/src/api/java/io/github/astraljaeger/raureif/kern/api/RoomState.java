package io.github.astraljaeger.raureif.kern.api;

import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

/** What to tell a player about the room around a device. */
@ApiStatus.Experimental
public enum RoomState {
    // As for Verdict, a new one also needs a new network version of Kern.

    /** Nobody has looked yet. */
    UNKNOWN,
    CLOSED,
    /** The sky can be seen from it. */
    OPEN,
    TOO_LARGE;

    static RoomState of(@Nullable RoomInfo room) {
        if (room == null) {
            return UNKNOWN;
        }
        return room.isCovered() ? CLOSED : room.opening() == null ? TOO_LARGE : OPEN;
    }
}
